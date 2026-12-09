package com.disasterconnect.ui.admin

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.OutlinedFlag
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.disasterconnect.domain.model.Report
import com.disasterconnect.domain.model.ReportCategory
import com.disasterconnect.domain.model.ReportStatus
import com.disasterconnect.domain.model.SyncState
import com.disasterconnect.ui.components.ErrorBanner
import com.disasterconnect.ui.components.PriorityBadge
import com.disasterconnect.ui.components.ReportStatusBadge
import com.disasterconnect.ui.components.formatTimestamp
import com.disasterconnect.ui.theme.DisasterConnectTheme
import kotlin.math.roundToInt

@Composable
fun AdminReportsScreen(
    onOpenStats: () -> Unit,
    onOpenMap: () -> Unit,
    onOpenReportDetail: (Long) -> Unit,
    onOpenProfile: () -> Unit,
    viewModel: AdminReportsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    AdminReportsContent(
        uiState = uiState,
        onSelectCategory = viewModel::selectCategory,
        onSelectStatus = viewModel::selectStatus,
        onRefresh = viewModel::refresh,
        onToggleFlag = viewModel::toggleFlag,
        onOverridePriority = viewModel::overridePriority,
        onOpenStats = onOpenStats,
        onOpenMap = onOpenMap,
        onOpenReportDetail = onOpenReportDetail,
        onOpenProfile = onOpenProfile
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminReportsContent(
    uiState: AdminReportsUiState,
    onSelectCategory: (ReportCategory?) -> Unit,
    onSelectStatus: (ReportStatus?) -> Unit,
    onRefresh: () -> Unit,
    onToggleFlag: (Report) -> Unit,
    onOverridePriority: (Report, Int) -> Unit,
    onOpenStats: () -> Unit,
    onOpenMap: () -> Unit,
    onOpenReportDetail: (Long) -> Unit,
    onOpenProfile: () -> Unit
) {
    var editingPriorityReport by remember { mutableStateOf<Report?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Admin Dispatch") },
                actions = {
                    IconButton(onClick = onOpenStats) {
                        Icon(imageVector = Icons.Outlined.BarChart, contentDescription = "Admin Stats")
                    }
                    IconButton(onClick = onOpenMap) {
                        Icon(imageVector = Icons.Outlined.Map, contentDescription = "Incidents Map")
                    }
                    IconButton(onClick = onRefresh) {
                        Icon(imageVector = Icons.Outlined.Refresh, contentDescription = "Refresh")
                    }
                    IconButton(onClick = onOpenProfile) {
                        Icon(imageVector = Icons.Outlined.Person, contentDescription = "Profile")
                    }
                }
            )
        }
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (uiState.errorMessage != null) {
                    item { ErrorBanner(message = uiState.errorMessage) }
                }

                if (uiState.actionMessage != null) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer
                            )
                        ) {
                            Text(
                                text = uiState.actionMessage,
                                modifier = Modifier.padding(12.dp),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = uiState.selectedCategory == null,
                                onClick = { onSelectCategory(null) },
                                label = { Text("All Types") }
                            )
                        }
                        items(ReportCategory.entries, key = { it.apiValue }) { category ->
                            FilterChip(
                                selected = uiState.selectedCategory == category,
                                onClick = {
                                    onSelectCategory(if (uiState.selectedCategory == category) null else category)
                                },
                                label = { Text(category.label) }
                            )
                        }
                    }
                }

                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = uiState.selectedStatus == null,
                                onClick = { onSelectStatus(null) },
                                label = { Text("All Status") }
                            )
                        }
                        items(ReportStatus.entries, key = { it.apiValue }) { status ->
                            FilterChip(
                                selected = uiState.selectedStatus == status,
                                onClick = {
                                    onSelectStatus(if (uiState.selectedStatus == status) null else status)
                                },
                                label = { Text(status.label) }
                            )
                        }
                    }
                }

                if (uiState.reports.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No reports match these filters.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(uiState.reports, key = { it.localId }) { report ->
                        val isBusy = uiState.isUpdatingReportId == report.serverId
                        ElevatedCard(
                            onClick = { onOpenReportDetail(report.localId) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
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
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    PriorityBadge(score = report.priorityScore)
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ReportStatusBadge(status = report.status)
                                    if (report.isFlagged && report.status != ReportStatus.FLAGGED) {
                                        ReportStatusBadge(status = ReportStatus.FLAGGED)
                                    }
                                    Text(
                                        text = formatTimestamp(report.createdAt),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Text(
                                    text = report.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { onToggleFlag(report) },
                                        enabled = !isBusy && report.serverId != null,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = if (report.isFlagged) {
                                                Icons.Outlined.Flag
                                            } else {
                                                Icons.Outlined.OutlinedFlag
                                            },
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text(if (report.isFlagged) "Unflag" else "Flag")
                                    }

                                    Button(
                                        onClick = { editingPriorityReport = report },
                                        enabled = !isBusy && report.serverId != null,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Tune,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text("Set Priority")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val targetReport = editingPriorityReport
    if (targetReport != null) {
        var sliderValue by remember(targetReport.localId) {
            mutableFloatStateOf(targetReport.priorityScore.toFloat())
        }
        AlertDialog(
            onDismissRequest = { editingPriorityReport = null },
            title = { Text("Override Priority (${targetReport.category.label})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Score: ${sliderValue.roundToInt()} / 100")
                    Spacer(modifier = Modifier.height(4.dp))
                    Slider(
                        value = sliderValue,
                        onValueChange = { sliderValue = it },
                        valueRange = 0f..100f
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val score = sliderValue.roundToInt().coerceIn(0, 100)
                        editingPriorityReport = null
                        onOverridePriority(targetReport, score)
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingPriorityReport = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun AdminReportsPreview() {
    DisasterConnectTheme {
        AdminReportsContent(
            uiState = AdminReportsUiState(
                reports = listOf(
                    Report(
                        localId = 1L,
                        serverId = "s-1",
                        clientUuid = "c-1",
                        userId = "u-1",
                        category = ReportCategory.MEDICAL,
                        description = "Multiple residents needing insulin near Subid Bazar shelter.",
                        latitude = 24.9012,
                        longitude = 91.8531,
                        priorityScore = 88,
                        status = ReportStatus.SUBMITTED,
                        syncState = SyncState.SYNCED,
                        retryCount = 0,
                        createdAt = "2026-12-09T09:15:00Z",
                        updatedAt = "2026-12-09T09:15:00Z",
                        assignedVolunteerId = null,
                        isFlagged = false,
                        lastError = null
                    ),
                    Report(
                        localId = 2L,
                        serverId = "s-2",
                        clientUuid = "c-2",
                        userId = "u-2",
                        category = ReportCategory.FLOOD,
                        description = "Duplicate report verified near river embankment.",
                        latitude = 24.8920,
                        longitude = 91.8690,
                        priorityScore = 40,
                        status = ReportStatus.FLAGGED,
                        syncState = SyncState.SYNCED,
                        retryCount = 0,
                        createdAt = "2026-12-09T09:20:00Z",
                        updatedAt = "2026-12-09T09:25:00Z",
                        assignedVolunteerId = null,
                        isFlagged = true,
                        lastError = null
                    )
                )
            ),
            onSelectCategory = {},
            onSelectStatus = {},
            onRefresh = {},
            onToggleFlag = {},
            onOverridePriority = { _, _ -> },
            onOpenStats = {},
            onOpenMap = {},
            onOpenReportDetail = {},
            onOpenProfile = {}
        )
    }
}
