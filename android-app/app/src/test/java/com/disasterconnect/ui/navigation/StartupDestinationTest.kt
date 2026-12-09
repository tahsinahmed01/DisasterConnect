package com.disasterconnect.ui.navigation

import com.disasterconnect.domain.model.User
import com.disasterconnect.domain.model.UserRole
import com.disasterconnect.ui.reports.CreateReportUiState
import org.junit.Assert.assertEquals
import org.junit.Test

class StartupDestinationTest {

    private fun user(role: UserRole, approved: Boolean) = User(
        id = "u-1",
        name = "Test User",
        email = "user@disasterconnect.dev",
        phone = null,
        role = role,
        isApproved = approved,
        createdAt = "2026-12-09T00:00:00Z"
    )

    @Test
    fun `routes each user role and approval status to the expected destination`() {
        assertEquals(StartupDestination.CitizenHome, StartupViewModel.destinationForUser(null))
        assertEquals(
            StartupDestination.CitizenHome,
            StartupViewModel.destinationForUser(user(UserRole.CITIZEN, approved = true))
        )
        assertEquals(
            StartupDestination.VolunteerPending,
            StartupViewModel.destinationForUser(user(UserRole.VOLUNTEER, approved = false))
        )
        assertEquals(
            StartupDestination.ResponderHome,
            StartupViewModel.destinationForUser(user(UserRole.VOLUNTEER, approved = true))
        )
        assertEquals(
            StartupDestination.AdminHome,
            StartupViewModel.destinationForUser(user(UserRole.ADMIN, approved = true))
        )
    }

    @Test
    fun `CreateReportUiState clamps and falls back invalid coordinates safely`() {
        val outOfBounds = CreateReportUiState(latitudeText = "120.5", longitudeText = "-210.0")
        assertEquals(90.0, outOfBounds.selectedLat, 0.0001)
        assertEquals(-180.0, outOfBounds.selectedLng, 0.0001)

        val invalid = CreateReportUiState(latitudeText = "abc", longitudeText = "")
        assertEquals(CreateReportUiState.DEFAULT_LAT_VALUE, invalid.selectedLat, 0.0001)
        assertEquals(CreateReportUiState.DEFAULT_LNG_VALUE, invalid.selectedLng, 0.0001)
    }
}
