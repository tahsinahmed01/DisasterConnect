package com.disasterconnect.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class AnnouncementDto(
    val id: String,
    val title: String,
    val body: String,
    val severity: String,
    @SerialName("created_by")
    val createdBy: String? = null,
    @SerialName("is_published")
    val isPublished: Boolean = true,
    @SerialName("published_at")
    val publishedAt: String? = null,
    @SerialName("created_at")
    val createdAt: String
)

@Serializable
data class AnnouncementListDto(
    val data: List<AnnouncementDto>,
    val meta: PageMetaDto
)
