package com.disasterconnect.ui.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.disasterconnect.domain.model.Report
import com.disasterconnect.domain.model.ReportCategory
import com.disasterconnect.domain.model.ReportStatus
import com.disasterconnect.domain.model.StatusHistoryEntry
import com.disasterconnect.domain.model.SyncState
import com.disasterconnect.ui.components.ErrorBanner
import com.disasterconnect.ui.components.ReportStatusBadge
import com.disasterconnect.ui.components.SyncStateBadge
import com.disasterconnect.ui.components.formatTimestamp
import com.disasterconnect.ui.theme.DisasterConnectTheme

@Composable
fun ReportDetailScreen(
    onNavigateBack: () -> Unit,
    viewModel: ReportDetailViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    ReportDetailContent(
        uiState = uiState,
        onRetrySync = viewModel::retrySync,
        onNavigateBack = onNavigateBack
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportDetailContent(
    uiState: ReportDetailUiState,
    onRetrySync: () -> Unit,
    onNavigateBack: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Report Details") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        val report = uiState.report
        if (report == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text("Report not found in local database.")
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = report.category.label,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                SyncStateBadge(syncState = report.syncState)
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ReportStatusBadge(status = report.status)
                Text(
                    text = "Priority: ${report.priorityScore}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (uiState.errorMessage != null) {
                ErrorBanner(message = uiState.errorMessage)
            }

            if (report.syncState == SyncState.PENDING || report.syncState == SyncState.FAILED) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = report.lastError ?: "Waiting to sync with server.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Button(
                            onClick = onRetrySync,
                            enabled = !uiState.isSyncingNow
                        ) {
                            if (uiState.isSyncingNow) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.CloudUpload,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Retry Sync Now")
                            }
                        }
                    }
                }
            }

            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Description",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = report.description,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    HorizontalDivider()
                    Text(
                        text = "Coordinates: %.5f, %.5f".format(report.latitude, report.longitude),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "Created: ${formatTimestamp(report.createdAt)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Client UUID: ${report.clientUuid}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (report.serverId != null) {
                        Text(
                            text = "Server ID: ${report.serverId}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Images (${uiState.images.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (uiState.images.isEmpty()) {
                        Text(
                            text = "No images attached (image upload arrives in Phase 2).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        uiState.images.forEach { img ->
                            Text(
                                text = img.remoteUrl ?: img.localUri ?: "Image #${img.localId}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Status History",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    when {
                        uiState.isLoadingHistory -> {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp))
                        }
                        uiState.statusHistory.isEmpty() -> {
                            Text(
                                text = if (report.serverId == null) {
                                    "Status history will load once the report syncs."
                                } else {
                                    "Submitted (${formatTimestamp(report.createdAt)})"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        else -> {
                            uiState.statusHistory.forEach { entry ->
                                val transition = if (entry.oldStatus != null) {
                                    "${entry.oldStatus.label} -> ${entry.newStatus.label}"
                                } else {
                                    entry.newStatus.label
                                }
                                Text(
                                    text = "$transition • ${formatTimestamp(entry.createdAt)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium
                                )
                                if (!entry.note.isNullOrBlank()) {
                                    Text(
                                        text = entry.note,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ReportDetailScreenPreview() {
    DisasterConnectTheme {
        ReportDetailContent(
            uiState = ReportDetailUiState(
                report = Report(
                    localId = 1L,
                    serverId = "550e8400-e29b-41d4-a716-446655440000",
                    clientUuid = "123e4567-e89b-12d3-a456-426614174000",
                    userId = "u-1",
                    category = ReportCategory.ROAD_BLOCKAGE,
                    description = "Fallen power lines and debris blocking main Sylhet highway.",
                    latitude = 24.8949,
                    longitude = 91.8687,
                    priorityScore = 5,
                    status = ReportStatus.UNDER_REVIEW,
                    syncState = SyncState.SYNCED,
                    retryCount = 0,
                    createdAt = "2026-12-05T10:00:00Z",
                    updatedAt = "2026-12-05T10:15:00Z",
                    assignedVolunteerId = null,
                    isFlagged = false,
                    lastError = null
                ),
                statusHistory = listOf(
                    StatusHistoryEntry(
                        id = "h-1",
                        changedBy = null,
                        oldStatus = null,
                        newStatus = ReportStatus.SUBMITTED,
                        note = "Report created",
                        createdAt = "2026-12-05T10:00:00Z"
                    ),
                    StatusHistoryEntry(
                        id = "h-2",
                        changedBy = "admin-1",
                        oldStatus = ReportStatus.SUBMITTED,
                        newStatus = ReportStatus.UNDER_REVIEW,
                        note = "Dispatched for verification",
                        createdAt = "2026-12-05T10:15:00Z"
                    )
                )
            ),
            onRetrySync = {},
            onNavigateBack = {}
        )
    }
}
