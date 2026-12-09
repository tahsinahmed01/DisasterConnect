package com.disasterconnect.ui.reports

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.disasterconnect.data.repository.ReportRepository
import com.disasterconnect.domain.model.Report
import com.disasterconnect.domain.model.ReportCategory
import com.disasterconnect.domain.model.ReportStatus
import com.disasterconnect.domain.model.StatusHistoryEntry
import com.disasterconnect.domain.model.SyncState
import com.disasterconnect.domain.model.UserRole
import com.disasterconnect.ui.components.ErrorBanner
import com.disasterconnect.ui.components.PriorityBadge
import com.disasterconnect.ui.components.ReportStatusBadge
import com.disasterconnect.ui.components.SyncStateBadge
import com.disasterconnect.ui.components.formatTimestamp
import com.disasterconnect.ui.components.reportStatusColors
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
        onAcceptReport = viewModel::acceptReport,
        onUpdateStatus = viewModel::updateStatus,
        onNavigateBack = onNavigateBack
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReportDetailContent(
    uiState: ReportDetailUiState,
    onRetrySync: () -> Unit,
    onAcceptReport: () -> Unit,
    onUpdateStatus: (ReportStatus, String?) -> Unit,
    onNavigateBack: () -> Unit
) {
    var statusNote by rememberSaveable(uiState.report?.localId) { mutableStateOf("") }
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
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ReportStatusBadge(status = report.status)
                if (report.isFlagged && report.status != ReportStatus.FLAGGED) {
                    ReportStatusBadge(status = ReportStatus.FLAGGED)
                }
                PriorityBadge(score = report.priorityScore)
            }

            if (uiState.errorMessage != null) {
                ErrorBanner(message = uiState.errorMessage)
            }

            if (uiState.actionMessage != null) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    )
                ) {
                    Text(
                        text = uiState.actionMessage,
                        modifier = Modifier.padding(14.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            val currentUser = uiState.currentUser
            val canActAsResponder = report.serverId != null && currentUser != null && (
                currentUser.role == UserRole.ADMIN ||
                    (currentUser.role == UserRole.VOLUNTEER && currentUser.isApproved)
                )
            if (canActAsResponder && currentUser != null) {
                val nextStatuses = allowedNextStatuses(currentUser.role, report.status)
                val canAccept = report.status == ReportStatus.SUBMITTED ||
                    report.status == ReportStatus.UNDER_REVIEW
                if (canAccept || nextStatuses.isNotEmpty()) {
                    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Responder Actions",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (canAccept) {
                                Button(
                                    onClick = onAcceptReport,
                                    enabled = !uiState.isUpdatingAction,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    if (uiState.isUpdatingAction) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Text("Accept Request")
                                    }
                                }
                            }
                            if (nextStatuses.isNotEmpty()) {
                                OutlinedTextField(
                                    value = statusNote,
                                    onValueChange = { statusNote = it },
                                    label = { Text("Update Note (optional)") },
                                    singleLine = false,
                                    maxLines = 2,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    text = "Update Status",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    nextStatuses.forEach { targetStatus ->
                                        OutlinedButton(
                                            onClick = {
                                                val noteToSend = statusNote.trim().ifBlank { null }
                                                onUpdateStatus(targetStatus, noteToSend)
                                                statusNote = ""
                                            },
                                            enabled = !uiState.isUpdatingAction
                                        ) {
                                            Text(targetStatus.label)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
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
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Images (${uiState.images.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (uiState.images.isEmpty()) {
                        Text(
                            text = "No images attached to this report.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(vertical = 2.dp)
                        ) {
                            items(uiState.images, key = { it.localId }) { img ->
                                val model = ReportRepository.resolveImageUrl(img.remoteUrl ?: img.localUri)
                                AsyncImage(
                                    model = model,
                                    contentDescription = "Report photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(96.dp)
                                        .clip(MaterialTheme.shapes.medium)
                                )
                            }
                        }
                    }
                }
            }

            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Status Timeline",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    when {
                        uiState.isLoadingHistory -> {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp))
                        }
                        uiState.statusHistory.isEmpty() -> {
                            val fallbackEntry = StatusHistoryEntry(
                                id = "local-submitted",
                                changedBy = null,
                                oldStatus = null,
                                newStatus = report.status,
                                note = if (report.serverId == null) {
                                    "Saved locally; full history syncs once uploaded."
                                } else {
                                    "Report submitted"
                                },
                                createdAt = report.createdAt
                            )
                            StatusTimeline(entries = listOf(fallbackEntry))
                        }
                        else -> {
                            StatusTimeline(entries = uiState.statusHistory)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusTimeline(entries: List<StatusHistoryEntry>) {
    Column(modifier = Modifier.fillMaxWidth()) {
        entries.forEachIndexed { index, entry ->
            val (_, dotColor) = reportStatusColors(entry.newStatus)
            val isLast = index == entries.lastIndex

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
            ) {
                Column(
                    modifier = Modifier
                        .width(24.dp)
                        .fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .background(dotColor, CircleShape)
                    )
                    if (!isLast) {
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .weight(1f)
                                .padding(vertical = 3.dp)
                                .background(MaterialTheme.colorScheme.outlineVariant)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(bottom = if (isLast) 0.dp else 14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ReportStatusBadge(status = entry.newStatus)
                        Text(
                            text = formatTimestamp(entry.createdAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (entry.oldStatus != null) {
                        Text(
                            text = "${entry.oldStatus.label} -> ${entry.newStatus.label}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    if (!entry.note.isNullOrBlank()) {
                        Text(
                            text = entry.note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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
                    description = "Main feeder road near Kumarpara blocked by uprooted banyan tree.",
                    latitude = 24.8965,
                    longitude = 91.8781,
                    priorityScore = 60,
                    status = ReportStatus.IN_PROGRESS,
                    syncState = SyncState.SYNCED,
                    retryCount = 0,
                    createdAt = "2026-12-05T10:00:00Z",
                    updatedAt = "2026-12-05T10:45:00Z",
                    assignedVolunteerId = "vol-1",
                    isFlagged = false,
                    lastError = null
                ),
                statusHistory = listOf(
                    StatusHistoryEntry(
                        id = "h-1",
                        changedBy = "u-1",
                        oldStatus = null,
                        newStatus = ReportStatus.SUBMITTED,
                        note = "Report submitted",
                        createdAt = "2026-12-05T10:00:00Z"
                    ),
                    StatusHistoryEntry(
                        id = "h-2",
                        changedBy = "admin-1",
                        oldStatus = ReportStatus.SUBMITTED,
                        newStatus = ReportStatus.UNDER_REVIEW,
                        note = "Verified by coordinator",
                        createdAt = "2026-12-05T10:15:00Z"
                    ),
                    StatusHistoryEntry(
                        id = "h-3",
                        changedBy = "vol-1",
                        oldStatus = ReportStatus.UNDER_REVIEW,
                        newStatus = ReportStatus.ASSIGNED,
                        note = "Volunteer team dispatched",
                        createdAt = "2026-12-05T10:30:00Z"
                    ),
                    StatusHistoryEntry(
                        id = "h-4",
                        changedBy = "vol-1",
                        oldStatus = ReportStatus.ASSIGNED,
                        newStatus = ReportStatus.IN_PROGRESS,
                        note = "Clearing road with emergency crew",
                        createdAt = "2026-12-05T10:45:00Z"
                    )
                )
            ),
            onRetrySync = {},
            onAcceptReport = {},
            onUpdateStatus = { _, _ -> },
            onNavigateBack = {}
        )
    }
}

private fun allowedNextStatuses(role: UserRole, current: ReportStatus): List<ReportStatus> {
    val isAdmin = role == UserRole.ADMIN
    return when (current) {
        ReportStatus.SUBMITTED -> buildList {
            add(ReportStatus.UNDER_REVIEW)
            if (isAdmin) {
                add(ReportStatus.REJECTED)
                add(ReportStatus.FLAGGED)
            }
        }
        ReportStatus.UNDER_REVIEW -> buildList {
            add(ReportStatus.ASSIGNED)
            if (isAdmin) {
                add(ReportStatus.REJECTED)
                add(ReportStatus.FLAGGED)
            }
        }
        ReportStatus.ASSIGNED -> buildList {
            add(ReportStatus.IN_PROGRESS)
            if (isAdmin) {
                add(ReportStatus.REJECTED)
                add(ReportStatus.FLAGGED)
            }
        }
        ReportStatus.IN_PROGRESS -> buildList {
            add(ReportStatus.RESOLVED)
            if (isAdmin) {
                add(ReportStatus.REJECTED)
                add(ReportStatus.FLAGGED)
            }
        }
        ReportStatus.FLAGGED -> if (isAdmin) {
            listOf(ReportStatus.UNDER_REVIEW, ReportStatus.REJECTED)
        } else {
            emptyList()
        }
        ReportStatus.REJECTED -> if (isAdmin) listOf(ReportStatus.UNDER_REVIEW) else emptyList()
        ReportStatus.RESOLVED -> emptyList()
    }
}
