package com.disasterconnect.data.repository

import com.disasterconnect.BuildConfig
import com.disasterconnect.data.local.dao.ReportDao
import com.disasterconnect.data.local.entity.ReportEntity
import com.disasterconnect.data.local.entity.ReportImageEntity
import com.disasterconnect.data.remote.ApiErrorParser
import com.disasterconnect.data.remote.api.DisasterConnectApi
import com.disasterconnect.data.remote.dto.CreateReportRequestDto
import com.disasterconnect.data.remote.dto.ReportDto
import com.disasterconnect.data.remote.toDomain
import com.disasterconnect.data.remote.toEntity
import com.disasterconnect.data.security.TokenStore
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
import kotlinx.coroutines.flow.map
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody

data class ReportSubmissionResult(
    val localId: Long,
    val syncedReport: Boolean,
    val uploadedImages: Int,
    val totalImages: Int,
    val warningMessage: String? = null
)

@Singleton
class ReportRepository @Inject constructor(
    private val reportDao: ReportDao,
    private val api: DisasterConnectApi,
    private val tokenStore: TokenStore,
    private val errorParser: ApiErrorParser
) {
    fun observeMyReports(): Flow<List<Report>> =
        reportDao.observeAllReports().map { list -> list.map { it.toDomain() } }

    fun observeReportByLocalId(localId: Long): Flow<Report?> =
        reportDao.observeReportByLocalId(localId).map { it?.toDomain() }

    fun observeReportImages(localId: Long): Flow<List<ReportImage>> =
        reportDao.observeImagesForReport(localId).map { list -> list.map { it.toDomain() } }

    /**
     * Offline-first creation:
     * 1) Always persists the report & local image paths into Room first.
     * 2) Attempts POST /reports; once synced with a serverId, uploads pending compressed images.
     * 3) If offline or network fails, keeps rows in Room without losing data.
     */
    suspend fun createReport(
        category: ReportCategory,
        description: String,
        latitude: Double,
        longitude: Double,
        localImagePaths: List<String> = emptyList(),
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
            updatedAt = nowIso
        )

        onProgress("Saving report locally...")
        val localId = reportDao.insertReport(localEntity)

        if (localImagePaths.isNotEmpty()) {
            val pendingImages = localImagePaths.take(MAX_REPORT_IMAGES).map { path ->
                ReportImageEntity(
                    reportLocalId = localId,
                    localUri = path,
                    remoteUrl = null,
                    createdAt = nowIso
                )
            }
            reportDao.insertImages(pendingImages)
        }

        val synced = syncSingleReport(localId, onProgress)
        val remainingPending = reportDao.getPendingImagesForReport(localId).size
        val uploadedCount = (localImagePaths.take(MAX_REPORT_IMAGES).size - remainingPending).coerceAtLeast(0)
        val latestReport = reportDao.getReportByLocalId(localId)

        ReportSubmissionResult(
            localId = localId,
            syncedReport = synced,
            uploadedImages = uploadedCount,
            totalImages = localImagePaths.take(MAX_REPORT_IMAGES).size,
            warningMessage = latestReport?.lastError
        )
    }

    suspend fun syncSingleReport(
        localId: Long,
        onProgress: (String) -> Unit = {}
    ): Boolean {
        val current = reportDao.getReportByLocalId(localId) ?: return false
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
                        reportDao.updateReport(
                            current.copy(
                                syncState = SyncState.PENDING,
                                retryCount = current.retryCount + 1,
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
                    val nextState = if (response.code() in 400..499 && response.code() != 429 && response.code() != 401) {
                        SyncState.FAILED
                    } else {
                        SyncState.PENDING
                    }
                    reportDao.updateReport(
                        current.copy(
                            syncState = nextState,
                            retryCount = current.retryCount + 1,
                            lastError = parsed.message
                        )
                    )
                    false
                }
            } catch (io: IOException) {
                reportDao.updateReport(
                    current.copy(
                        syncState = SyncState.PENDING,
                        retryCount = current.retryCount + 1,
                        lastError = "Offline — queued for sync"
                    )
                )
                false
            } catch (t: Throwable) {
                reportDao.updateReport(
                    current.copy(
                        syncState = SyncState.PENDING,
                        retryCount = current.retryCount + 1,
                        lastError = errorParser.parse(t).message
                    )
                )
                false
            }

            if (!syncedRemote) return false
        }

        val resolvedServerId = serverId ?: return false
        return uploadPendingImages(localId, resolvedServerId, onProgress)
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

        onProgress("Uploading ${filesWithMedia.size} photo(s)...")
        return try {
            val parts = filesWithMedia.map { file ->
                val mimeType = when (file.extension.lowercase()) {
                    "png" -> "image/png"
                    "webp" -> "image/webp"
                    else -> "image/jpeg"
                }
                MultipartBody.Part.createFormData(
                    name = "images",
                    filename = file.name,
                    body = file.asRequestBody(mimeType.toMediaType())
                )
            }
            val uploaded = api.uploadReportImages(serverId, parts)
            reportDao.deletePendingImagesForReport(localId)
            reportDao.insertImages(uploaded.images.map { it.toEntity(localId) })
            reportDao.updateSyncState(localId, SyncState.SYNCED, null)
            onProgress("Uploaded ${uploaded.images.size} photo(s).")
            true
        } catch (t: Throwable) {
            val message = "Report saved, image upload pending: ${errorParser.parse(t).message}"
            reportDao.updateSyncState(localId, SyncState.SYNCED, message)
            false
        }
    }

    suspend fun syncPendingReports(): Int {
        val pending = reportDao.getReportsBySyncStates(listOf(SyncState.PENDING, SyncState.FAILED))
        var syncedCount = 0
        for (item in pending) {
            if (syncSingleReport(item.localId)) {
                syncedCount++
            }
        }
        return syncedCount
    }

    suspend fun refreshMyReportsFromServer(): Result<Unit> = runCatching {
        syncPendingReports()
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

        fun resolveImageUrl(pathOrUrl: String?): String? {
            if (pathOrUrl.isNullOrBlank()) return null
            if (pathOrUrl.startsWith("http://") || pathOrUrl.startsWith("https://") || pathOrUrl.startsWith("file://")) {
                return pathOrUrl
            }
            val file = File(pathOrUrl)
            if (file.isAbsolute && file.exists()) {
                return pathOrUrl
            }
            val base = BuildConfig.API_BASE_URL.trimEnd('/')
            val normalizedPath = if (pathOrUrl.startsWith('/')) pathOrUrl else "/$pathOrUrl"
            return "$base$normalizedPath"
        }
    }
}
