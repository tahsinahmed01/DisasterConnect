package com.disasterconnect.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.disasterconnect.domain.model.Report
import com.disasterconnect.domain.model.ReportCategory
import com.disasterconnect.domain.model.ReportStatus
import com.disasterconnect.domain.model.SyncState

@Entity(
    tableName = "reports",
    indices = [
        Index(value = ["client_uuid"], unique = true),
        Index(value = ["server_id"], unique = true)
    ]
)
data class ReportEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "local_id")
    val localId: Long = 0,
    @ColumnInfo(name = "server_id")
    val serverId: String? = null,
    @ColumnInfo(name = "client_uuid")
    val clientUuid: String,
    @ColumnInfo(name = "user_id")
    val userId: String? = null,
    val category: ReportCategory,
    val description: String,
    val latitude: Double,
    val longitude: Double,
    @ColumnInfo(name = "priority_score")
    val priorityScore: Int = 0,
    val status: ReportStatus = ReportStatus.SUBMITTED,
    @ColumnInfo(name = "sync_state")
    val syncState: SyncState = SyncState.PENDING,
    @ColumnInfo(name = "retry_count")
    val retryCount: Int = 0,
    @ColumnInfo(name = "created_at")
    val createdAt: String,
    @ColumnInfo(name = "updated_at")
    val updatedAt: String = createdAt,
    @ColumnInfo(name = "assigned_volunteer_id")
    val assignedVolunteerId: String? = null,
    @ColumnInfo(name = "is_flagged")
    val isFlagged: Boolean = false,
    @ColumnInfo(name = "last_error")
    val lastError: String? = null,
    @ColumnInfo(name = "origin", defaultValue = "'LOCAL'")
    val origin: String = "LOCAL"
) {
    fun toDomain(): Report = Report(
        localId = localId,
        serverId = serverId,
        clientUuid = clientUuid,
        userId = userId,
        category = category,
        description = description,
        latitude = latitude,
        longitude = longitude,
        priorityScore = priorityScore,
        status = status,
        syncState = syncState,
        retryCount = retryCount,
        createdAt = createdAt,
        updatedAt = updatedAt,
        assignedVolunteerId = assignedVolunteerId,
        isFlagged = isFlagged,
        lastError = lastError,
        origin = origin
    )
}
