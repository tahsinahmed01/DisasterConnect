package com.disasterconnect.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.disasterconnect.domain.model.Facility
import com.disasterconnect.domain.model.FacilityType
import com.disasterconnect.domain.model.Report
import com.disasterconnect.ui.theme.EmergencyRed
import com.disasterconnect.ui.theme.InfoBlue
import com.disasterconnect.ui.theme.SafeGreen
import com.disasterconnect.ui.theme.WarningAmber
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker

@Composable
fun LocationPickerMap(
    selectedLat: Double,
    selectedLng: Double,
    userLat: Double?,
    userLng: Double?,
    onLocationSelected: (Double, Double) -> Unit,
    modifier: Modifier = Modifier
) {
    if (LocalInspectionMode.current) {
        MapPreviewPlaceholder(
            title = "OpenStreetMap Location Picker",
            subtitle = "Selected pin: %.4f, %.4f".format(selectedLat, selectedLng),
            modifier = modifier
        )
        return
    }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnLocationSelected by rememberUpdatedState(onLocationSelected)

    val mapView = remember(context) {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            controller.setZoom(15.5)
            controller.setCenter(GeoPoint(selectedLat, selectedLng))
        }
    }

    val userDotIcon = remember(context) { createUserDotDrawable(context) }
    val pinIcon = remember(context) { createPinDrawable(context, EmergencyRed.toArgb()) }

    var lastCenteredCoords by remember { mutableStateOf(selectedLat to selectedLng) }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_DESTROY -> mapView.onDetach()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    AndroidView(
        factory = { mapView },
        update = { view ->
            view.overlays.clear()

            view.overlays.add(
                MapEventsOverlay(object : MapEventsReceiver {
                    override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                        currentOnLocationSelected(p.latitude, p.longitude)
                        return true
                    }

                    override fun longPressHelper(p: GeoPoint): Boolean {
                        currentOnLocationSelected(p.latitude, p.longitude)
                        return true
                    }
                })
            )

            if (userLat != null && userLng != null) {
                val userMarker = Marker(view).apply {
                    position = GeoPoint(userLat, userLng)
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    icon = userDotIcon
                    title = "Your Current Location"
                }
                view.overlays.add(userMarker)
            }

            val selectedMarker = Marker(view).apply {
                position = GeoPoint(selectedLat, selectedLng)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                icon = pinIcon
                title = "Incident Location"
                snippet = "Drag or tap map to adjust"
                isDraggable = true
                setOnMarkerDragListener(object : Marker.OnMarkerDragListener {
                    override fun onMarkerDrag(marker: Marker) = Unit
                    override fun onMarkerDragStart(marker: Marker) = Unit
                    override fun onMarkerDragEnd(marker: Marker) {
                        val pos = marker.position
                        currentOnLocationSelected(pos.latitude, pos.longitude)
                    }
                })
            }
            view.overlays.add(selectedMarker)

            if (lastCenteredCoords != (selectedLat to selectedLng)) {
                lastCenteredCoords = selectedLat to selectedLng
                view.controller.animateTo(GeoPoint(selectedLat, selectedLng))
            }

            view.invalidate()
        },
        modifier = modifier.clip(MaterialTheme.shapes.medium)
    )
}

@Composable
fun FacilitiesMapView(
    facilities: List<Facility>,
    userLat: Double?,
    userLng: Double?,
    onFacilityClick: (Facility) -> Unit,
    modifier: Modifier = Modifier
) {
    val defaultLat = userLat ?: facilities.firstOrNull()?.latitude ?: 24.8949
    val defaultLng = userLng ?: facilities.firstOrNull()?.longitude ?: 91.8687

    if (LocalInspectionMode.current) {
        MapPreviewPlaceholder(
            title = "Sylhet Emergency Facilities Map",
            subtitle = "${facilities.size} cached facilities • User GPS: %.4f, %.4f".format(defaultLat, defaultLng),
            modifier = modifier
        )
        return
    }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnFacilityClick by rememberUpdatedState(onFacilityClick)

    val mapView = remember(context) {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            controller.setZoom(13.8)
            controller.setCenter(GeoPoint(defaultLat, defaultLng))
        }
    }

    val userDotIcon = remember(context) { createUserDotDrawable(context) }
    val shelterIcon = remember(context) { createPinDrawable(context, SafeGreen.toArgb()) }
    val hospitalIcon = remember(context) { createPinDrawable(context, EmergencyRed.toArgb()) }
    val reliefIcon = remember(context) { createPinDrawable(context, InfoBlue.toArgb()) }

    var hasCenteredOnUser by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_DESTROY -> mapView.onDetach()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    AndroidView(
        factory = { mapView },
        update = { view ->
            view.overlays.clear()

            if (userLat != null && userLng != null) {
                val userMarker = Marker(view).apply {
                    position = GeoPoint(userLat, userLng)
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    icon = userDotIcon
                    title = "You"
                }
                view.overlays.add(userMarker)
                if (!hasCenteredOnUser) {
                    hasCenteredOnUser = true
                    view.controller.animateTo(GeoPoint(userLat, userLng))
                }
            }

            facilities.forEach { facility ->
                val marker = Marker(view).apply {
                    position = GeoPoint(facility.latitude, facility.longitude)
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    icon = when (facility.type) {
                        FacilityType.SHELTER -> shelterIcon
                        FacilityType.HOSPITAL -> hospitalIcon
                        FacilityType.RELIEF_CENTER -> reliefIcon
                    }
                    title = facility.name
                    snippet = "${facility.type.label}${facility.distanceMeters?.let { " • ${formatDistance(it)}" } ?: ""}"
                    setOnMarkerClickListener { _, _ ->
                        currentOnFacilityClick(facility)
                        true
                    }
                }
                view.overlays.add(marker)
            }

            view.invalidate()
        },
        modifier = modifier.clip(MaterialTheme.shapes.medium)
    )
}

@Composable
fun ReportsMapView(
    reports: List<Report>,
    userLat: Double?,
    userLng: Double?,
    onReportClick: (Report) -> Unit,
    modifier: Modifier = Modifier
) {
    val defaultLat = userLat ?: reports.firstOrNull()?.latitude ?: 24.8949
    val defaultLng = userLng ?: reports.firstOrNull()?.longitude ?: 91.8687

    if (LocalInspectionMode.current) {
        MapPreviewPlaceholder(
            title = "Responder Incidents Map",
            subtitle = "${reports.size} reports • Center: %.4f, %.4f".format(defaultLat, defaultLng),
            modifier = modifier
        )
        return
    }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnReportClick by rememberUpdatedState(onReportClick)

    val mapView = remember(context) {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            controller.setZoom(13.5)
            controller.setCenter(GeoPoint(defaultLat, defaultLng))
        }
    }

    val userDotIcon = remember(context) { createUserDotDrawable(context) }
    val highIcon = remember(context) { createPinDrawable(context, EmergencyRed.toArgb()) }
    val medIcon = remember(context) { createPinDrawable(context, WarningAmber.toArgb()) }
    val lowIcon = remember(context) { createPinDrawable(context, InfoBlue.toArgb()) }
    val resolvedIcon = remember(context) { createPinDrawable(context, SafeGreen.toArgb()) }

    var hasCentered by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_DESTROY -> mapView.onDetach()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    AndroidView(
        factory = { mapView },
        update = { view ->
            view.overlays.clear()

            if (userLat != null && userLng != null) {
                val userMarker = Marker(view).apply {
                    position = GeoPoint(userLat, userLng)
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    icon = userDotIcon
                    title = "You"
                }
                view.overlays.add(userMarker)
                if (!hasCentered) {
                    hasCentered = true
                    view.controller.animateTo(GeoPoint(userLat, userLng))
                }
            }

            reports.forEach { report ->
                val marker = Marker(view).apply {
                    position = GeoPoint(report.latitude, report.longitude)
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    icon = when {
                        report.status == com.disasterconnect.domain.model.ReportStatus.RESOLVED -> resolvedIcon
                        report.priorityScore >= 60 -> highIcon
                        report.priorityScore >= 35 -> medIcon
                        else -> lowIcon
                    }
                    title = "${report.category.label} (P${report.priorityScore})"
                    snippet = "${report.status.label} • ${report.description.take(60)}"
                    setOnMarkerClickListener { _, _ ->
                        currentOnReportClick(report)
                        true
                    }
                }
                view.overlays.add(marker)
            }

            view.invalidate()
        },
        modifier = modifier.clip(MaterialTheme.shapes.medium)
    )
}

@Composable
private fun MapPreviewPlaceholder(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.clip(MaterialTheme.shapes.medium),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFEAF2FA))
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Map,
                    contentDescription = null,
                    modifier = Modifier.size(36.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun createUserDotDrawable(context: Context): BitmapDrawable {
    val density = context.resources.displayMetrics.density
    val size = (22 * density).toInt().coerceAtLeast(24)
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = size / 2f
    val cy = size / 2f

    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x331565C0
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, size * 0.48f, haloPaint)

    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, size * 0.30f, borderPaint)

    val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = InfoBlue.toArgb()
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, size * 0.22f, dotPaint)

    return BitmapDrawable(context.resources, bitmap)
}

private fun createPinDrawable(context: Context, fillArgb: Int): BitmapDrawable {
    val density = context.resources.displayMetrics.density
    val width = (28 * density).toInt().coerceAtLeast(32)
    val height = (36 * density).toInt().coerceAtLeast(40)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val cx = width / 2f
    val circleRadius = width * 0.38f
    val cy = circleRadius + 2f * density

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = fillArgb
        style = Paint.Style.FILL
    }
    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }

    val pointer = Path().apply {
        moveTo(cx - circleRadius * 0.72f, cy + circleRadius * 0.45f)
        lineTo(cx, height - 2f * density)
        lineTo(cx + circleRadius * 0.72f, cy + circleRadius * 0.45f)
        close()
    }
    canvas.drawPath(pointer, fillPaint)
    canvas.drawCircle(cx, cy, circleRadius, fillPaint)
    canvas.drawCircle(cx, cy, circleRadius, strokePaint)

    val innerDot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, circleRadius * 0.36f, innerDot)

    return BitmapDrawable(context.resources, bitmap)
}
