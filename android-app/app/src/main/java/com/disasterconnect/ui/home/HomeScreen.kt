package com.disasterconnect.ui.home

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.automirrored.outlined.ListAlt
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.LocalHospital
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.ReportProblem
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.disasterconnect.domain.model.Announcement
import com.disasterconnect.domain.model.AnnouncementSeverity
import com.disasterconnect.domain.model.Facility
import com.disasterconnect.domain.model.FacilityType
import com.disasterconnect.domain.model.User
import com.disasterconnect.domain.model.UserRole
import com.disasterconnect.ui.components.AnnouncementSeverityBadge
import com.disasterconnect.ui.components.FacilityTypeBadge
import com.disasterconnect.ui.components.SafetyDisclaimerBanner
import com.disasterconnect.ui.components.formatDistance
import com.disasterconnect.ui.components.formatTimestamp
import com.disasterconnect.ui.theme.DisasterConnectTheme
import com.disasterconnect.ui.theme.EmergencyRed

@Composable
fun HomeScreen(
    onReportEmergency: () -> Unit,
    onOpenMyReports: () -> Unit,
    onOpenFacilities: () -> Unit,
    onOpenAnnouncements: () -> Unit,
    onOpenProfile: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val isPreview = LocalInspectionMode.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var hasNotificationPermission by remember {
        mutableStateOf(
            isPreview ||
                Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
        )
    }
    var promptedOnce by rememberSaveable { mutableStateOf(false) }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!isPreview &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !hasNotificationPermission &&
            !promptedOnce
        ) {
            promptedOnce = true
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    HomeContent(
        uiState = uiState,
        showNotificationPrompt = !hasNotificationPermission &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
        onEnableNotifications = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        },
        onReportEmergency = onReportEmergency,
        onOpenMyReports = onOpenMyReports,
        onOpenFacilities = onOpenFacilities,
        onOpenAnnouncements = onOpenAnnouncements,
        onOpenProfile = onOpenProfile
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeContent(
    uiState: HomeUiState,
    showNotificationPrompt: Boolean = false,
    onEnableNotifications: () -> Unit = {},
    onReportEmergency: () -> Unit,
    onOpenMyReports: () -> Unit,
    onOpenFacilities: () -> Unit,
    onOpenAnnouncements: () -> Unit,
    onOpenProfile: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("DisasterConnect") },
                actions = {
                    IconButton(onClick = onOpenAnnouncements) {
                        Icon(
                            imageVector = Icons.Outlined.Campaign,
                            contentDescription = "Announcements"
                        )
                    }
                    IconButton(onClick = onOpenProfile) {
                        Icon(
                            imageVector = Icons.Outlined.Person,
                            contentDescription = "Profile"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SafetyDisclaimerBanner()

            if (showNotificationPrompt) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.NotificationsActive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Enable notifications to receive emergency alerts & status updates.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        TextButton(onClick = onEnableNotifications) {
                            Text("Allow")
                        }
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = if (uiState.user != null) {
                            "Welcome, ${uiState.user.name}"
                        } else {
                            "Emergency Coordination"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    val roleSummary = uiState.user?.let { user ->
                        val approvalNote = if (user.role == UserRole.VOLUNTEER && !user.isApproved) {
                            " (Pending Admin Approval)"
                        } else {
                            ""
                        }
                        "Role: ${user.role.label}$approvalNote"
                    } ?: "Offline-first incident reporting active"
                    Text(
                        text = roleSummary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Button(
                onClick = onReportEmergency,
                colors = ButtonDefaults.buttonColors(
                    containerColor = EmergencyRed,
                    contentColor = Color.White
                ),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.ReportProblem,
                    contentDescription = null,
                    modifier = Modifier.size(30.dp)
                )
                Spacer(modifier = Modifier.size(12.dp))
                Column {
                    Text(
                        text = "Report Emergency",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Works offline • GPS, map pin & photos",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }

            // Latest Announcement Card
            ElevatedCard(
                onClick = onOpenAnnouncements,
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
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Campaign,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Latest Announcement",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        uiState.latestAnnouncement?.let {
                            AnnouncementSeverityBadge(severity = it.severity)
                        }
                    }

                    val latest = uiState.latestAnnouncement
                    if (latest != null) {
                        Text(
                            text = latest.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = latest.body,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Published ${formatTimestamp(latest.publishedAt ?: latest.createdAt)} • Tap for all alerts",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Text(
                            text = "No cached announcements yet. Tap to check alerts.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Nearest 3 Cached Facilities Card
            OutlinedCard(
                onClick = onOpenFacilities,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.LocalHospital,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Nearest Facilities",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        TextButton(onClick = onOpenFacilities) {
                            Text("View Map")
                        }
                    }

                    if (uiState.nearestFacilities.isEmpty()) {
                        Text(
                            text = "Tap to load shelters, hospitals, and relief centers.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        uiState.nearestFacilities.take(3).forEachIndexed { index, facility ->
                            if (index > 0) {
                                HorizontalDivider()
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = facility.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    FacilityTypeBadge(type = facility.type)
                                }
                                Spacer(modifier = Modifier.size(8.dp))
                                Text(
                                    text = formatDistance(facility.distanceMeters),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            OutlinedCard(
                onClick = onOpenMyReports,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ListAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "My Reports",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${uiState.totalReportsCount} saved locally" +
                                if (uiState.pendingSyncCount > 0) {
                                    " • ${uiState.pendingSyncCount} pending sync"
                                } else {
                                    ""
                                },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            OutlinedCard(
                onClick = onOpenProfile,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Person,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "My Profile & Account",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "View or update your contact details and session",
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
private fun HomeScreenPreview() {
    DisasterConnectTheme {
        HomeContent(
            uiState = HomeUiState(
                user = User(
                    id = "u-1",
                    name = "Shakibul Tanvir",
                    email = "shakibul@example.com",
                    phone = "+8801712345678",
                    role = UserRole.CITIZEN,
                    isApproved = true,
                    createdAt = "2026-12-05T10:00:00Z"
                ),
                totalReportsCount = 3,
                pendingSyncCount = 1,
                latestAnnouncement = Announcement(
                    id = "a-1",
                    title = "Surma River Flood Warning",
                    body = "Water level crossed danger mark in Sylhet city wards. Use nearby shelters if needed.",
                    severity = AnnouncementSeverity.CRITICAL,
                    createdBy = "admin",
                    isPublished = true,
                    publishedAt = "2026-12-05T18:00:00Z",
                    createdAt = "2026-12-05T18:00:00Z"
                ),
                nearestFacilities = listOf(
                    Facility(
                        id = "f-1",
                        name = "Sylhet Womens Medical College Hospital",
                        type = FacilityType.HOSPITAL,
                        latitude = 24.8925,
                        longitude = 91.8740,
                        address = "Mirboxtula, Sylhet",
                        capacity = 450,
                        phone = "+880821728444",
                        isActive = true,
                        distanceMeters = 594.0,
                        createdAt = "2026-12-05T10:00:00Z",
                        updatedAt = "2026-12-05T10:00:00Z"
                    ),
                    Facility(
                        id = "f-2",
                        name = "Sylhet Govt. Pilot High School Shelter",
                        type = FacilityType.SHELTER,
                        latitude = 24.8902,
                        longitude = 91.8682,
                        address = "Kalighat, Zindabazar",
                        capacity = 500,
                        phone = "+8801711000111",
                        isActive = true,
                        distanceMeters = 1120.0,
                        createdAt = "2026-12-05T10:00:00Z",
                        updatedAt = "2026-12-05T10:00:00Z"
                    )
                )
            ),
            onReportEmergency = {},
            onOpenMyReports = {},
            onOpenFacilities = {},
            onOpenAnnouncements = {},
            onOpenProfile = {}
        )
    }
}
