package com.disasterconnect.data.remote

import com.disasterconnect.data.remote.dto.AdminStatsDto
import com.disasterconnect.data.remote.dto.AffectedAreaDto
import com.disasterconnect.data.remote.dto.AnnouncementDto
import com.disasterconnect.data.remote.dto.DailyReportCountDto
import com.disasterconnect.data.remote.dto.FacilityDto
import com.disasterconnect.data.remote.dto.ReportDto
import com.disasterconnect.data.remote.dto.ReportImageDto
import com.disasterconnect.data.remote.dto.StatusHistoryEntryDto
import com.disasterconnect.data.remote.dto.UserDto
import com.disasterconnect.domain.model.AnnouncementSeverity
import com.disasterconnect.domain.model.FacilityType
import com.disasterconnect.domain.model.ReportCategory
import com.disasterconnect.domain.model.ReportStatus
import com.disasterconnect.domain.model.SyncState
import com.disasterconnect.domain.model.UserRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainMappersTest {

    @Test
    fun `maps ReportDto to synced ReportEntity preserving existing localId`() {
        val dto = ReportDto(
            id = "srv-123",
            clientUuid = "cli-456",
            userId = "usr-1",
            category = "road_blockage",
            description = "Fallen tree blocking road",
            lat = 24.8949,
            lng = 91.8687,
            priorityScore = 5,
            status = "under_review",
            isFlagged = false,
            assignedVolunteerId = null,
            createdAt = "2026-12-05T10:00:00Z",
            updatedAt = "2026-12-05T10:05:00Z",
            images = listOf(
                ReportImageDto(
                    id = "img-1",
                    url = "/uploads/a.jpg",
                    createdAt = "2026-12-05T10:00:00Z"
                )
            )
        )

        val entity = dto.toEntity(existingLocalId = 42L)

        assertEquals(42L, entity.localId)
        assertEquals("srv-123", entity.serverId)
        assertEquals("cli-456", entity.clientUuid)
        assertEquals(ReportCategory.ROAD_BLOCKAGE, entity.category)
        assertEquals(ReportStatus.UNDER_REVIEW, entity.status)
        assertEquals(SyncState.SYNCED, entity.syncState)
        assertEquals(5, entity.priorityScore)
    }

    @Test
    fun `maps UserDto to domain and entity accurately`() {
        val dto = UserDto(
            id = "u-vol",
            name = "Rahim Volunteer",
            email = "volunteer@disasterconnect.dev",
            phone = "+8801700000002",
            role = "volunteer",
            isApproved = true,
            createdAt = "2026-12-05T09:00:00Z"
        )

        val domain = dto.toDomain()
        val entity = dto.toEntity()

        assertEquals(UserRole.VOLUNTEER, domain.role)
        assertTrue(domain.isApproved)
        assertEquals(domain.id, entity.id)
        assertEquals(UserRole.VOLUNTEER, entity.role)
    }

    @Test
    fun `maps FacilityDto and AnnouncementDto preserving enum fallbacks and distances`() {
        val facilityDto = FacilityDto(
            id = "fac-1",
            name = "Osmani Hospital",
            type = "hospital",
            lat = 24.901,
            lng = 91.852,
            address = "Medical Road",
            capacity = 200,
            phone = "999",
            isActive = true,
            distanceM = 450.5,
            createdAt = "2026-12-05T08:00:00Z",
            updatedAt = "2026-12-05T08:00:00Z"
        )
        val announcementDto = AnnouncementDto(
            id = "ann-1",
            title = "Flash Flood Warning",
            body = "Seek high ground near Surma river",
            severity = "critical",
            createdBy = "admin-1",
            isPublished = true,
            publishedAt = "2026-12-05T08:30:00Z",
            createdAt = "2026-12-05T08:00:00Z"
        )

        val facilityEntity = facilityDto.toEntity()
        val announcementEntity = announcementDto.toEntity()

        assertEquals(FacilityType.HOSPITAL, facilityEntity.type)
        assertEquals(450.5, facilityEntity.distanceMeters!!, 0.01)
        assertEquals(AnnouncementSeverity.CRITICAL, announcementEntity.severity)
        assertTrue(announcementEntity.isPublished)
    }

    @Test
    fun `maps StatusHistoryEntryDto and Phase 4 AdminStatsDto to domain`() {
        val historyDto = StatusHistoryEntryDto(
            id = "h-1",
            changedBy = null,
            oldStatus = null,
            newStatus = "submitted",
            note = "Initial report",
            createdAt = "2026-12-09T10:00:00Z"
        )
        val statsDto = AdminStatsDto(
            totalReports = 12,
            flaggedReports = 1,
            pendingVolunteers = 2,
            activeApprovedVolunteers = 5,
            totalUsers = 20,
            activeFacilities = 15,
            publishedAnnouncements = 3,
            avgResponseMinutes = 14.25,
            avgResolutionMinutes = 52.5,
            reportsPerDay = listOf(DailyReportCountDto("2026-12-09", 4)),
            topAffectedAreas = listOf(AffectedAreaDto(24.89, 91.87, 6)),
            reportsByStatus = mapOf("submitted" to 4, "resolved" to 8),
            reportsByCategory = mapOf("flood" to 7, "medical" to 5)
        )

        val history = historyDto.toDomain()
        val stats = statsDto.toDomain()

        assertNull(history.oldStatus)
        assertEquals(ReportStatus.SUBMITTED, history.newStatus)
        assertEquals(5, stats.activeApprovedVolunteers)
        assertEquals(14.25, stats.avgResponseMinutes!!, 0.001)
        assertEquals(52.5, stats.avgResolutionMinutes!!, 0.001)
        assertEquals(1, stats.reportsPerDay.size)
        assertEquals(24.89, stats.topAffectedAreas.first().lat, 0.001)
    }
}
