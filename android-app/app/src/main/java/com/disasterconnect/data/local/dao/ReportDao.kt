package com.disasterconnect.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.disasterconnect.data.local.entity.ReportEntity
import com.disasterconnect.data.local.entity.ReportImageEntity
import com.disasterconnect.domain.model.SyncState
import kotlinx.coroutines.flow.Flow

@Dao
interface ReportDao {
    @Query("SELECT * FROM reports ORDER BY created_at DESC, local_id DESC")
    fun observeAllReports(): Flow<List<ReportEntity>>

    @Query("SELECT * FROM reports WHERE user_id = :userId ORDER BY created_at DESC, local_id DESC")
    fun observeReportsByUserId(userId: String): Flow<List<ReportEntity>>

    @Query("SELECT * FROM reports ORDER BY priority_score DESC, created_at ASC, local_id ASC")
    fun observeResponderFeed(): Flow<List<ReportEntity>>

    @Query("SELECT * FROM reports WHERE local_id = :localId LIMIT 1")
    fun observeReportByLocalId(localId: Long): Flow<ReportEntity?>

    @Query("SELECT * FROM reports WHERE local_id = :localId LIMIT 1")
    suspend fun getReportByLocalId(localId: Long): ReportEntity?

    @Query("SELECT * FROM reports WHERE client_uuid = :clientUuid LIMIT 1")
    suspend fun getReportByClientUuid(clientUuid: String): ReportEntity?

    @Query("SELECT * FROM reports WHERE server_id = :serverId LIMIT 1")
    suspend fun getReportByServerId(serverId: String): ReportEntity?

    @Query("SELECT * FROM reports WHERE sync_state IN (:states) ORDER BY created_at ASC, local_id ASC")
    suspend fun getReportsBySyncStates(states: List<SyncState>): List<ReportEntity>

    @Query("SELECT * FROM reports WHERE server_id IS NOT NULL AND local_id IN (SELECT DISTINCT report_local_id FROM report_images WHERE server_id IS NULL)")
    suspend fun getSyncedReportsWithPendingImages(): List<ReportEntity>

    @Query("UPDATE reports SET sync_state = 'PENDING', retry_count = 0, last_error = NULL WHERE local_id = :localId")
    suspend fun resetReportForRetry(localId: Long)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertReport(report: ReportEntity): Long

    @Update
    suspend fun updateReport(report: ReportEntity)

    @Query(
        "UPDATE reports SET sync_state = :syncState, last_error = :lastError WHERE local_id = :localId"
    )
    suspend fun updateSyncState(localId: Long, syncState: SyncState, lastError: String? = null)

    @Query("SELECT * FROM report_images WHERE report_local_id = :reportLocalId ORDER BY local_id ASC")
    fun observeImagesForReport(reportLocalId: Long): Flow<List<ReportImageEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertImages(images: List<ReportImageEntity>)

    @Query("DELETE FROM report_images WHERE report_local_id = :reportLocalId AND server_id IS NOT NULL")
    suspend fun deleteSyncedImagesForReport(reportLocalId: Long)

    @Query("SELECT * FROM report_images WHERE report_local_id = :reportLocalId AND server_id IS NULL ORDER BY local_id ASC")
    suspend fun getPendingImagesForReport(reportLocalId: Long): List<ReportImageEntity>

    @Query("DELETE FROM report_images WHERE report_local_id = :reportLocalId AND server_id IS NULL")
    suspend fun deletePendingImagesForReport(reportLocalId: Long)

    @Query("DELETE FROM reports")
    suspend fun clearAll()
}
