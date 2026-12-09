package com.disasterconnect.data.remote

import com.disasterconnect.data.local.entity.AnnouncementEntity
import com.disasterconnect.data.local.entity.FacilityEntity
import com.disasterconnect.data.local.entity.ReportEntity
import com.disasterconnect.data.local.entity.ReportImageEntity
import com.disasterconnect.data.local.entity.UserEntity
import com.disasterconnect.data.remote.dto.AnnouncementDto
import com.disasterconnect.data.remote.dto.AdminStatsDto
import com.disasterconnect.data.remote.dto.FacilityDto
import com.disasterconnect.data.remote.dto.ReportDetailDto
import com.disasterconnect.data.remote.dto.ReportDto
import com.disasterconnect.data.remote.dto.ReportImageDto
import com.disasterconnect.data.remote.dto.StatusHistoryEntryDto
import com.disasterconnect.data.remote.dto.UserDto
import com.disasterconnect.domain.model.AdminStats
import com.disasterconnect.domain.model.AffectedArea
import com.disasterconnect.domain.model.AnnouncementSeverity
import com.disasterconnect.domain.model.DailyReportCount
import com.disasterconnect.domain.model.FacilityType
import com.disasterconnect.domain.model.ReportCategory
import com.disasterconnect.domain.model.ReportStatus
import com.disasterconnect.domain.model.StatusHistoryEntry
import com.disasterconnect.domain.model.SyncState
import com.disasterconnect.domain.model.User
import com.disasterconnect.domain.model.UserRole

fun UserDto.toDomain(): User = User(
    id = id,
    name = name,
    email = email,
    phone = phone,
    role = UserRole.fromApi(role),
    isApproved = isApproved,
    createdAt = createdAt
)

fun UserDto.toEntity(): UserEntity = UserEntity(
    id = id,
    name = name,
    email = email,
    phone = phone,
    role = UserRole.fromApi(role),
    isApproved = isApproved,
    createdAt = createdAt
)

fun ReportDto.toEntity(existingLocalId: Long = 0): ReportEntity = ReportEntity(
    localId = existingLocalId,
    serverId = id,
    clientUuid = clientUuid,
    userId = userId,
    category = ReportCategory.fromApi(category),
    description = description,
    latitude = lat,
    longitude = lng,
    priorityScore = priorityScore,
    status = ReportStatus.fromApi(status),
    syncState = SyncState.SYNCED,
    retryCount = 0,
    createdAt = createdAt,
    updatedAt = updatedAt,
    assignedVolunteerId = assignedVolunteerId,
    isFlagged = isFlagged,
    lastError = null,
    origin = "REMOTE"
)

fun ReportImageDto.toEntity(reportLocalId: Long): ReportImageEntity = ReportImageEntity(
    serverId = id,
    reportLocalId = reportLocalId,
    localUri = null,
    remoteUrl = url,
    mediaType = mediaType,
    createdAt = createdAt
)

fun StatusHistoryEntryDto.toDomain(): StatusHistoryEntry = StatusHistoryEntry(
    id = id,
    changedBy = changedBy,
    oldStatus = oldStatus?.let { ReportStatus.fromApi(it) },
    newStatus = ReportStatus.fromApi(newStatus),
    note = note,
    createdAt = createdAt
)

fun FacilityDto.toEntity(overrideDistanceMeters: Double? = distanceM): FacilityEntity = FacilityEntity(
    id = id,
    name = name,
    type = FacilityType.fromApi(type),
    latitude = lat,
    longitude = lng,
    address = address,
    capacity = capacity,
    phone = phone,
    isActive = isActive,
    distanceMeters = overrideDistanceMeters,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun AnnouncementDto.toEntity(): AnnouncementEntity = AnnouncementEntity(
    id = id,
    title = title,
    body = body,
    severity = AnnouncementSeverity.fromApi(severity),
    createdBy = createdBy,
    isPublished = isPublished,
    publishedAt = publishedAt,
    createdAt = createdAt
)

fun ReportDetailDto.toReportDto(): ReportDto = ReportDto(
    id = id,
    clientUuid = clientUuid,
    userId = userId,
    category = category,
    description = description,
    lat = lat,
    lng = lng,
    priorityScore = priorityScore,
    status = status,
    isFlagged = isFlagged,
    assignedVolunteerId = assignedVolunteerId,
    createdAt = createdAt,
    updatedAt = updatedAt,
    images = images
)

fun AdminStatsDto.toDomain(): AdminStats = AdminStats(
    totalReports = totalReports,
    flaggedReports = flaggedReports,
    pendingVolunteers = pendingVolunteers,
    activeApprovedVolunteers = activeApprovedVolunteers,
    totalUsers = totalUsers,
    activeFacilities = activeFacilities,
    publishedAnnouncements = publishedAnnouncements,
    avgResponseMinutes = avgResponseMinutes,
    avgResolutionMinutes = avgResolutionMinutes,
    reportsPerDay = reportsPerDay.map { DailyReportCount(date = it.date, count = it.count) },
    topAffectedAreas = topAffectedAreas.map { AffectedArea(lat = it.lat, lng = it.lng, count = it.count) },
    reportsByStatus = reportsByStatus,
    reportsByCategory = reportsByCategory
)
