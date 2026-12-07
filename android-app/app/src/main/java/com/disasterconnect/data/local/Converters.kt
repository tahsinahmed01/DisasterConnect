package com.disasterconnect.data.local

import androidx.room.TypeConverter
import com.disasterconnect.domain.model.AnnouncementSeverity
import com.disasterconnect.domain.model.FacilityType
import com.disasterconnect.domain.model.ReportCategory
import com.disasterconnect.domain.model.ReportStatus
import com.disasterconnect.domain.model.SyncState
import com.disasterconnect.domain.model.UserRole

class Converters {
    @TypeConverter
    fun fromUserRole(role: UserRole): String = role.apiValue

    @TypeConverter
    fun toUserRole(value: String): UserRole = UserRole.fromApi(value)

    @TypeConverter
    fun fromReportCategory(category: ReportCategory): String = category.apiValue

    @TypeConverter
    fun toReportCategory(value: String): ReportCategory = ReportCategory.fromApi(value)

    @TypeConverter
    fun fromReportStatus(status: ReportStatus): String = status.apiValue

    @TypeConverter
    fun toReportStatus(value: String): ReportStatus = ReportStatus.fromApi(value)

    @TypeConverter
    fun fromSyncState(state: SyncState): String = state.name

    @TypeConverter
    fun toSyncState(value: String): SyncState = SyncState.fromName(value)

    @TypeConverter
    fun fromFacilityType(type: FacilityType): String = type.apiValue

    @TypeConverter
    fun toFacilityType(value: String): FacilityType = FacilityType.fromApi(value)

    @TypeConverter
    fun fromAnnouncementSeverity(severity: AnnouncementSeverity): String = severity.apiValue

    @TypeConverter
    fun toAnnouncementSeverity(value: String): AnnouncementSeverity =
        AnnouncementSeverity.fromApi(value)
}
