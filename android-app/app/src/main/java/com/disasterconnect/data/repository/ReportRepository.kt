package com.disasterconnect.data.repository

import com.disasterconnect.core.network.NetworkMonitor
import com.disasterconnect.core.network.ServerConfig
import com.disasterconnect.data.local.dao.ReportDao
import com.disasterconnect.data.local.entity.ReportEntity
import com.disasterconnect.data.local.entity.ReportImageEntity
import com.disasterconnect.data.remote.ApiErrorParser
import com.disasterconnect.data.remote.StreamingFileRequestBody
import com.disasterconnect.data.remote.api.DisasterConnectApi
import com.disasterconnect.data.remote.dto.CreateReportRequestDto
import com.disasterconnect.data.remote.dto.FlagReportRequestDto
import com.disasterconnect.data.remote.dto.ReportDetailDto
import com.disasterconnect.data.remote.dto.ReportDto
import com.disasterconnect.data.remote.dto.SyncReportItemRequestDto
import com.disasterconnect.data.remote.dto.SyncReportsRequestDto
import com.disasterconnect.data.remote.dto.UpdatePriorityRequestDto
import com.disasterconnect.data.remote.dto.UpdateStatusRequestDto
import com.disasterconnect.data.remote.toDomain
import com.disasterconnect.data.remote.toEntity
import com.disasterconnect.data.remote.toReportDto
import com.disasterconnect.data.security.TokenStore
import com.disasterconnect.data.sync.SyncScheduler
import com.disasterconnect.domain.AdminStatsDataSource
import com.disasterconnect.domain.model.AdminStats
import com.disasterconnect.domain.model.Report
import com.disasterconnect.domain.model.ReportCategory
import com.disasterconnect.domain.model.ReportImage
import com.disasterconnect.domain.model.ReportStatus
import com.disasterconnect.domain.model.StatusHistoryEntry
import com.disasterconnect.domain.model.SyncState
import java.io.File
import java.io.IOException
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody

data class LocalMediaAttachment(
    val filePath: String,
    val mediaType: String = "image"
)

data class ReportSubmissionResult(
    val localId: Long,
    val clientUuid: String,
    val createdAt: String,
    val syncedReport: Boolean,
    val uploadedImages: Int,
    val totalImages: Int,
    val warningMessage: String? = null
)

data class BatchSyncOutcome(
    val syncedCount: Int,
    val failedCount: Int,
    val shouldRetry: Boolean
)

@Singleton
class ReportRepository @Inject constructor(
    private val reportDao: ReportDao,
    private val api: DisasterConnectApi,
    private val tokenStore: TokenStore,
    private val errorParser: ApiErrorParser,
    private val networkMonitor: NetworkMonitor,
    private val syncScheduler: SyncScheduler
) : AdminStatsDataSource {
    private val syncMutex = Mutex()

    fun observeMyReports(): Flow<List<Report>> = flow {
        val currentUserId = tokenStore.getUserId()
        val source = if (!currentUserId.isNullOrBlank()) {
            reportDao.observeReportsByUserId(currentUserId)
        } else {
            reportDao.observeAllReports()
        }
        emitAll(source.map { list -> list.map { it.toDomain() } })
    }

    fun observeResponderFeed(): Flow<List<Report>> =
        reportDao.observeResponderFeed().map { list -> list.map { it.toDomain() } }

    fun observeReportByLocalId(localId: Long): Flow<Report?> =
        reportDao.observeReportByLocalId(localId).map { it?.toDomain() }

    fun observeReportImages(localId: Long): Flow<List<ReportImage>> =
        reportDao.observeImagesForReport(localId).map { list -> list.map { it.toDomain() } }

    /**
     * Offline-first creation:
     * 1) Always persists the report & local image paths into Room first.
     * 2) Enqueues WorkManager SyncWorker immediately so background/reconnection sync is guaranteed.
     * 3) If online right now, attempts immediate sync & image upload for instant UI feedback.
     */
    suspend fun createReport(
        category: ReportCategory,
        description: String,
        latitude: Double,
        longitude: Double,
        localMedia: List<LocalMediaAttachment> = emptyList(),
        onProgress: (String) -> Unit = {}
    ): Result<ReportSubmissionResult> = runCatching {
        val nowIso = Instant.now().toString()
        val clientUuid = UUID.randomUUID().toString()
        val userId = tokenStore.getUserId()

        val localEntity = ReportEntity(
            clientUuid = clientUuid,
            userId = userId,
            category = category,
            description = description.trim(),
            latitude = latitude,
            longitude = longitude,
            priorityScore = 0,
            status = ReportStatus.SUBMITTED,
            syncState = SyncState.PENDING,
            retryCount = 0,
            createdAt = nowIso,
            updatedAt = nowIso,
            origin = "LOCAL"
        )

        onProgress("Saving report locally...")
        val localId = reportDao.insertReport(localEntity)

        if (localMedia.isNotEmpty()) {
            val pendingMedia = localMedia.take(MAX_REPORT_IMAGES).map { media ->
                ReportImageEntity(
                    reportLocalId = localId,
                    localUri = media.filePath,
                    remoteUrl = null,
                    mediaType = media.mediaType,
                    createdAt = nowIso
                )
            }
            reportDao.insertImages(pendingMedia)
        }

        // Always enqueue WorkManager so offline or killed-app reports sync automatically.
        syncScheduler.enqueueSync(replaceExisting = false)

        val synced = if (networkMonitor.isCurrentlyOnline()) {
            syncSingleReport(localId, onProgress)
        } else {
            onProgress("Offline — saved locally, queued for sync.")
            false
        }

        val remainingPending = reportDao.getPendingImagesForReport(localId).size
        val uploadedCount = (localMedia.take(MAX_REPORT_IMAGES).size - remainingPending).coerceAtLeast(0)
        val latestReport = reportDao.getReportByLocalId(localId)

        ReportSubmissionResult(
            localId = localId,
            clientUuid = clientUuid,
            createdAt = nowIso,
            syncedReport = synced,
            uploadedImages = uploadedCount,
            totalImages = localMedia.take(MAX_REPORT_IMAGES).size,
            warningMessage = latestReport?.lastError
        )
    }

    /**
     * Ingests an offline P2P SOS broadcast from Nearby Connections into Room idempotently
     * by clientUuid so volunteers carry the emergency dispatch to backend via SyncWorker.
     */
    suspend fun ingestOfflineP2pReport(
        clientUuid: String,
        category: ReportCategory,
        description: String,
        latitude: Double,
        longitude: Double,
        createdAt: String
    ): Boolean {
        val existing = reportDao.getReportByClientUuid(clientUuid)
        if (existing != null) return false

        val entity = ReportEntity(
            clientUuid = clientUuid,
            userId = tokenStore.getUserId(),
            category = category,
            description = description.trim(),
            latitude = latitude,
            longitude = longitude,
            priorityScore = 60,
            status = ReportStatus.SUBMITTED,
            syncState = SyncState.PENDING,
            retryCount = 0,
            createdAt = createdAt,
            updatedAt = createdAt,
            origin = "OFFLINE_P2P"
        )
        reportDao.insertReport(entity)
        syncScheduler.enqueueSync(replaceExisting = false)
        return true
    }

    /**
     * Batch sync used by SyncWorker and manual refresh:
     * - Queries PENDING and FAILED reports oldest-first from Room.
     * - Marks them SYNCING and posts to POST /sync/reports.
     * - Marks created/already_exists as SYNCED + stores serverId + uploads pending images.
     * - On network/server failure, increments retryCount and marks FAILED after MAX_RETRY_ATTEMPTS (5).
     */
    suspend fun syncBatchPendingReports(
        onProgress: (String) -> Unit = {}
    ): BatchSyncOutcome = syncMutex.withLock {
        val pendingReports = reportDao.getReportsBySyncStates(listOf(SyncState.PENDING, SyncState.FAILED))
        var syncedCount = 0
        var failedCount = 0
        var shouldRetry = false

        if (pendingReports.isNotEmpty()) {
            pendingReports.forEach { report ->
                reportDao.updateSyncState(report.localId, SyncState.SYNCING, null)
            }

            val byUuid = pendingReports.associateBy { it.clientUuid }
            val requestBody = SyncReportsRequestDto(
                reports = pendingReports.map { report ->
                    SyncReportItemRequestDto(
                        clientUuid = report.clientUuid,
                        category = report.category.apiValue,
                        description = report.description,
                        latitude = report.latitude,
                        longitude = report.longitude,
                        createdAtClient = report.createdAt
                    )
                }
            )

            try {
                val response = api.syncReports(requestBody)
                if (response.isSuccessful && response.body() != null) {
                    val results = response.body()!!.results
                    for (item in results) {
                        val uuid = item.clientUuid ?: continue
                        val local = byUuid[uuid] ?: continue
                        when (item.status) {
                            "created", "already_exists" -> {
                                val serverId = item.serverId
                                if (!serverId.isNullOrBlank()) {
                                    reportDao.updateReport(
                                        local.copy(
                                            serverId = serverId,
                                            syncState = SyncState.SYNCED,
                                            lastError = null,
                                            updatedAt = Instant.now().toString()
                                        )
                                    )
                                    syncedCount++
                                    val imagesOk = uploadPendingImages(local.localId, serverId, onProgress)
                                    if (!imagesOk) {
                                        shouldRetry = true
                                    }
                                } else {
                                    val nextRetry = local.retryCount + 1
                                    val nextState = if (nextRetry >= MAX_RETRY_ATTEMPTS) SyncState.FAILED else SyncState.PENDING
                                    reportDao.updateReport(
                                        local.copy(
                                            syncState = nextState,
                                            retryCount = nextRetry,
                                            lastError = "Missing server_id in sync response"
                                        )
                                    )
                                    if (nextState == SyncState.PENDING) shouldRetry = true else failedCount++
                                }
                            }

                            "invalid" -> {
                                reportDao.updateReport(
                                    local.copy(
                                        syncState = SyncState.FAILED,
                                        retryCount = local.retryCount + 1,
                                        lastError = item.reason ?: "Validation failed on server"
                                    )
                                )
                                failedCount++
                            }

                            else -> {
                                val nextRetry = local.retryCount + 1
                                val nextState = if (nextRetry >= MAX_RETRY_ATTEMPTS) SyncState.FAILED else SyncState.PENDING
                                reportDao.updateReport(
                                    local.copy(
                                        syncState = nextState,
                                        retryCount = nextRetry,
                                        lastError = item.reason ?: "Unknown sync status: ${item.status}"
                                    )
                                )
                                if (nextState == SyncState.PENDING) shouldRetry = true else failedCount++
                            }
                        }
                    }
                } else {
                    val parsed = errorParser.parseHttpBody(
                        statusCode = response.code(),
                        rawBody = response.errorBody()?.string()
                    )
                    val isPermanentClientError =
                        response.code() in 400..499 && response.code() != 429 && response.code() != 401
                    for (local in pendingReports) {
                        val nextRetry = local.retryCount + 1
                        val nextState = if (isPermanentClientError || nextRetry >= MAX_RETRY_ATTEMPTS) {
                            SyncState.FAILED
                        } else {
                            SyncState.PENDING
                        }
                        reportDao.updateReport(
                            local.copy(
                                syncState = nextState,
                                retryCount = nextRetry,
                                lastError = parsed.message
                            )
                        )
                        if (nextState == SyncState.PENDING) shouldRetry = true else failedCount++
                    }
                }
            } catch (io: IOException) {
                for (local in pendingReports) {
                    val nextRetry = local.retryCount + 1
                    val nextState = if (nextRetry >= MAX_RETRY_ATTEMPTS) SyncState.FAILED else SyncState.PENDING
                    reportDao.updateReport(
                        local.copy(
                            syncState = nextState,
                            retryCount = nextRetry,
                            lastError = "Offline — queued for sync"
                        )
                    )
                    if (nextState == SyncState.PENDING) shouldRetry = true else failedCount++
                }
            } catch (t: Throwable) {
                val msg = errorParser.parse(t).message
                for (local in pendingReports) {
                    val nextRetry = local.retryCount + 1
                    val nextState = if (nextRetry >= MAX_RETRY_ATTEMPTS) SyncState.FAILED else SyncState.PENDING
                    reportDao.updateReport(
                        local.copy(
                            syncState = nextState,
                            retryCount = nextRetry,
                            lastError = msg
                        )
                    )
                    if (nextState == SyncState.PENDING) shouldRetry = true else failedCount++
                }
            }
        }

        // Also upload any remaining local images for reports that already have a serverId
        val reportsWithPendingImages = reportDao.getSyncedReportsWithPendingImages()
        for (report in reportsWithPendingImages) {
            val serverId = report.serverId ?: continue
            val ok = uploadPendingImages(report.localId, serverId, onProgress)
            if (!ok) shouldRetry = true
        }

        BatchSyncOutcome(
            syncedCount = syncedCount,
            failedCount = failedCount,
            shouldRetry = shouldRetry
        )
    }

    suspend fun retryFailedReport(localId: Long): Boolean {
        reportDao.resetReportForRetry(localId)
        syncScheduler.enqueueSync(replaceExisting = true)
        return if (networkMonitor.isCurrentlyOnline()) {
            syncSingleReport(localId)
        } else {
            false
        }
    }

    suspend fun syncSingleReport(
        localId: Long,
        onProgress: (String) -> Unit = {}
    ): Boolean = syncMutex.withLock {
        val current = reportDao.getReportByLocalId(localId) ?: return@withLock false
        var serverId = current.serverId

        if (current.syncState != SyncState.SYNCED || serverId == null) {
            onProgress("Submitting report to server...")
            reportDao.updateSyncState(localId, SyncState.SYNCING, null)

            val syncedRemote = try {
                val response = api.createReport(
                    CreateReportRequestDto(
                        clientUuid = current.clientUuid,
                        category = current.category.apiValue,
                        description = current.description,
                        lat = current.latitude,
                        lng = current.longitude
                    )
                )
                if (response.isSuccessful) {
                    val remote = response.body()
                    if (remote != null) {
                        upsertRemoteReport(remote)
                        serverId = remote.id
                        true
                    } else {
                        val nextRetry = current.retryCount + 1
                        val nextState = if (nextRetry >= MAX_RETRY_ATTEMPTS) SyncState.FAILED else SyncState.PENDING
                        reportDao.updateReport(
                            current.copy(
                                syncState = nextState,
                                retryCount = nextRetry,
                                lastError = "Empty server response"
                            )
                        )
                        false
                    }
                } else {
                    val parsed = errorParser.parseHttpBody(
                        statusCode = response.code(),
                        rawBody = response.errorBody()?.string()
                    )
                    val nextRetry = current.retryCount + 1
                    val nextState = if (
                        (response.code() in 400..499 && response.code() != 429 && response.code() != 401) ||
                        nextRetry >= MAX_RETRY_ATTEMPTS
                    ) {
                        SyncState.FAILED
                    } else {
                        SyncState.PENDING
                    }
                    reportDao.updateReport(
                        current.copy(
                            syncState = nextState,
                            retryCount = nextRetry,
                            lastError = parsed.message
                        )
                    )
                    false
                }
            } catch (io: IOException) {
                val nextRetry = current.retryCount + 1
                val nextState = if (nextRetry >= MAX_RETRY_ATTEMPTS) SyncState.FAILED else SyncState.PENDING
                reportDao.updateReport(
                    current.copy(
                        syncState = nextState,
                        retryCount = nextRetry,
                        lastError = "Offline — queued for sync"
                    )
                )
                false
            } catch (t: Throwable) {
                val nextRetry = current.retryCount + 1
                val nextState = if (nextRetry >= MAX_RETRY_ATTEMPTS) SyncState.FAILED else SyncState.PENDING
                reportDao.updateReport(
                    current.copy(
                        syncState = nextState,
                        retryCount = nextRetry,
                        lastError = errorParser.parse(t).message
                    )
                )
                false
            }

            if (!syncedRemote) return@withLock false
        }

        val resolvedServerId = serverId ?: return@withLock false
        uploadPendingImages(localId, resolvedServerId, onProgress)
    }

    private suspend fun uploadPendingImages(
        localId: Long,
        serverId: String,
        onProgress: (String) -> Unit
    ): Boolean {
        val pendingImages = reportDao.getPendingImagesForReport(localId)
        if (pendingImages.isEmpty()) return true

        val filesWithMedia = pendingImages.mapNotNull { entity ->
            val path = entity.localUri ?: return@mapNotNull null
            val file = File(path.removePrefix("file://"))
            if (!file.exists()) return@mapNotNull null
            file
        }

        if (filesWithMedia.isEmpty()) {
            reportDao.deletePendingImagesForReport(localId)
            return true
        }

        onProgress("Uploading ${filesWithMedia.size} media file(s)...")
        return try {
            val parts = filesWithMedia.map { file ->
                val mimeType = when (file.extension.lowercase()) {
                    "png" -> "image/png"
                    "webp" -> "image/webp"
                    "mp4" -> "video/mp4"
                    "mov" -> "video/quicktime"
                    "webm" -> "video/webm"
                    else -> "image/jpeg"
                }
                MultipartBody.Part.createFormData(
                    name = "images",
                    filename = file.name,
                    body = StreamingFileRequestBody(file, mimeType.toMediaType())
                )
            }
            val uploaded = api.uploadReportImages(serverId, parts)
            reportDao.deletePendingImagesForReport(localId)
            reportDao.insertImages(uploaded.images.map { it.toEntity(localId) })
            reportDao.updateSyncState(localId, SyncState.SYNCED, null)
            onProgress("Uploaded ${uploaded.images.size} media file(s).")
            true
        } catch (t: Throwable) {
            val message = "Report saved, media upload pending: ${errorParser.parse(t).message}"
            reportDao.updateSyncState(localId, SyncState.SYNCED, message)
            false
        }
    }

    suspend fun syncPendingReports(): Int = syncBatchPendingReports().syncedCount

    suspend fun refreshMyReportsFromServer(): Result<Unit> = runCatching {
        syncBatchPendingReports()
        val remoteList = api.getMyReports(limit = 50, offset = 0)
        for (remote in remoteList.data) {
            upsertRemoteReport(remote)
        }
    }.recoverCatching { throwable ->
        throw IllegalStateException(errorParser.parse(throwable).message, throwable)
    }

    suspend fun fetchStatusHistory(serverId: String): Result<List<StatusHistoryEntry>> = runCatching {
        val detail = api.getReportDetail(serverId)
        val existing = reportDao.getReportByClientUuid(detail.clientUuid)
        if (existing != null) {
            reportDao.updateReport(
                existing.copy(
                    serverId = detail.id,
                    priorityScore = detail.priorityScore,
                    status = ReportStatus.fromApi(detail.status),
                    syncState = SyncState.SYNCED,
                    updatedAt = detail.updatedAt,
                    assignedVolunteerId = detail.assignedVolunteerId,
                    isFlagged = detail.isFlagged,
                    lastError = null
                )
            )
            if (detail.images.isNotEmpty()) {
                reportDao.deleteSyncedImagesForReport(existing.localId)
                reportDao.insertImages(detail.images.map { it.toEntity(existing.localId) })
            }
        }
        detail.statusHistory.map { it.toDomain() }
    }.recoverCatching { throwable ->
        throw IllegalStateException(errorParser.parse(throwable).message, throwable)
    }

    suspend fun resolveLocalIdForServerId(serverId: String): Long? {
        reportDao.getReportByServerId(serverId)?.let { return it.localId }
        return runCatching {
            val detail = api.getReportDetail(serverId)
            val existing = reportDao.getReportByClientUuid(detail.clientUuid)
            val entity = ReportEntity(
                localId = existing?.localId ?: 0,
                serverId = detail.id,
                clientUuid = detail.clientUuid,
                userId = detail.userId,
                category = ReportCategory.fromApi(detail.category),
                description = detail.description,
                latitude = detail.lat,
                longitude = detail.lng,
                priorityScore = detail.priorityScore,
                status = ReportStatus.fromApi(detail.status),
                syncState = SyncState.SYNCED,
                retryCount = 0,
                createdAt = detail.createdAt,
                updatedAt = detail.updatedAt,
                assignedVolunteerId = detail.assignedVolunteerId,
                isFlagged = detail.isFlagged,
                lastError = null
            )
            val localId = if (existing != null) {
                reportDao.updateReport(entity)
                existing.localId
            } else {
                reportDao.insertReport(entity)
            }
            if (detail.images.isNotEmpty()) {
                reportDao.deleteSyncedImagesForReport(localId)
                reportDao.insertImages(detail.images.map { it.toEntity(localId) })
            }
            localId
        }.getOrNull()
    }

    suspend fun upsertRealtimeReport(remote: ReportDto) {
        upsertRemoteReport(remote)
    }

    suspend fun refreshResponderFeed(
        category: ReportCategory? = null,
        status: ReportStatus? = null,
        priorityMin: Int? = null,
        priorityMax: Int? = null,
        near: String? = null,
        page: Int = 1,
        limit: Int = 50
    ): Result<Unit> = runCatching {
        val remote = api.getResponderFeed(
            category = category?.apiValue,
            status = status?.apiValue,
            priorityMin = priorityMin,
            priorityMax = priorityMax,
            near = near,
            page = page,
            limit = limit
        )
        for (item in remote.data) {
            upsertRemoteReport(item)
        }
    }.recoverCatching { throwable ->
        throw IllegalStateException(errorParser.parse(throwable).message, throwable)
    }

    suspend fun acceptReport(serverId: String): Result<ReportDetailDto> = runCatching {
        val detail = api.acceptReport(serverId)
        upsertRemoteReport(detail.toReportDto())
        detail
    }.recoverCatching { throwable ->
        throw IllegalStateException(errorParser.parse(throwable).message, throwable)
    }

    suspend fun updateReportStatus(
        serverId: String,
        status: ReportStatus,
        note: String?
    ): Result<ReportDetailDto> = runCatching {
        val detail = api.updateReportStatus(
            id = serverId,
            request = UpdateStatusRequestDto(
                status = status.apiValue,
                note = note?.trim()?.takeIf { it.isNotEmpty() }
            )
        )
        upsertRemoteReport(detail.toReportDto())
        detail
    }.recoverCatching { throwable ->
        throw IllegalStateException(errorParser.parse(throwable).message, throwable)
    }

    suspend fun flagReport(
        serverId: String,
        isFlagged: Boolean,
        note: String? = null
    ): Result<ReportDetailDto> = runCatching {
        val detail = api.flagReport(
            id = serverId,
            request = FlagReportRequestDto(
                isFlagged = isFlagged,
                note = note?.trim()?.takeIf { it.isNotEmpty() }
            )
        )
        upsertRemoteReport(detail.toReportDto())
        detail
    }.recoverCatching { throwable ->
        throw IllegalStateException(errorParser.parse(throwable).message, throwable)
    }

    suspend fun overrideReportPriority(
        serverId: String,
        priorityScore: Int,
        note: String? = null
    ): Result<ReportDetailDto> = runCatching {
        val detail = api.updateReportPriority(
            id = serverId,
            request = UpdatePriorityRequestDto(
                priorityScore = priorityScore.coerceIn(0, 100),
                note = note?.trim()?.takeIf { it.isNotEmpty() }
            )
        )
        upsertRemoteReport(detail.toReportDto())
        detail
    }.recoverCatching { throwable ->
        throw IllegalStateException(errorParser.parse(throwable).message, throwable)
    }

    override suspend fun fetchAdminStats(): Result<AdminStats> = runCatching {
        api.getAdminStats().toDomain()
    }.recoverCatching { throwable ->
        throw IllegalStateException(errorParser.parse(throwable).message, throwable)
    }

    private suspend fun upsertRemoteReport(remote: ReportDto) {
        val existing = reportDao.getReportByClientUuid(remote.clientUuid)
        val localId = if (existing != null) {
            reportDao.updateReport(remote.toEntity(existingLocalId = existing.localId))
            existing.localId
        } else {
            reportDao.insertReport(remote.toEntity())
        }

        if (remote.images.isNotEmpty()) {
            reportDao.deleteSyncedImagesForReport(localId)
            reportDao.insertImages(remote.images.map { it.toEntity(localId) })
        }
    }

    companion object {
        const val MAX_REPORT_IMAGES = 5
        const val MAX_RETRY_ATTEMPTS = 5

        fun resolveImageUrl(pathOrUrl: String?): String? {
            if (pathOrUrl.isNullOrBlank()) return null
            if (
                pathOrUrl.startsWith("http://") ||
                pathOrUrl.startsWith("https://") ||
                pathOrUrl.startsWith("file://") ||
                pathOrUrl.startsWith("content://")
            ) {
                return pathOrUrl
            }
            val file = File(pathOrUrl)
            if (file.isAbsolute && file.exists()) {
                return pathOrUrl
            }
            val base = ServerConfig.currentBaseUrl()
                .ifBlank { ServerConfig.DEFAULT_CLOUD_BASE_URL }
                .trimEnd('/')
            val normalizedPath = if (pathOrUrl.startsWith('/')) pathOrUrl else "/$pathOrUrl"
            return "$base$normalizedPath"
        }
    }
}
