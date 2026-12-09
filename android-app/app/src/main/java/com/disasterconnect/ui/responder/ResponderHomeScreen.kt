package com.disasterconnect.ui.responder

import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.LocalHospital
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.disasterconnect.core.offline.NearbySosManager
import com.disasterconnect.domain.model.Report
import com.disasterconnect.domain.model.ReportCategory
import com.disasterconnect.domain.model.ReportStatus
import com.disasterconnect.domain.model.SyncState
import com.disasterconnect.domain.model.User
import com.disasterconnect.domain.model.UserRole
import com.disasterconnect.ui.components.ErrorBanner
import com.disasterconnect.ui.components.OfflineP2pBadge
import com.disasterconnect.ui.components.PriorityBadge
import com.disasterconnect.ui.components.ReportStatusBadge
import com.disasterconnect.ui.components.formatTimestamp
import com.disasterconnect.ui.theme.DisasterConnectTheme
import com.disasterconnect.ui.theme.SafeGreen
import com.disasterconnect.ui.theme.WarningAmber

@Composable
fun ResponderHomeScreen(
    onOpenMap: () -> Unit,
    onReportClick: (Long) -> Unit,
    onOpenFacilities: () -> Unit,
    onOpenAnnouncements: () -> Unit,
    onOpenProfile: () -> Unit,
    viewModel: ResponderHomeViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val nearbyPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions.values.all { it }) {
            viewModel.toggleNearbyRadar()
        } else {
            viewModel.reportError("Nearby / Bluetooth permissions are required to run Offline SOS Radar.")
        }
    }

    ResponderHomeContent(
        uiState = uiState,
        onSelectCategory = viewModel::selectCategory,
        onSelectStatus = viewModel::selectStatus,
        onRefresh = viewModel::refresh,
        onToggleRadar = {
            if (uiState.isRadarActive) {
                viewModel.toggleNearbyRadar()
            } else {
                val required = NearbySosManager.requiredPermissions()
                val granted = required.all { perm ->
                    ContextCompat.checkSelfPermission(context, perm) ==
                        PackageManager.PERMISSION_GRANTED
                }
                if (granted) {
                    viewModel.toggleNearbyRadar()
                } else {
                    nearbyPermissionsLauncher.launch(required.toTypedArray())
                }
            }
        },
        onOpenMap = onOpenMap,
        onReportClick = onReportClick,
        onOpenFacilities = onOpenFacilities,
        onOpenAnnouncements = onOpenAnnouncements,
        onOpenProfile = onOpenProfile
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResponderHomeContent(
    uiState: ResponderHomeUiState,
    onSelectCategory: (ReportCategory?) -> Unit,
    onSelectStatus: (ReportStatus?) -> Unit,
    onRefresh: () -> Unit,
    onOpenMap: () -> Unit,
    onReportClick: (Long) -> Unit,
    onOpenFacilities: () -> Unit,
    onOpenAnnouncements: () -> Unit,
    onOpenProfile: () -> Unit,
    onToggleRadar: () -> Unit = {}
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Responder Feed")
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(
                                        color = if (uiState.isSocketConnected) SafeGreen else WarningAmber,
                                        shape = CircleShape
                                    )
                            )
                            Text(
                                text = if (uiState.isSocketConnected) "Live updates active" else "Background sync / FCM",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onOpenMap) {
                        Icon(imageVector = Icons.Outlined.Map, contentDescription = "Map View")
                    }
                    IconButton(onClick = onOpenFacilities) {
                        Icon(imageVector = Icons.Outlined.LocalHospital, contentDescription = "Facilities")
                    }
                    IconButton(onClick = onOpenAnnouncements) {
                        Icon(imageVector = Icons.Outlined.Campaign, contentDescription = "Announcements")
                    }
                    IconButton(onClick = onOpenProfile) {
                        Icon(imageVector = Icons.Outlined.Person, contentDescription = "Profile")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Offline Nearby SOS Radar",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = uiState.radarStatus ?: if (uiState.isRadarActive) {
                                    "Listening for citizen P2P SOS (${uiState.receivedSosCount} received)"
                                } else {
                                    "Scan nearby phones without internet (${uiState.receivedSosCount} saved)"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(onClick = onToggleRadar) {
                            Icon(
                                imageVector = Icons.Outlined.WifiTethering,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.size(4.dp))
                            Text(if (uiState.isRadarActive) "Stop" else "Scan")
                        }
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = uiState.selectedCategory == null,
                            onClick = { onSelectCategory(null) },
                            label = { Text("All Categories") }
                        )
                    }
                    items(ReportCategory.entries, key = { it.apiValue }) { category ->
                        FilterChip(
                            selected = uiState.selectedCategory == category,
                            onClick = { onSelectCategory(category) },
                            label = { Text(category.label) }
                        )
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = uiState.selectedStatus == null,
                            onClick = { onSelectStatus(null) },
                            label = { Text("All Statuses") }
                        )
                    }
                    val responderStatuses = listOf(
                        ReportStatus.SUBMITTED,
                        ReportStatus.UNDER_REVIEW,
                        ReportStatus.ASSIGNED,
                        ReportStatus.IN_PROGRESS,
                        ReportStatus.RESOLVED
                    )
                    items(responderStatuses, key = { it.apiValue }) { status ->
                        FilterChip(
                            selected = uiState.selectedStatus == status,
                            onClick = { onSelectStatus(status) },
                            label = { Text(status.label) }
                        )
                    }
                }

                if (uiState.errorMessage != null) {
                    ErrorBanner(message = uiState.errorMessage)
                }
            }

            PullToRefreshBox(
                isRefreshing = uiState.isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize()
            ) {
                if (uiState.reports.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "No matching incident reports",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Pull down to refresh prioritized reports from the server.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(uiState.reports, key = { it.localId }) { report ->
                            ResponderReportCard(
                                report = report,
                                currentUserId = uiState.currentUser?.id,
                                onClick = { onReportClick(report.localId) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ResponderReportCard(
    report: Report,
    currentUserId: String?,
    onClick: () -> Unit
) {
    ElevatedCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = report.category.label,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                PriorityBadge(score = report.priorityScore)
            }

            Text(
                text = report.description,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ReportStatusBadge(status = report.status)
                    if (report.origin == "OFFLINE_P2P") {
                        OfflineP2pBadge()
                    }
                    if (report.isFlagged && report.status != ReportStatus.FLAGGED) {
                        ReportStatusBadge(status = ReportStatus.FLAGGED)
                    }
                    if (currentUserId != null && report.assignedVolunteerId == currentUserId) {
                        Text(
                            text = "• Assigned to you",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Text(
                    text = formatTimestamp(report.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PendingApprovalScreen(
    onOpenFacilities: () -> Unit,
    onOpenAnnouncements: () -> Unit,
    onOpenProfile: () -> Unit,
    onApproved: () -> Unit,
    viewModel: ResponderHomeViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    PendingApprovalContent(
        uiState = uiState,
        onCheckStatus = { viewModel.checkApprovalStatus(onApproved) },
        onOpenFacilities = onOpenFacilities,
        onOpenAnnouncements = onOpenAnnouncements,
        onOpenProfile = onOpenProfile
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PendingApprovalContent(
    uiState: ResponderHomeUiState,
    onCheckStatus: () -> Unit,
    onOpenFacilities: () -> Unit,
    onOpenAnnouncements: () -> Unit,
    onOpenProfile: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("DisasterConnect") },
                actions = {
                    IconButton(onClick = onOpenProfile) {
                        Icon(imageVector = Icons.Outlined.Person, contentDescription = "Profile")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                )
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Outlined.HourglassTop,
                        contentDescription = null,
                        modifier = Modifier.size(44.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Pending Admin Approval",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Your volunteer account (${uiState.currentUser?.email ?: "volunteer"}) is awaiting administrator approval. You cannot view or accept responder incident reports until approved.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = onCheckStatus,
                        enabled = !uiState.isRefreshing
                    ) {
                        if (uiState.isRefreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Check Approval Status")
                        }
                    }
                }
            }

            if (uiState.errorMessage != null) {
                ErrorBanner(message = uiState.errorMessage)
            }

            OutlinedCard(onClick = onOpenFacilities, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.LocalHospital, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text("Nearby Facilities", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("Browse shelters, hospitals, and relief centers", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            OutlinedCard(onClick = onOpenAnnouncements, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.Campaign, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text("Disaster Announcements", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("View official emergency bulletins", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ResponderHomePreview() {
    DisasterConnectTheme {
        ResponderHomeContent(
            uiState = ResponderHomeUiState(
                currentUser = User("v-1", "Rahim Volunteer", "volunteer@disasterconnect.dev", null, UserRole.VOLUNTEER, true, ""),
                isSocketConnected = true,
                reports = listOf(
                    Report(
                        localId = 1L,
                        serverId = "r-1",
                        clientUuid = "c-1",
                        userId = "u-1",
                        category = ReportCategory.MEDICAL,
                        description = "Multiple flood victims need urgent evacuation near Mendibag.",
                        latitude = 24.892,
                        longitude = 91.878,
                        priorityScore = 65,
                        status = ReportStatus.SUBMITTED,
                        syncState = SyncState.SYNCED,
                        retryCount = 0,
                        createdAt = "2026-12-09T10:00:00Z",
                        updatedAt = "2026-12-09T10:00:00Z",
                        assignedVolunteerId = null,
                        isFlagged = false,
                        lastError = null
                    )
                )
            ),
            onSelectCategory = {},
            onSelectStatus = {},
            onRefresh = {},
            onOpenMap = {},
            onReportClick = {},
            onOpenFacilities = {},
            onOpenAnnouncements = {},
            onOpenProfile = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun PendingApprovalPreview() {
    DisasterConnectTheme {
        PendingApprovalContent(
            uiState = ResponderHomeUiState(
                currentUser = User("v-2", "Karim Pending", "pending.volunteer@disasterconnect.dev", null, UserRole.VOLUNTEER, false, "")
            ),
            onCheckStatus = {},
            onOpenFacilities = {},
            onOpenAnnouncements = {},
            onOpenProfile = {}
        )
    }
}
