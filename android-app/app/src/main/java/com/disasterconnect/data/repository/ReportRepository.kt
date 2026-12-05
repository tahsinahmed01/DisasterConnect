package com.disasterconnect.data.repository

import com.disasterconnect.data.local.dao.ReportDao
import com.disasterconnect.data.local.entity.ReportEntity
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
import java.io.IOException
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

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
     * 1) Always persists into Room first with a client-generated UUID and PENDING state.
     * 2) Immediately attempts POST /reports; if online, transitions to SYNCED with serverId.
     * 3) If offline or network fails, leaves the row PENDING without losing data.
     */
    suspend fun createReport(
        category: ReportCategory,
        description: String,
        latitude: Double,
        longitude: Double
    ): Result<Long> = runCatching {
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

        val localId = reportDao.insertReport(localEntity)
        syncSingleReport(localId)
        localId
    }

    suspend fun syncSingleReport(localId: Long): Boolean {
        val current = reportDao.getReportByLocalId(localId) ?: return false
        if (current.syncState == SyncState.SYNCED) return true

        reportDao.updateSyncState(localId, SyncState.SYNCING, null)

        return try {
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
}
