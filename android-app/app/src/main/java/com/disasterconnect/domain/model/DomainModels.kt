package com.disasterconnect.domain.model

enum class UserRole(val apiValue: String, val label: String) {
    CITIZEN("citizen", "Citizen"),
    VOLUNTEER("volunteer", "Volunteer"),
    ADMIN("admin", "Admin");

    companion object {
        fun fromApi(value: String): UserRole =
            entries.firstOrNull { it.apiValue.equals(value, ignoreCase = true) } ?: CITIZEN
    }
}

enum class ReportCategory(val apiValue: String, val label: String) {
    FLOOD("flood", "Flood"),
    FIRE("fire", "Fire"),
    MEDICAL("medical", "Medical"),
    ROAD_BLOCKAGE("road_blockage", "Road Blockage"),
    MISSING_PERSON("missing_person", "Missing Person"),
    OTHER("other", "Other");

    companion object {
        fun fromApi(value: String): ReportCategory =
            entries.firstOrNull { it.apiValue.equals(value, ignoreCase = true) } ?: OTHER
    }
}

enum class ReportStatus(val apiValue: String, val label: String) {
    SUBMITTED("submitted", "Submitted"),
    UNDER_REVIEW("under_review", "Under Review"),
    ASSIGNED("assigned", "Assigned"),
    IN_PROGRESS("in_progress", "In Progress"),
    RESOLVED("resolved", "Resolved"),
    REJECTED("rejected", "Rejected"),
    FLAGGED("flagged", "Flagged");

    companion object {
        fun fromApi(value: String): ReportStatus =
            entries.firstOrNull { it.apiValue.equals(value, ignoreCase = true) } ?: SUBMITTED
    }
}

enum class SyncState(val label: String) {
    PENDING("Pending Sync"),
    SYNCING("Syncing"),
    SYNCED("Synced"),
    FAILED("Sync Failed");

    companion object {
        fun fromName(value: String): SyncState =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: PENDING
    }
}

data class User(
    val id: String,
    val name: String,
    val email: String,
    val phone: String?,
    val role: UserRole,
    val isApproved: Boolean,
    val createdAt: String
)

data class ReportImage(
    val localId: Long,
    val serverId: String?,
    val reportLocalId: Long,
    val localUri: String?,
    val remoteUrl: String?,
    val mediaType: String = "image",
    val createdAt: String
)

data class Report(
    val localId: Long,
    val serverId: String?,
    val clientUuid: String,
    val userId: String?,
    val category: ReportCategory,
    val description: String,
    val latitude: Double,
    val longitude: Double,
    val priorityScore: Int,
    val status: ReportStatus,
    val syncState: SyncState,
    val retryCount: Int,
    val createdAt: String,
    val updatedAt: String,
    val assignedVolunteerId: String?,
    val isFlagged: Boolean,
    val lastError: String?,
    val origin: String = "LOCAL"
)

data class StatusHistoryEntry(
    val id: String,
    val changedBy: String?,
    val oldStatus: ReportStatus?,
    val newStatus: ReportStatus,
    val note: String?,
    val createdAt: String
)

enum class FacilityType(val apiValue: String, val label: String) {
    SHELTER("shelter", "Shelter"),
    HOSPITAL("hospital", "Hospital"),
    RELIEF_CENTER("relief_center", "Relief Center");

    companion object {
        fun fromApi(value: String): FacilityType =
            entries.firstOrNull { it.apiValue.equals(value, ignoreCase = true) } ?: SHELTER
    }
}

enum class AnnouncementSeverity(val apiValue: String, val label: String) {
    INFO("info", "Info"),
    WARNING("warning", "Warning"),
    CRITICAL("critical", "Critical");

    companion object {
        fun fromApi(value: String): AnnouncementSeverity =
            entries.firstOrNull { it.apiValue.equals(value, ignoreCase = true) } ?: INFO
    }
}

data class Facility(
    val id: String,
    val name: String,
    val type: FacilityType,
    val latitude: Double,
    val longitude: Double,
    val address: String?,
    val capacity: Int?,
    val phone: String?,
    val isActive: Boolean,
    val distanceMeters: Double?,
    val createdAt: String,
    val updatedAt: String
)

data class Announcement(
    val id: String,
    val title: String,
    val body: String,
    val severity: AnnouncementSeverity,
    val createdBy: String?,
    val isPublished: Boolean,
    val publishedAt: String?,
    val createdAt: String
)

data class DailyReportCount(
    val date: String,
    val count: Int
)

data class AffectedArea(
    val lat: Double,
    val lng: Double,
    val count: Int
)

data class AdminStats(
    val totalReports: Int,
    val flaggedReports: Int,
    val pendingVolunteers: Int,
    val activeApprovedVolunteers: Int = 0,
    val totalUsers: Int,
    val activeFacilities: Int,
    val publishedAnnouncements: Int,
    val avgResponseMinutes: Double? = null,
    val avgResolutionMinutes: Double? = null,
    val reportsPerDay: List<DailyReportCount> = emptyList(),
    val topAffectedAreas: List<AffectedArea> = emptyList(),
    val reportsByStatus: Map<String, Int>,
    val reportsByCategory: Map<String, Int>
)
