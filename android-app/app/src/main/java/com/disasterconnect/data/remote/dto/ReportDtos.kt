package com.disasterconnect.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class CreateReportRequestDto(
    @SerialName("client_uuid")
    val clientUuid: String,
    val category: String,
    val description: String,
    val lat: Double,
    val lng: Double
)

@Serializable
data class ReportImageDto(
    val id: String,
    val url: String,
    @SerialName("media_type")
    val mediaType: String = "image",
    @SerialName("created_at")
    val createdAt: String
)

@Serializable
data class ReportDto(
    val id: String,
    @SerialName("client_uuid")
    val clientUuid: String,
    @SerialName("user_id")
    val userId: String,
    val category: String,
    val description: String,
    val lat: Double,
    val lng: Double,
    @SerialName("priority_score")
    val priorityScore: Int,
    val status: String,
    @SerialName("is_flagged")
    val isFlagged: Boolean,
    @SerialName("assigned_volunteer_id")
    val assignedVolunteerId: String? = null,
    @SerialName("created_at")
    val createdAt: String,
    @SerialName("updated_at")
    val updatedAt: String,
    val images: List<ReportImageDto> = emptyList()
)

@Serializable
data class StatusHistoryEntryDto(
    val id: String,
    @SerialName("changed_by")
    val changedBy: String? = null,
    @SerialName("old_status")
    val oldStatus: String? = null,
    @SerialName("new_status")
    val newStatus: String,
    val note: String? = null,
    @SerialName("created_at")
    val createdAt: String
)

@Serializable
data class ReportDetailDto(
    val id: String,
    @SerialName("client_uuid")
    val clientUuid: String,
    @SerialName("user_id")
    val userId: String,
    val category: String,
    val description: String,
    val lat: Double,
    val lng: Double,
    @SerialName("priority_score")
    val priorityScore: Int,
    val status: String,
    @SerialName("is_flagged")
    val isFlagged: Boolean,
    @SerialName("assigned_volunteer_id")
    val assignedVolunteerId: String? = null,
    @SerialName("created_at")
    val createdAt: String,
    @SerialName("updated_at")
    val updatedAt: String,
    val images: List<ReportImageDto> = emptyList(),
    @SerialName("image_urls")
    val imageUrls: List<String> = emptyList(),
    @SerialName("status_history")
    val statusHistory: List<StatusHistoryEntryDto> = emptyList()
)

@Serializable
data class UploadImagesResponseDto(
    val images: List<ReportImageDto>
)

@Serializable
data class PageMetaDto(
    val limit: Int,
    val offset: Int,
    val total: Int
)

@Serializable
data class ReportListDto(
    val data: List<ReportDto>,
    val meta: PageMetaDto
)

@Serializable
data class ResponderPageMetaDto(
    val page: Int,
    val limit: Int,
    val offset: Int,
    val total: Int
)

@Serializable
data class ResponderReportListDto(
    val data: List<ReportDto>,
    val meta: ResponderPageMetaDto
)

@Serializable
data class UpdateStatusRequestDto(
    val status: String,
    val note: String? = null,
    @SerialName("volunteer_id")
    val volunteerId: String? = null
)
