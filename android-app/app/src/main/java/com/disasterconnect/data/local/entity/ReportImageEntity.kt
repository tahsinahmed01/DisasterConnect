package com.disasterconnect.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.disasterconnect.domain.model.ReportImage

@Entity(
    tableName = "report_images",
    foreignKeys = [
        ForeignKey(
            entity = ReportEntity::class,
            parentColumns = ["local_id"],
            childColumns = ["report_local_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["report_local_id"]),
        Index(value = ["server_id"], unique = true)
    ]
)
data class ReportImageEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "local_id")
    val localId: Long = 0,
    @ColumnInfo(name = "server_id")
    val serverId: String? = null,
    @ColumnInfo(name = "report_local_id")
    val reportLocalId: Long,
    @ColumnInfo(name = "local_uri")
    val localUri: String? = null,
    @ColumnInfo(name = "remote_url")
    val remoteUrl: String? = null,
    @ColumnInfo(name = "media_type", defaultValue = "'image'")
    val mediaType: String = "image",
    @ColumnInfo(name = "created_at")
    val createdAt: String
) {
    fun toDomain(): ReportImage = ReportImage(
        localId = localId,
        serverId = serverId,
        reportLocalId = reportLocalId,
        localUri = localUri,
        remoteUrl = remoteUrl,
        mediaType = mediaType,
        createdAt = createdAt
    )
}
