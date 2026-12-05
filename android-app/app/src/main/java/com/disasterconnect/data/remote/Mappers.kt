package com.disasterconnect.data.remote

import com.disasterconnect.data.local.entity.ReportEntity
import com.disasterconnect.data.local.entity.ReportImageEntity
import com.disasterconnect.data.local.entity.UserEntity
import com.disasterconnect.data.remote.dto.ReportDto
import com.disasterconnect.data.remote.dto.ReportImageDto
import com.disasterconnect.data.remote.dto.StatusHistoryEntryDto
import com.disasterconnect.data.remote.dto.UserDto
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
    lastError = null
)

fun ReportImageDto.toEntity(reportLocalId: Long): ReportImageEntity = ReportImageEntity(
    serverId = id,
    reportLocalId = reportLocalId,
    localUri = null,
    remoteUrl = url,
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
