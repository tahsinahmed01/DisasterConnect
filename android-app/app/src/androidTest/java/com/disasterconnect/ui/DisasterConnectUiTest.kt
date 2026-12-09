package com.disasterconnect.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.disasterconnect.core.location.LocationPermissionState
import com.disasterconnect.domain.model.AdminStats
import com.disasterconnect.domain.model.AffectedArea
import com.disasterconnect.domain.model.DailyReportCount
import com.disasterconnect.domain.model.Report
import com.disasterconnect.domain.model.ReportCategory
import com.disasterconnect.domain.model.ReportStatus
import com.disasterconnect.domain.model.SyncState
import com.disasterconnect.ui.admin.AdminStatsContent
import com.disasterconnect.ui.admin.AdminStatsUiState
import com.disasterconnect.ui.auth.LoginContent
import com.disasterconnect.ui.auth.LoginUiState
import com.disasterconnect.ui.reports.CreateReportContent
import com.disasterconnect.ui.reports.CreateReportUiState
import com.disasterconnect.ui.reports.MyReportsContent
import com.disasterconnect.ui.reports.MyReportsUiState
import com.disasterconnect.ui.theme.DisasterConnectTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class DisasterConnectUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun loginScreen_displaysBrandingDisclaimerAndServerSettingsDialog() {
        composeRule.setContent {
            DisasterConnectTheme {
                LoginContent(
                    uiState = LoginUiState(activeServerUrl = "http://127.0.0.1:3000/"),
                    onEmailChange = {},
                    onPasswordChange = {},
                    onSubmit = {},
                    onNavigateToRegister = {},
                    showServerSettings = true
                )
            }
        }

        composeRule.onNodeWithText("DisasterConnect").assertIsDisplayed()
        composeRule
            .onNodeWithText("This app does not replace official emergency services.")
            .assertIsDisplayed()
        composeRule.onNodeWithText("Server Settings").performClick()
        composeRule.onNodeWithText("Server Settings (Debug)").assertIsDisplayed()
        composeRule.onNodeWithText("USB Phone 127.0.0.1").assertIsDisplayed()
        composeRule.onNodeWithText("Emulator 10.0.2.2").assertIsDisplayed()
    }

    @Test
    fun createReportScreen_allowsCategorySelectionAndSubmit() {
        var selectedCategory: ReportCategory? = null
        var submitted = false

        composeRule.setContent {
            DisasterConnectTheme {
                CreateReportContent(
                    uiState = CreateReportUiState(
                        category = ReportCategory.FLOOD,
                        description = "Water flooding ground floor near Amberkhana",
                        locationMessage = "GPS locked (24.8949, 91.8687)"
                    ),
                    locationPermissionState = LocationPermissionState.GRANTED,
                    onRequestLocationPermission = {},
                    onOpenAppSettings = {},
                    onUseMyGps = {},
                    onMapPinMoved = { _, _ -> },
                    onCategorySelected = { selectedCategory = it },
                    onDescriptionChange = {},
                    onLatitudeChange = {},
                    onLongitudeChange = {},
                    onCaptureCamera = {},
                    onPickGallery = {},
                    onRemoveImage = {},
                    onSubmit = { submitted = true },
                    onNavigateBack = {}
                )
            }
        }

        composeRule.onNodeWithText("Emergency Category").assertIsDisplayed()
        composeRule.onNodeWithText("Medical").performScrollTo().performClick()
        assertEquals(ReportCategory.MEDICAL, selectedCategory)

        composeRule.onNodeWithText("Submit Emergency Report").performScrollTo().performClick()
        assertEquals(true, submitted)
    }

    @Test
    fun myReportsScreen_displaysAllSyncStateChipsAndRetryAction() {
        var retriedLocalId: Long? = null
        val sampleReports = listOf(
            sampleReport(1L, SyncState.PENDING, "Pending flood report"),
            sampleReport(2L, SyncState.SYNCING, "Uploading medical emergency"),
            sampleReport(3L, SyncState.SYNCED, "Synced fire alert"),
            sampleReport(4L, SyncState.FAILED, "Failed road blockage report", lastError = "Network unreachable")
        )

        composeRule.setContent {
            DisasterConnectTheme {
                MyReportsContent(
                    uiState = MyReportsUiState(
                        hasLoadedRoom = true,
                        reports = sampleReports
                    ),
                    onRefresh = {},
                    onRetryReport = { retriedLocalId = it },
                    onCreateReport = {},
                    onReportClick = {},
                    onNavigateBack = {}
                )
            }
        }

        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("PENDING"))
        composeRule.onNodeWithText("PENDING").assertIsDisplayed()
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("SYNCING"))
        composeRule.onNodeWithText("SYNCING").assertIsDisplayed()
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("SYNCED"))
        composeRule.onNodeWithText("SYNCED").assertIsDisplayed()
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("FAILED"))
        composeRule.onNodeWithText("FAILED").assertIsDisplayed()

        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Retry"))
        composeRule.onNodeWithText("Retry").performClick()
        assertEquals(4L, retriedLocalId)
    }

    @Test
    fun adminStatsScreen_displaysMetricCardsAndCategoryChart() {
        composeRule.setContent {
            DisasterConnectTheme {
                AdminStatsContent(
                    uiState = AdminStatsUiState(
                        stats = AdminStats(
                            totalReports = 14,
                            flaggedReports = 1,
                            pendingVolunteers = 2,
                            activeApprovedVolunteers = 4,
                            totalUsers = 9,
                            activeFacilities = 15,
                            publishedAnnouncements = 3,
                            avgResponseMinutes = 12.5,
                            avgResolutionMinutes = 40.0,
                            reportsPerDay = listOf(DailyReportCount("2026-12-09", 4)),
                            topAffectedAreas = listOf(AffectedArea(24.89, 91.87, 5)),
                            reportsByStatus = mapOf("submitted" to 4, "resolved" to 10),
                            reportsByCategory = mapOf("flood" to 8, "medical" to 6)
                        )
                    ),
                    onRefresh = {},
                    onNavigateBack = {}
                )
            }
        }

        composeRule.onNodeWithText("System Analytics").assertIsDisplayed()
        composeRule.onNodeWithText("Approved Volunteers").assertIsDisplayed()
        composeRule.onNodeWithText("12.5m").assertIsDisplayed()
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Reports by Category"))
        composeRule.onNodeWithText("Reports by Category").assertIsDisplayed()
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Top Affected Areas"))
        composeRule.onNodeWithText("Top Affected Areas").assertIsDisplayed()
    }

    private fun sampleReport(
        localId: Long,
        syncState: SyncState,
        description: String,
        lastError: String? = null
    ) = Report(
        localId = localId,
        serverId = if (syncState == SyncState.SYNCED) "srv-$localId" else null,
        clientUuid = "uuid-$localId",
        userId = "u-1",
        category = ReportCategory.FLOOD,
        description = description,
        latitude = 24.8949,
        longitude = 91.8687,
        priorityScore = 40,
        status = ReportStatus.SUBMITTED,
        syncState = syncState,
        retryCount = if (syncState == SyncState.FAILED) 5 else 0,
        createdAt = "2026-12-09T10:00:00Z",
        updatedAt = "2026-12-09T10:00:00Z",
        assignedVolunteerId = null,
        isFlagged = false,
        lastError = lastError
    )
}
