package com.disasterconnect.ui.reports

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.disasterconnect.core.location.LocationPermissionState
import com.disasterconnect.core.location.rememberLocationPermissionController
import com.disasterconnect.core.media.ImageCompressor
import com.disasterconnect.core.offline.NearbySosManager
import com.disasterconnect.core.offline.OfflineSmsDispatcher
import com.disasterconnect.data.repository.ReportRepository
import com.disasterconnect.domain.model.ReportCategory
import com.disasterconnect.ui.components.ErrorBanner
import com.disasterconnect.ui.components.LocationPickerMap
import com.disasterconnect.ui.theme.DisasterConnectTheme
import com.disasterconnect.ui.theme.EmergencyRed
import com.disasterconnect.ui.theme.SafeGreen
import com.disasterconnect.ui.theme.SafeGreenContainer
import com.disasterconnect.ui.theme.WarningAmberContainer
import java.io.File

@Composable
fun CreateReportScreen(
    onNavigateBack: () -> Unit,
    onReportSubmitted: (Long) -> Unit,
    viewModel: CreateReportViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isNearbyBroadcasting by viewModel.isNearbyBroadcasting.collectAsStateWithLifecycle()
    val nearbyBroadcastStatus by viewModel.nearbyBroadcastStatus.collectAsStateWithLifecycle()

    val permissionController = rememberLocationPermissionController(
        onPermissionGranted = { viewModel.fetchCurrentLocation(overwriteCoordinates = true) }
    )

    LaunchedEffect(permissionController.state) {
        if (permissionController.state == LocationPermissionState.GRANTED) {
            viewModel.autoFetchLocationOnce()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.reportSaved.collect { localId ->
            onReportSubmitted(localId)
        }
    }

    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var pendingVideoUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraAction by remember { mutableStateOf("photo") }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val capturedUri = pendingCameraUri
        pendingCameraUri = null
        if (success && capturedUri != null) {
            viewModel.onImagesSelected(listOf(capturedUri))
        }
    }

    val videoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CaptureVideo()
    ) { success ->
        val capturedUri = pendingVideoUri
        pendingVideoUri = null
        if (success && capturedUri != null) {
            viewModel.onImagesSelected(listOf(capturedUri))
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (pendingCameraAction == "video") {
                val (uri, _) = ImageCompressor.createVideoOutputUri(context)
                pendingVideoUri = uri
                videoLauncher.launch(uri)
            } else {
                val (uri, _) = ImageCompressor.createCameraOutputUri(context)
                pendingCameraUri = uri
                cameraLauncher.launch(uri)
            }
        } else {
            viewModel.reportError("Camera permission is needed to capture emergency photos or videos.")
        }
    }

    val nearbyPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions.values.all { it }) {
            viewModel.startNearbyBroadcastForPrompt()
        } else {
            viewModel.reportError("Nearby / Bluetooth permissions are required to broadcast SOS locally.")
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(ReportRepository.MAX_REPORT_IMAGES)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.onImagesSelected(uris)
        }
    }

    CreateReportContent(
        uiState = uiState,
        locationPermissionState = permissionController.state,
        onRequestLocationPermission = permissionController::requestPermission,
        onOpenAppSettings = permissionController::openAppSettings,
        onUseMyGps = { viewModel.fetchCurrentLocation(overwriteCoordinates = true) },
        onMapPinMoved = viewModel::onMapPinMoved,
        onCategorySelected = viewModel::onCategorySelected,
        onDescriptionChange = viewModel::onDescriptionChange,
        onLatitudeChange = viewModel::onLatitudeChange,
        onLongitudeChange = viewModel::onLongitudeChange,
        onCaptureCamera = {
            pendingCameraAction = "photo"
            val hasCamera = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
            if (hasCamera) {
                val (uri, _) = ImageCompressor.createCameraOutputUri(context)
                pendingCameraUri = uri
                cameraLauncher.launch(uri)
            } else {
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            }
        },
        onCaptureVideo = {
            pendingCameraAction = "video"
            val hasCamera = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
            if (hasCamera) {
                val (uri, _) = ImageCompressor.createVideoOutputUri(context)
                pendingVideoUri = uri
                videoLauncher.launch(uri)
            } else {
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            }
        },
        onPickGallery = {
            galleryLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
            )
        },
        onRemoveImage = viewModel::removeImage,
        onSubmit = viewModel::submitReport,
        onNavigateBack = onNavigateBack
    )

    val offlinePrompt = uiState.offlineDispatchPrompt
    if (offlinePrompt != null) {
        AlertDialog(
            onDismissRequest = {
                viewModel.stopNearbyBroadcast()
                viewModel.continueToOfflineReportDetail()
            },
            title = { Text("Saved Offline — Emergency Dispatch") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "No internet connection detected. Your report is safely queued in local storage. You can alert responders right now without internet:",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Button(
                        onClick = {
                            val smsBody = OfflineSmsDispatcher.buildSosSmsBody(
                                category = offlinePrompt.category,
                                description = offlinePrompt.description,
                                clientUuid = offlinePrompt.clientUuid,
                                latitude = offlinePrompt.latitude,
                                longitude = offlinePrompt.longitude
                            )
                            val opened = OfflineSmsDispatcher.openSmsComposer(
                                context = context,
                                phoneNumber = uiState.emergencySmsNumber,
                                body = smsBody
                            )
                            if (!opened) {
                                viewModel.reportError("No SMS app available on this device.")
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Sms,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Send Emergency SMS Now")
                    }

                    OutlinedButton(
                        onClick = {
                            if (isNearbyBroadcasting) {
                                viewModel.stopNearbyBroadcast()
                            } else {
                                val required = NearbySosManager.requiredPermissions()
                                val allGranted = required.all { perm ->
                                    ContextCompat.checkSelfPermission(context, perm) ==
                                        PackageManager.PERMISSION_GRANTED
                                }
                                if (allGranted) {
                                    viewModel.startNearbyBroadcastForPrompt()
                                } else {
                                    nearbyPermissionsLauncher.launch(required.toTypedArray())
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WifiTethering,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(if (isNearbyBroadcasting) "Stop Nearby SOS" else "Broadcast Nearby SOS (P2P)")
                    }

                    if (!nearbyBroadcastStatus.isNullOrBlank()) {
                        Text(
                            text = nearbyBroadcastStatus.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.stopNearbyBroadcast()
                        viewModel.continueToOfflineReportDetail()
                    }
                ) {
                    Text("Open Report Details")
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CreateReportContent(
    uiState: CreateReportUiState,
    locationPermissionState: LocationPermissionState,
    onRequestLocationPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onUseMyGps: () -> Unit,
    onMapPinMoved: (Double, Double) -> Unit,
    onCategorySelected: (ReportCategory) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onLatitudeChange: (String) -> Unit,
    onLongitudeChange: (String) -> Unit,
    onCaptureCamera: () -> Unit,
    onPickGallery: () -> Unit,
    onRemoveImage: (String) -> Unit,
    onSubmit: () -> Unit,
    onNavigateBack: () -> Unit,
    onCaptureVideo: () -> Unit = {}
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Report Emergency") },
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (uiState.errorMessage != null) {
                ErrorBanner(message = uiState.errorMessage)
            }

            if (uiState.feedbackMessage != null) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = SafeGreenContainer)
                ) {
                    Text(
                        text = uiState.feedbackMessage,
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = SafeGreen,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Emergency Category",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ReportCategory.entries.forEach { category ->
                        FilterChip(
                            selected = uiState.category == category,
                            onClick = { onCategorySelected(category) },
                            label = { Text(category.label) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = uiState.description,
                onValueChange = onDescriptionChange,
                label = { Text("Incident Description (min 10 chars)") },
                placeholder = { Text("Describe the situation, severity, and people affected...") },
                minLines = 4,
                maxLines = 8,
                supportingText = {
                    Text("${uiState.description.trim().length} / 2000")
                },
                modifier = Modifier.fillMaxWidth()
            )

            // Location Permission + GPS + Interactive OpenStreetMap Pin Picker
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.LocationOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text(
                                    text = "Incident Location",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = uiState.locationMessage
                                        ?: "Tap map or drag pin to set exact spot.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (locationPermissionState == LocationPermissionState.GRANTED) {
                            TextButton(
                                onClick = onUseMyGps,
                                enabled = !uiState.isFetchingLocation
                            ) {
                                if (uiState.isFetchingLocation) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Outlined.MyLocation,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text("Use GPS")
                                }
                            }
                        }
                    }

                    LocationPermissionBanner(
                        state = locationPermissionState,
                        onRequestPermission = onRequestLocationPermission,
                        onOpenSettings = onOpenAppSettings
                    )

                    LocationPickerMap(
                        selectedLat = uiState.selectedLat,
                        selectedLng = uiState.selectedLng,
                        userLat = uiState.userLat,
                        userLng = uiState.userLng,
                        onLocationSelected = onMapPinMoved,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = uiState.latitudeText,
                            onValueChange = onLatitudeChange,
                            label = { Text("Latitude") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = uiState.longitudeText,
                            onValueChange = onLongitudeChange,
                            label = { Text("Longitude") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Photo & Video Evidence (photos <= 10 MB, videos <= 100 MB)
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Media Evidence (Up to 5 files)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${uiState.attachedImages.size}/${ReportRepository.MAX_REPORT_IMAGES} attached • Photos <= 10 MB, Videos <= 100 MB",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (uiState.isProcessingImages) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onCaptureCamera,
                            enabled = !uiState.isSubmitting &&
                                uiState.attachedImages.size < ReportRepository.MAX_REPORT_IMAGES,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CameraAlt,
                                    contentDescription = "Take photo",
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Photo",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onCaptureVideo,
                            enabled = !uiState.isSubmitting &&
                                uiState.attachedImages.size < ReportRepository.MAX_REPORT_IMAGES,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Videocam,
                                    contentDescription = "Record video",
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Video",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onPickGallery,
                            enabled = !uiState.isSubmitting &&
                                uiState.attachedImages.size < ReportRepository.MAX_REPORT_IMAGES,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PhotoLibrary,
                                    contentDescription = "Choose from gallery",
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Gallery",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    if (uiState.attachedImages.isNotEmpty()) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(vertical = 4.dp)
                        ) {
                            items(
                                items = uiState.attachedImages,
                                key = { it.filePath }
                            ) { img ->
                                val isVideo = img.mediaType == "video"
                                val sizeLabel = if (img.sizeBytes >= 1_048_576L) {
                                    "%.1f MB".format(img.sizeBytes / 1_048_576.0)
                                } else {
                                    "${(img.sizeBytes / 1024L).coerceAtLeast(1L)} KB"
                                }
                                Box(
                                    modifier = Modifier
                                        .size(100.dp)
                                        .clip(MaterialTheme.shapes.medium)
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                ) {
                                    if (isVideo) {
                                        Column(
                                            modifier = Modifier.fillMaxSize(),
                                            verticalArrangement = Arrangement.Center,
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.PlayCircleOutline,
                                                contentDescription = "Selected video",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(36.dp)
                                            )
                                            Text(
                                                text = "VIDEO",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    } else {
                                        AsyncImage(
                                            model = File(img.filePath),
                                            contentDescription = "Selected evidence photo",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    IconButton(
                                        onClick = { onRemoveImage(img.filePath) },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .size(24.dp)
                                            .background(Color.Black.copy(alpha = 0.65f), CircleShape)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = "Remove media",
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    Text(
                                        text = sizeLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(4.dp)
                                            .background(
                                                Color.Black.copy(alpha = 0.65f),
                                                MaterialTheme.shapes.extraSmall
                                            )
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (uiState.isSubmitting && uiState.uploadProgressText != null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        text = uiState.uploadProgressText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Button(
                onClick = onSubmit,
                enabled = !uiState.isSubmitting && !uiState.isProcessingImages,
                colors = ButtonDefaults.buttonColors(
                    containerColor = EmergencyRed,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                if (uiState.isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = Color.White
                    )
                } else {
                    Text("Submit Emergency Report", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun LocationPermissionBanner(
    state: LocationPermissionState,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit
) {
    when (state) {
        LocationPermissionState.GRANTED -> Unit
        LocationPermissionState.NOT_REQUESTED,
        LocationPermissionState.DENIED -> {
            Card(
                colors = CardDefaults.cardColors(containerColor = WarningAmberContainer.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (state == LocationPermissionState.DENIED) {
                            "Location access denied. Grant permission to auto-fill GPS."
                        } else {
                            "Allow location access to auto-detect your coordinates."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onRequestPermission) {
                        Text("Allow GPS")
                    }
                }
            }
        }
        LocationPermissionState.PERMANENTLY_DENIED -> {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Location permission permanently denied. Enable in Settings or drag the pin.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Open App Settings")
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun CreateReportScreenPreview() {
    DisasterConnectTheme {
        CreateReportContent(
            uiState = CreateReportUiState(
                category = ReportCategory.FLOOD,
                description = "Severe street flooding near Zindabazar point, road blocked.",
                userLat = 24.8949,
                userLng = 91.8687,
                locationMessage = "GPS locked (24.8949, 91.8687)"
            ),
            locationPermissionState = LocationPermissionState.GRANTED,
            onRequestLocationPermission = {},
            onOpenAppSettings = {},
            onUseMyGps = {},
            onMapPinMoved = { _, _ -> },
            onCategorySelected = {},
            onDescriptionChange = {},
            onLatitudeChange = {},
            onLongitudeChange = {},
            onCaptureCamera = {},
            onPickGallery = {},
            onRemoveImage = {},
            onSubmit = {},
            onNavigateBack = {}
        )
    }
}
