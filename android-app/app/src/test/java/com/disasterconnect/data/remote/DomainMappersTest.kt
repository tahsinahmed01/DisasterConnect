package com.disasterconnect.data.remote

import com.disasterconnect.data.remote.dto.ReportDto
import com.disasterconnect.data.remote.dto.ReportImageDto
import com.disasterconnect.domain.model.ReportCategory
import com.disasterconnect.domain.model.ReportStatus
import com.disasterconnect.domain.model.SyncState
import org.junit.Assert.assertEquals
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
}
