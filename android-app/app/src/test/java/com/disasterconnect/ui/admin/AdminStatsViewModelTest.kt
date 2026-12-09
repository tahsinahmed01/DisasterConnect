package com.disasterconnect.ui.admin

import com.disasterconnect.domain.AdminStatsDataSource
import com.disasterconnect.domain.model.AdminStats
import com.disasterconnect.util.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class AdminStatsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class FakeAdminStatsDataSource(
        private val responses: ArrayDeque<Result<AdminStats>>
    ) : AdminStatsDataSource {
        override suspend fun fetchAdminStats(): Result<AdminStats> = responses.removeFirst()
    }

    @Test
    fun `loads admin stats on init and updates state cleanly`() {
        val stats = AdminStats(
            totalReports = 9,
            flaggedReports = 1,
            pendingVolunteers = 2,
            activeApprovedVolunteers = 3,
            totalUsers = 10,
            activeFacilities = 15,
            publishedAnnouncements = 3,
            avgResponseMinutes = 8.5,
            avgResolutionMinutes = 30.0,
            reportsByStatus = mapOf("submitted" to 4, "resolved" to 5),
            reportsByCategory = mapOf("flood" to 6, "medical" to 3)
        )
        val vm = AdminStatsViewModel(FakeAdminStatsDataSource(ArrayDeque(listOf(Result.success(stats)))))

        assertFalse(vm.uiState.value.isLoading)
        assertNull(vm.uiState.value.errorMessage)
        assertEquals(9, vm.uiState.value.stats?.totalReports)
        assertEquals(3, vm.uiState.value.stats?.activeApprovedVolunteers)
    }

    @Test
    fun `surfaces error on init failure and recovers on refresh`() {
        val recoveredStats = AdminStats(
            totalReports = 2,
            flaggedReports = 0,
            pendingVolunteers = 0,
            activeApprovedVolunteers = 1,
            totalUsers = 5,
            activeFacilities = 15,
            publishedAnnouncements = 3,
            reportsByStatus = mapOf("submitted" to 2),
            reportsByCategory = mapOf("fire" to 2)
        )
        val dataSource = FakeAdminStatsDataSource(
            ArrayDeque(
                listOf(
                    Result.failure(RuntimeException("Network timeout")),
                    Result.success(recoveredStats)
                )
            )
        )

        val vm = AdminStatsViewModel(dataSource)
        assertNull(vm.uiState.value.stats)
        assertEquals("Network timeout", vm.uiState.value.errorMessage)

        vm.refresh()
        assertNotNull(vm.uiState.value.stats)
        assertNull(vm.uiState.value.errorMessage)
        assertEquals(2, vm.uiState.value.stats?.totalReports)
    }
}
