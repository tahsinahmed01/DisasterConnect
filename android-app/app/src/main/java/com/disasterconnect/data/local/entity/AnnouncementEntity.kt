package com.disasterconnect.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.disasterconnect.domain.model.Announcement
import com.disasterconnect.domain.model.AnnouncementSeverity

@Entity(tableName = "announcements")
data class AnnouncementEntity(
    @PrimaryKey
    val id: String,
    val title: String,
    val body: String,
    val severity: AnnouncementSeverity,
    @ColumnInfo(name = "created_by")
    val createdBy: String? = null,
    @ColumnInfo(name = "is_published")
    val isPublished: Boolean,
    @ColumnInfo(name = "published_at")
    val publishedAt: String? = null,
    @ColumnInfo(name = "created_at")
    val createdAt: String
) {
    fun toDomain(): Announcement = Announcement(
        id = id,
        title = title,
        body = body,
        severity = severity,
        createdBy = createdBy,
        isPublished = isPublished,
        publishedAt = publishedAt,
        createdAt = createdAt
    )
}
