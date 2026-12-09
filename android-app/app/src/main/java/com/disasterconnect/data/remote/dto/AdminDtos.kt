package com.disasterconnect.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class FlagReportRequestDto(
    @SerialName("is_flagged")
    val isFlagged: Boolean = true,
    val note: String? = null
)

@Serializable
data class UpdatePriorityRequestDto(
    @SerialName("priority_score")
    val priorityScore: Int,
    val note: String? = null
)

@Serializable
data class AdminStatsDto(
    @SerialName("total_reports")
    val totalReports: Int,
    @SerialName("flagged_reports")
    val flaggedReports: Int,
    @SerialName("pending_volunteers")
    val pendingVolunteers: Int,
    @SerialName("total_users")
    val totalUsers: Int,
    @SerialName("active_facilities")
    val activeFacilities: Int,
    @SerialName("published_announcements")
    val publishedAnnouncements: Int,
    @SerialName("reports_by_status")
    val reportsByStatus: Map<String, Int> = emptyMap(),
    @SerialName("reports_by_category")
    val reportsByCategory: Map<String, Int> = emptyMap()
)
