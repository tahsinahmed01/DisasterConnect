package com.disasterconnect.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.disasterconnect.domain.model.AnnouncementSeverity
import com.disasterconnect.domain.model.FacilityType
import com.disasterconnect.domain.model.ReportStatus
import com.disasterconnect.domain.model.SyncState
import com.disasterconnect.ui.theme.EmergencyRed
import com.disasterconnect.ui.theme.EmergencyRedContainer
import com.disasterconnect.ui.theme.InfoBlue
import com.disasterconnect.ui.theme.InfoBlueContainer
import com.disasterconnect.ui.theme.OnEmergencyRedContainer
import com.disasterconnect.ui.theme.SafeGreen
import com.disasterconnect.ui.theme.SafeGreenContainer
import com.disasterconnect.ui.theme.WarningAmber
import com.disasterconnect.ui.theme.WarningAmberContainer
import java.util.Locale

@Composable
fun SyncStateBadge(
    syncState: SyncState,
    modifier: Modifier = Modifier
) {
    val (bg, fg, icon) = when (syncState) {
        SyncState.PENDING -> Triple(WarningAmberContainer, WarningAmber, Icons.Outlined.CloudOff)
        SyncState.SYNCING -> Triple(InfoBlueContainer, InfoBlue, Icons.Outlined.CloudSync)
        SyncState.SYNCED -> Triple(SafeGreenContainer, SafeGreen, Icons.Outlined.CloudDone)
        SyncState.FAILED -> Triple(EmergencyRedContainer, EmergencyRed, Icons.Outlined.ErrorOutline)
    }

    Surface(
        modifier = modifier,
        color = bg,
        shape = MaterialTheme.shapes.small
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = syncState.label,
                tint = fg,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = syncState.name,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = fg
            )
        }
    }
}

@Composable
fun reportStatusColors(status: ReportStatus): Pair<Color, Color> = when (status) {
    ReportStatus.SUBMITTED -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
    ReportStatus.UNDER_REVIEW -> InfoBlueContainer to InfoBlue
    ReportStatus.ASSIGNED, ReportStatus.IN_PROGRESS -> WarningAmberContainer to WarningAmber
    ReportStatus.RESOLVED -> SafeGreenContainer to SafeGreen
    ReportStatus.REJECTED, ReportStatus.FLAGGED -> EmergencyRedContainer to EmergencyRed
}

@Composable
fun ReportStatusBadge(
    status: ReportStatus,
    modifier: Modifier = Modifier
) {
    val (bg, fg) = reportStatusColors(status)

    Surface(
        modifier = modifier,
        color = bg,
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            text = status.label,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = fg
        )
    }
}

@Composable
fun PriorityBadge(
    score: Int,
    modifier: Modifier = Modifier
) {
    val (bg, fg, label) = when {
        score >= 60 -> Triple(EmergencyRedContainer, EmergencyRed, "P$score High")
        score >= 35 -> Triple(WarningAmberContainer, WarningAmber, "P$score Med")
        else -> Triple(InfoBlueContainer, InfoBlue, "P$score Low")
    }

    Surface(
        modifier = modifier,
        color = bg,
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = fg
        )
    }
}

@Composable
fun OfflineP2pBadge(
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = EmergencyRedContainer,
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            text = "OFFLINE P2P SOS",
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = EmergencyRed
        )
    }
}

@Composable
fun FacilityTypeBadge(
    type: FacilityType,
    modifier: Modifier = Modifier
) {
    val (bg, fg) = when (type) {
        FacilityType.SHELTER -> SafeGreenContainer to SafeGreen
        FacilityType.HOSPITAL -> EmergencyRedContainer to EmergencyRed
        FacilityType.RELIEF_CENTER -> InfoBlueContainer to InfoBlue
    }

    Surface(
        modifier = modifier,
        color = bg,
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            text = type.label,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = fg
        )
    }
}

@Composable
fun AnnouncementSeverityBadge(
    severity: AnnouncementSeverity,
    modifier: Modifier = Modifier
) {
    val (bg, fg) = when (severity) {
        AnnouncementSeverity.CRITICAL -> EmergencyRedContainer to EmergencyRed
        AnnouncementSeverity.WARNING -> WarningAmberContainer to WarningAmber
        AnnouncementSeverity.INFO -> InfoBlueContainer to InfoBlue
    }

    Surface(
        modifier = modifier,
        color = bg,
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            text = severity.label.uppercase(Locale.US),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = fg
        )
    }
}

fun formatDistance(distanceMeters: Double?): String {
    if (distanceMeters == null) return "Distance unknown"
    return if (distanceMeters < 1000.0) {
        "${distanceMeters.toInt()} m"
    } else {
        String.format(Locale.US, "%.1f km", distanceMeters / 1000.0)
    }
}

@Composable
fun SafetyDisclaimerBanner(modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = WarningAmberContainer.copy(alpha = 0.65f)
        )
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.WarningAmber,
                contentDescription = "Safety Notice",
                tint = WarningAmber
            )
            Text(
                text = "This app does not replace official emergency services.",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = Color(0xFF4A2500)
            )
        }
    }
}

@Composable
fun ErrorBanner(
    message: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = EmergencyRedContainer)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.ErrorOutline,
                contentDescription = "Error",
                tint = EmergencyRed
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = OnEmergencyRedContainer
            )
        }
    }
}

@Composable
fun OfflineBanner(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = Color(0xFF37474F),
        contentColor = Color.White
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.WifiOff,
                contentDescription = "Offline",
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "Offline mode — reports are saved locally and will sync automatically.",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White
            )
        }
    }
}
