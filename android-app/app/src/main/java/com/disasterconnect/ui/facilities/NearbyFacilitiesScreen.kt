package com.disasterconnect.ui.facilities

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.disasterconnect.core.location.NavigationIntentHelper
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.disasterconnect.core.location.LocationPermissionState
import com.disasterconnect.core.location.rememberLocationPermissionController
import com.disasterconnect.domain.model.Facility
import com.disasterconnect.domain.model.FacilityType
import com.disasterconnect.ui.components.ErrorBanner
import com.disasterconnect.ui.components.FacilitiesMapView
import com.disasterconnect.ui.components.FacilityTypeBadge
import com.disasterconnect.ui.components.formatDistance
import com.disasterconnect.ui.theme.DisasterConnectTheme
import com.disasterconnect.ui.theme.EmergencyRed
import com.disasterconnect.ui.theme.InfoBlue
import com.disasterconnect.ui.theme.SafeGreen

@Composable
fun NearbyFacilitiesScreen(
    onNavigateBack: () -> Unit,
    viewModel: NearbyFacilitiesViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val permissionController = rememberLocationPermissionController(
        onPermissionGranted = { viewModel.refresh() }
    )

    LaunchedEffect(Unit) {
        if (permissionController.state == LocationPermissionState.NOT_REQUESTED) {
            permissionController.requestPermission()
        }
    }

    NearbyFacilitiesContent(
        uiState = uiState,
        permissionState = permissionController.state,
        onRequestPermission = permissionController::requestPermission,
        onOpenSettings = permissionController::openAppSettings,
        onSelectFilter = viewModel::selectFilter,
        onSelectViewMode = viewModel::selectViewMode,
        onSelectFacility = viewModel::selectFacility,
        onRefresh = viewModel::refresh,
        onCallFacility = { phone ->
            val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))
            runCatching { context.startActivity(dialIntent) }
                .onFailure {
                    Toast.makeText(context, "Unable to open phone dialer.", Toast.LENGTH_SHORT).show()
                }
        },
        onDirections = { facility ->
            NavigationIntentHelper.openDirections(
                context = context,
                latitude = facility.latitude,
                longitude = facility.longitude,
                label = facility.name
            )
        },
        onNavigateBack = onNavigateBack
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NearbyFacilitiesContent(
    uiState: NearbyFacilitiesUiState,
    permissionState: LocationPermissionState,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectFilter: (FacilityType?) -> Unit,
    onSelectViewMode: (FacilitiesViewMode) -> Unit,
    onSelectFacility: (Facility?) -> Unit,
    onRefresh: () -> Unit,
    onCallFacility: (String) -> Unit,
    onDirections: (Facility) -> Unit,
    onNavigateBack: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Nearby Facilities") },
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
                            contentDescription = "Refresh Facilities"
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
        ) {
            if (uiState.isRefreshing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = uiState.viewMode == FacilitiesViewMode.MAP,
                        onClick = { onSelectViewMode(FacilitiesViewMode.MAP) },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        label = { Text("Map View") }
                    )
                    SegmentedButton(
                        selected = uiState.viewMode == FacilitiesViewMode.LIST,
                        onClick = { onSelectViewMode(FacilitiesViewMode.LIST) },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        label = { Text("List View (${uiState.facilities.size})") }
                    )
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = uiState.selectedFilter == null,
                            onClick = { onSelectFilter(null) },
                            label = { Text("All") }
                        )
                    }
                    items(FacilityType.entries, key = { it.apiValue }) { type ->
                        FilterChip(
                            selected = uiState.selectedFilter == type,
                            onClick = { onSelectFilter(type) },
                            label = { Text(type.label) }
                        )
                    }
                }

                if (permissionState != LocationPermissionState.GRANTED && uiState.userLat == null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Enable GPS to sort nearest facilities accurately.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        if (permissionState == LocationPermissionState.PERMANENTLY_DENIED) {
                            TextButton(onClick = onOpenSettings) { Text("Settings") }
                        } else {
                            TextButton(onClick = onRequestPermission) { Text("Enable GPS") }
                        }
                    }
                }

                if (uiState.errorMessage != null) {
                    ErrorBanner(message = uiState.errorMessage)
                }
            }

            when (uiState.viewMode) {
                FacilitiesViewMode.MAP -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MapLegendRow()
                        FacilitiesMapView(
                            facilities = uiState.facilities,
                            userLat = uiState.userLat,
                            userLng = uiState.userLng,
                            onFacilityClick = { onSelectFacility(it) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(bottom = 12.dp)
                        )
                    }
                }

                FacilitiesViewMode.LIST -> {
                    if (uiState.facilities.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.LocationOff,
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "No cached facilities match this filter",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(uiState.facilities, key = { it.id }) { facility ->
                                FacilityCard(
                                    facility = facility,
                                    onClick = { onSelectFacility(facility) },
                                    onDirections = { onDirections(facility) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val selected = uiState.selectedFacility
    if (selected != null) {
        ModalBottomSheet(onDismissRequest = { onSelectFacility(null) }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FacilityTypeBadge(type = selected.type)
                    Text(
                        text = formatDistance(selected.distanceMeters),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Text(
                    text = selected.name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                if (!selected.address.isNullOrBlank()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.LocationOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = selected.address,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                if (selected.capacity != null) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.People,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Capacity: ${selected.capacity} people",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { selected.phone?.let(onCallFacility) },
                        enabled = !selected.phone.isNullOrBlank(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Call,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Call")
                    }

                    Button(
                        onClick = { onDirections(selected) },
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
                }
            }
        }
    }
}

@Composable
private fun MapLegendRow() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LegendDot(color = SafeGreen, label = "Shelter")
        LegendDot(color = EmergencyRed, label = "Hospital")
        LegendDot(color = InfoBlue, label = "Relief Center")
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(color, CircleShape)
        )
        Text(text = label, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun FacilityCard(
    facility: Facility,
    onClick: () -> Unit,
    onDirections: () -> Unit = {}
) {
    ElevatedCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FacilityTypeBadge(type = facility.type)
                Text(
                    text = formatDistance(facility.distanceMeters),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = facility.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!facility.address.isNullOrBlank()) {
                Text(
                    text = facility.address,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    facility.capacity?.let {
                        Text(
                            text = "Capacity: $it",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    facility.phone?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                TextButton(
                    onClick = onDirections,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Directions,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.size(4.dp))
                    Text("Directions", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

private val previewFacilities = listOf(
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
        address = "Kalighat, Zindabazar, Sylhet",
        capacity = 500,
        phone = "+8801711000111",
        isActive = true,
        distanceMeters = 1120.0,
        createdAt = "2026-12-05T10:00:00Z",
        updatedAt = "2026-12-05T10:00:00Z"
    )
)

@Preview(showBackground = true)
@Composable
private fun NearbyFacilitiesListPreview() {
    DisasterConnectTheme {
        NearbyFacilitiesContent(
            uiState = NearbyFacilitiesUiState(
                facilities = previewFacilities,
                viewMode = FacilitiesViewMode.LIST,
                userLat = 24.8949,
                userLng = 91.8687
            ),
            permissionState = LocationPermissionState.GRANTED,
            onRequestPermission = {},
            onOpenSettings = {},
            onSelectFilter = {},
            onSelectViewMode = {},
            onSelectFacility = {},
            onRefresh = {},
            onCallFacility = {},
            onDirections = {},
            onNavigateBack = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun NearbyFacilitiesMapPreview() {
    DisasterConnectTheme {
        NearbyFacilitiesContent(
            uiState = NearbyFacilitiesUiState(
                facilities = previewFacilities,
                viewMode = FacilitiesViewMode.MAP,
                userLat = 24.8949,
                userLng = 91.8687
            ),
            permissionState = LocationPermissionState.GRANTED,
            onRequestPermission = {},
            onOpenSettings = {},
            onSelectFilter = {},
            onSelectViewMode = {},
            onSelectFacility = {},
            onRefresh = {},
            onCallFacility = {},
            onDirections = {},
            onNavigateBack = {}
        )
    }
}
