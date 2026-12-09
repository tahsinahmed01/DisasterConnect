package com.disasterconnect.ui.admin

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.disasterconnect.domain.model.AdminStats
import com.disasterconnect.domain.model.AffectedArea
import com.disasterconnect.domain.model.DailyReportCount
import com.disasterconnect.domain.model.ReportCategory
import com.disasterconnect.ui.components.ErrorBanner
import com.disasterconnect.ui.theme.DisasterConnectTheme
import java.util.Locale

@Composable
fun AdminStatsScreen(
    onNavigateBack: () -> Unit,
    viewModel: AdminStatsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    AdminStatsContent(
        uiState = uiState,
        onRefresh = viewModel::refresh,
        onNavigateBack = onNavigateBack
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminStatsContent(
    uiState: AdminStatsUiState,
    onRefresh: () -> Unit,
    onNavigateBack: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("System Analytics") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onRefresh) {
                        Icon(imageVector = Icons.Outlined.Refresh, contentDescription = "Refresh")
                    }
                }
            )
        }
    ) { innerPadding ->
        val stats = uiState.stats
        when {
            uiState.isLoading && stats == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (uiState.errorMessage != null) {
                        item(key = "error_banner") { ErrorBanner(message = uiState.errorMessage) }
                    }

                    if (stats != null) {
                        item(key = "metrics_row_1") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                StatTile(
                                    label = "Total Reports",
                                    value = stats.totalReports.toString(),
                                    modifier = Modifier.weight(1f)
                                )
                                StatTile(
                                    label = "Approved Volunteers",
                                    value = stats.activeApprovedVolunteers.toString(),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        item(key = "metrics_row_timing") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                StatTile(
                                    label = "Avg Response",
                                    value = formatMinutesMetric(stats.avgResponseMinutes),
                                    modifier = Modifier.weight(1f)
                                )
                                StatTile(
                                    label = "Avg Resolution",
                                    value = formatMinutesMetric(stats.avgResolutionMinutes),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        item(key = "metrics_row_2") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                StatTile(
                                    label = "Flagged Reports",
                                    value = stats.flaggedReports.toString(),
                                    modifier = Modifier.weight(1f)
                                )
                                StatTile(
                                    label = "Pending Volunteers",
                                    value = stats.pendingVolunteers.toString(),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        item(key = "metrics_row_3") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                StatTile(
                                    label = "Active Facilities",
                                    value = stats.activeFacilities.toString(),
                                    modifier = Modifier.weight(1f)
                                )
                                StatTile(
                                    label = "Announcements",
                                    value = stats.publishedAnnouncements.toString(),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        item(key = "category_bar_chart") {
                            CategoryBarChartCard(counts = stats.reportsByCategory)
                        }

                        if (stats.reportsPerDay.isNotEmpty()) {
                            item(key = "daily_trend_chart") {
                                DailyTrendCard(days = stats.reportsPerDay)
                            }
                        }

                        item(key = "top_affected_areas") {
                            TopAffectedAreasCard(areas = stats.topAffectedAreas)
                        }

                        item(key = "status_breakdown") {
                            BreakdownCard(
                                title = "Reports by Status",
                                entries = stats.reportsByStatus
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryBarChartCard(counts: Map<String, Int>) {
    val entries = ReportCategory.entries.map { category ->
        Triple(category, shortCategoryLabel(category), counts[category.apiValue] ?: 0)
    }
    val maxCount = entries.maxOfOrNull { it.third }?.coerceAtLeast(1) ?: 1
    val barColors = listOf(
        Color(0xFF1565C0), // flood
        Color(0xFFD32F2F), // fire
        Color(0xFFC62828), // medical
        Color(0xFFEF6C00), // road_blockage
        Color(0xFF6A1B9A), // missing_person
        Color(0xFF455A64)  // other
    )
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Reports by Category",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            HorizontalDivider()

            if (entries.all { it.third == 0 }) {
                Text(
                    text = "No report data yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    entries.forEach { (_, _, count) ->
                        Text(
                            text = count.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                ) {
                    val baselineY = size.height - 2.dp.toPx()
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, baselineY),
                        end = Offset(size.width, baselineY),
                        strokeWidth = 1.dp.toPx()
                    )

                    val slotWidth = size.width / entries.size
                    val barWidth = (slotWidth * 0.54f).coerceAtLeast(12f)
                    val usableHeight = (baselineY - 6.dp.toPx()).coerceAtLeast(1f)

                    entries.forEachIndexed { index, (_, _, count) ->
                        val ratio = count.toFloat() / maxCount.toFloat()
                        val barHeight = (usableHeight * ratio).coerceAtLeast(
                            if (count > 0) 6.dp.toPx() else 2.dp.toPx()
                        )
                        val left = index * slotWidth + (slotWidth - barWidth) / 2f
                        val top = baselineY - barHeight

                        drawRoundRect(
                            color = barColors[index % barColors.size],
                            topLeft = Offset(left, top),
                            size = Size(barWidth, barHeight),
                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    entries.forEach { (_, shortLabel, _) ->
                        Text(
                            text = shortLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DailyTrendCard(days: List<DailyReportCount>) {
    val totalWindow = days.sumOf { it.count }
    val maxDay = days.maxOfOrNull { it.count }?.coerceAtLeast(1) ?: 1
    val barColor = MaterialTheme.colorScheme.primary
    val baselineColor = MaterialTheme.colorScheme.outlineVariant

    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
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
                    text = "Last 14 Days Trend",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "$totalWindow total",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
            HorizontalDivider()

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(72.dp)
            ) {
                val baselineY = size.height - 2.dp.toPx()
                drawLine(
                    color = baselineColor,
                    start = Offset(0f, baselineY),
                    end = Offset(size.width, baselineY),
                    strokeWidth = 1.dp.toPx()
                )
                val slotWidth = size.width / days.size.coerceAtLeast(1)
                val barWidth = (slotWidth * 0.62f).coerceAtLeast(4f)
                val usableHeight = (baselineY - 4.dp.toPx()).coerceAtLeast(1f)

                days.forEachIndexed { index, item ->
                    val ratio = item.count.toFloat() / maxDay.toFloat()
                    val barHeight = (usableHeight * ratio).coerceAtLeast(
                        if (item.count > 0) 4.dp.toPx() else 1.5.dp.toPx()
                    )
                    val left = index * slotWidth + (slotWidth - barWidth) / 2f
                    val top = baselineY - barHeight
                    drawRoundRect(
                        color = if (item.count > 0) barColor else baselineColor,
                        topLeft = Offset(left, top),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = days.first().date,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = days.last().date,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TopAffectedAreasCard(areas: List<AffectedArea>) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Top Affected Areas",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            HorizontalDivider()
            if (areas.isEmpty()) {
                Text(
                    text = "No area hotspots recorded yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                areas.forEachIndexed { index, area ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = String.format(
                                Locale.US,
                                "%d. Grid (%.2f, %.2f)",
                                index + 1,
                                area.lat,
                                area.lng
                            ),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "${area.count} reports",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    ElevatedCard(modifier = modifier) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun BreakdownCard(
    title: String,
    entries: Map<String, Int>
) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            HorizontalDivider()
            if (entries.isEmpty()) {
                Text(
                    text = "No data available.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                entries.entries.forEach { (key, count) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = key.replace('_', ' ').replaceFirstChar { it.uppercase() },
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = count.toString(),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

private fun shortCategoryLabel(category: ReportCategory): String = when (category) {
    ReportCategory.FLOOD -> "Flood"
    ReportCategory.FIRE -> "Fire"
    ReportCategory.MEDICAL -> "Med"
    ReportCategory.ROAD_BLOCKAGE -> "Road"
    ReportCategory.MISSING_PERSON -> "Person"
    ReportCategory.OTHER -> "Other"
}

private fun formatMinutesMetric(minutes: Double?): String {
    if (minutes == null) return "—"
    return if (minutes >= 60.0) {
        String.format(Locale.US, "%.1fh", minutes / 60.0)
    } else {
        String.format(Locale.US, "%.1fm", minutes)
    }
}

@Preview(showBackground = true)
@Composable
private fun AdminStatsPreview() {
    DisasterConnectTheme {
        AdminStatsContent(
            uiState = AdminStatsUiState(
                stats = AdminStats(
                    totalReports = 18,
                    flaggedReports = 2,
                    pendingVolunteers = 1,
                    activeApprovedVolunteers = 4,
                    totalUsers = 12,
                    activeFacilities = 15,
                    publishedAnnouncements = 3,
                    avgResponseMinutes = 11.4,
                    avgResolutionMinutes = 46.8,
                    reportsPerDay = listOf(
                        DailyReportCount("2026-12-03", 1),
                        DailyReportCount("2026-12-04", 2),
                        DailyReportCount("2026-12-05", 0),
                        DailyReportCount("2026-12-06", 4),
                        DailyReportCount("2026-12-07", 3),
                        DailyReportCount("2026-12-08", 5),
                        DailyReportCount("2026-12-09", 3)
                    ),
                    topAffectedAreas = listOf(
                        AffectedArea(24.90, 91.87, 7),
                        AffectedArea(24.89, 91.85, 5),
                        AffectedArea(23.81, 90.37, 3)
                    ),
                    reportsByStatus = mapOf(
                        "submitted" to 4,
                        "assigned" to 3,
                        "in_progress" to 5,
                        "resolved" to 6
                    ),
                    reportsByCategory = mapOf(
                        "flood" to 6,
                        "fire" to 2,
                        "medical" to 5,
                        "road_blockage" to 3,
                        "missing_person" to 1,
                        "other" to 1
                    )
                )
            ),
            onRefresh = {},
            onNavigateBack = {}
        )
    }
}
