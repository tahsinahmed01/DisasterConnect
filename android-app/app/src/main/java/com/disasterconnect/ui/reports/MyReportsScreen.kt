package com.disasterconnect.ui.reports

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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.ReportOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.disasterconnect.ui.components.ReportStatusBadge
import com.disasterconnect.ui.components.SyncStateBadge
import com.disasterconnect.ui.theme.DisasterConnectTheme

@Composable
fun MyReportsScreen(
    onNavigateBack: () -> Unit,
    onCreateReport: () -> Unit,
    onReportClick: (Long) -> Unit,
    viewModel: MyReportsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    MyReportsContent(
        uiState = uiState,
        onRefresh = viewModel::refreshAndSync,
        onRetryReport = viewModel::retryFailedReport,
        onCreateReport = onCreateReport,
        onReportClick = onReportClick,
        onNavigateBack = onNavigateBack
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyReportsContent(
    uiState: MyReportsUiState,
    onRefresh: () -> Unit,
    onRetryReport: (Long) -> Unit,
    onCreateReport: () -> Unit,
    onReportClick: (Long) -> Unit,
    onNavigateBack: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("My Reports") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onRefresh, enabled = !uiState.isRefreshing) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "Sync and Refresh"
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onCreateReport) {
                Icon(imageVector = Icons.Outlined.Add, contentDescription = "New Report")
            }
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

            if (uiState.syncError != null) {
                ErrorBanner(
                    message = uiState.syncError,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            when {
                !uiState.hasLoadedRoom -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }

                uiState.reports.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ReportOff,
                            contentDescription = null,
                            modifier = Modifier.size(56.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "No reports yet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Reports you submit are saved locally first and synced automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(onClick = onCreateReport) {
                            Text("Create First Report")
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(
                            items = uiState.reports,
                            key = { it.localId }
                        ) { report ->
                            ReportCard(
                                report = report,
                                onClick = { onReportClick(report.localId) },
                                onRetry = { onRetryReport(report.localId) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportCard(
    report: Report,
    onClick: () -> Unit,
    onRetry: () -> Unit
) {
    ElevatedCard(
        onClick = onClick,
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
                    fontWeight = FontWeight.Bold
                )
                SyncStateBadge(syncState = report.syncState)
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
                    if (report.isFlagged && report.status != ReportStatus.FLAGGED) {
                        ReportStatusBadge(status = ReportStatus.FLAGGED)
                    }
                }
                Text(
                    text = "%.4f, %.4f".format(report.latitude, report.longitude),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (report.syncState == SyncState.FAILED) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = report.lastError ?: "Sync failed after ${report.retryCount} attempts.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    OutlinedButton(onClick = onRetry) {
                        Icon(
                            imageVector = Icons.Outlined.CloudUpload,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Retry")
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun MyReportsScreenPreview() {
    DisasterConnectTheme {
        MyReportsContent(
            uiState = MyReportsUiState(
                hasLoadedRoom = true,
                reports = listOf(
                    Report(
                        localId = 1L,
                        serverId = "srv-1",
                        clientUuid = "uuid-1",
                        userId = "u-1",
                        category = ReportCategory.FLOOD,
                        description = "Water rising rapidly near Surma river bridge, ground floor flooded.",
                        latitude = 24.8949,
                        longitude = 91.8687,
                        priorityScore = 4,
                        status = ReportStatus.UNDER_REVIEW,
                        syncState = SyncState.SYNCED,
                        retryCount = 0,
                        createdAt = "2026-12-05T10:15:00Z",
                        updatedAt = "2026-12-05T10:20:00Z",
                        assignedVolunteerId = null,
                        isFlagged = false,
                        lastError = null
                    ),
                    Report(
                        localId = 2L,
                        serverId = null,
                        clientUuid = "uuid-2",
                        userId = "u-1",
                        category = ReportCategory.MEDICAL,
                        description = "Injured person needs urgent ambulance access at Amberkhana.",
                        latitude = 24.9012,
                        longitude = 91.8701,
                        priorityScore = 0,
                        status = ReportStatus.SUBMITTED,
                        syncState = SyncState.PENDING,
                        retryCount = 1,
                        createdAt = "2026-12-05T10:30:00Z",
                        updatedAt = "2026-12-05T10:30:00Z",
                        assignedVolunteerId = null,
                        isFlagged = false,
                        lastError = "Offline — queued for sync"
                    ),
                    Report(
                        localId = 3L,
                        serverId = null,
                        clientUuid = "uuid-3",
                        userId = "u-1",
                        category = ReportCategory.FIRE,
                        description = "Electrical fire near Zindabazar market.",
                        latitude = 24.8962,
                        longitude = 91.8705,
                        priorityScore = 0,
                        status = ReportStatus.SUBMITTED,
                        syncState = SyncState.FAILED,
                        retryCount = 5,
                        createdAt = "2026-12-05T10:40:00Z",
                        updatedAt = "2026-12-05T10:45:00Z",
                        assignedVolunteerId = null,
                        isFlagged = false,
                        lastError = "Server unreachable after 5 attempts"
                    )
                )
            ),
            onRefresh = {},
            onRetryReport = {},
            onCreateReport = {},
            onReportClick = {},
            onNavigateBack = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun MyReportsEmptyPreview() {
    DisasterConnectTheme {
        MyReportsContent(
            uiState = MyReportsUiState(hasLoadedRoom = true, reports = emptyList()),
            onRefresh = {},
            onRetryReport = {},
            onCreateReport = {},
            onReportClick = {},
            onNavigateBack = {}
        )
    }
}
