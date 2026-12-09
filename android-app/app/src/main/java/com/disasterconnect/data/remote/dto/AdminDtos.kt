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
data class DailyReportCountDto(
    val date: String,
    val count: Int
)

@Serializable
data class AffectedAreaDto(
    val lat: Double,
    val lng: Double,
    val count: Int
)

@Serializable
data class AdminStatsDto(
    @SerialName("total_reports")
    val totalReports: Int,
    @SerialName("flagged_reports")
    val flaggedReports: Int,
    @SerialName("pending_volunteers")
    val pendingVolunteers: Int,
    @SerialName("active_approved_volunteers")
    val activeApprovedVolunteers: Int = 0,
    @SerialName("total_users")
    val totalUsers: Int,
    @SerialName("active_facilities")
    val activeFacilities: Int,
    @SerialName("published_announcements")
    val publishedAnnouncements: Int,
    @SerialName("avg_response_minutes")
    val avgResponseMinutes: Double? = null,
    @SerialName("avg_resolution_minutes")
    val avgResolutionMinutes: Double? = null,
    @SerialName("reports_per_day")
    val reportsPerDay: List<DailyReportCountDto> = emptyList(),
    @SerialName("top_affected_areas")
    val topAffectedAreas: List<AffectedAreaDto> = emptyList(),
    @SerialName("reports_by_status")
    val reportsByStatus: Map<String, Int> = emptyMap(),
    @SerialName("reports_by_category")
    val reportsByCategory: Map<String, Int> = emptyMap()
)
