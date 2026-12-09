package com.disasterconnect.ui.responder

import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.disasterconnect.core.location.NavigationIntentHelper
import com.disasterconnect.core.offline.NearbySosManager
import com.disasterconnect.domain.model.Report
import com.disasterconnect.domain.model.ReportCategory
import com.disasterconnect.domain.model.ReportStatus
import com.disasterconnect.domain.model.SyncState
import com.disasterconnect.ui.components.OfflineP2pBadge
import com.disasterconnect.ui.components.PriorityBadge
import com.disasterconnect.ui.components.ReportStatusBadge
import com.disasterconnect.ui.components.ReportsMapView
import com.disasterconnect.ui.components.formatTimestamp
import com.disasterconnect.ui.theme.DisasterConnectTheme

@Composable
fun ResponderMapScreen(
    onNavigateBack: () -> Unit,
    onOpenReportDetail: (Long) -> Unit,
    viewModel: ResponderHomeViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val nearbyPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        if (perms.values.all { it }) {
            viewModel.toggleNearbyRadar()
        } else {
            viewModel.reportError("Nearby / Bluetooth permissions are required to run Offline SOS Radar.")
        }
    }

    ResponderMapContent(
        uiState = uiState,
        onSelectCategory = viewModel::selectCategory,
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
        onOpenReportDetail = onOpenReportDetail,
        onNavigateBack = onNavigateBack
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResponderMapContent(
    uiState: ResponderHomeUiState,
    onSelectCategory: (ReportCategory?) -> Unit,
    onRefresh: () -> Unit,
    onOpenReportDetail: (Long) -> Unit,
    onNavigateBack: () -> Unit,
    onToggleRadar: () -> Unit = {}
) {
    var selectedReport by remember { mutableStateOf<Report?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Incidents Map (${uiState.reports.size})") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onToggleRadar) {
                        Icon(
                            imageVector = Icons.Outlined.WifiTethering,
                            contentDescription = "Offline SOS Radar",
                            tint = if (uiState.isRadarActive) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    IconButton(onClick = onRefresh, enabled = !uiState.isRefreshing) {
                        Icon(imageVector = Icons.Outlined.Refresh, contentDescription = "Refresh")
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
            if (uiState.isRefreshing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                item {
                    FilterChip(
                        selected = uiState.selectedCategory == null,
                        onClick = { onSelectCategory(null) },
                        label = { Text("All") }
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

            ReportsMapView(
                reports = uiState.reports,
                userLat = uiState.userLat,
                userLng = uiState.userLng,
                onReportClick = { report -> selectedReport = report },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
    }

    val currentSelected = selectedReport
    if (currentSelected != null) {
        ModalBottomSheet(onDismissRequest = { selectedReport = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = currentSelected.category.label,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    PriorityBadge(score = currentSelected.priorityScore)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReportStatusBadge(status = currentSelected.status)
                    if (currentSelected.origin == "OFFLINE_P2P") {
                        OfflineP2pBadge()
                    }
                    if (currentSelected.isFlagged && currentSelected.status != ReportStatus.FLAGGED) {
                        ReportStatusBadge(status = ReportStatus.FLAGGED)
                    }
                }

                Text(
                    text = currentSelected.description,
                    style = MaterialTheme.typography.bodyMedium
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.LocationOn,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "%.4f, %.4f • ${formatTimestamp(currentSelected.createdAt)}".format(
                            currentSelected.latitude,
                            currentSelected.longitude
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.size(4.dp))

                val context = LocalContext.current
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            NavigationIntentHelper.openDirections(
                                context = context,
                                latitude = currentSelected.latitude,
                                longitude = currentSelected.longitude,
                                label = "${currentSelected.category.label} Incident"
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Directions,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Directions")
                    }
                    Button(
                        onClick = {
                            val localId = currentSelected.localId
                            selectedReport = null
                            onOpenReportDetail(localId)
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("View & Respond")
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ResponderMapPreview() {
    DisasterConnectTheme {
        ResponderMapContent(
            uiState = ResponderHomeUiState(
                userLat = 24.8949,
                userLng = 91.8687,
                reports = listOf(
                    Report(
                        localId = 1L,
                        serverId = "r-1",
                        clientUuid = "c-1",
                        userId = "u-1",
                        category = ReportCategory.FIRE,
                        description = "Electrical transformer spark near Zindabazar",
                        latitude = 24.8962,
                        longitude = 91.8705,
                        priorityScore = 60,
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
            onRefresh = {},
            onOpenReportDetail = {},
            onNavigateBack = {}
        )
    }
}
