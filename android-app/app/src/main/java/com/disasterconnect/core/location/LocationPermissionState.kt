package com.disasterconnect.core.location

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

enum class LocationPermissionState {
    GRANTED,
    NOT_REQUESTED,
    DENIED,
    PERMANENTLY_DENIED
}

@Stable
class LocationPermissionController(
    state: LocationPermissionState,
    private val onRequestPermission: () -> Unit,
    private val onOpenSettings: () -> Unit
) {
    var state by mutableStateOf(state)
        internal set

    fun requestPermission() = onRequestPermission()

    fun openAppSettings() = onOpenSettings()
}

private const val PREFS_NAME = "location_permission_prefs"
private const val KEY_REQUESTED_BEFORE = "location_requested_before"
private const val KEY_DENIED_PERMANENTLY = "location_denied_permanently"

@Composable
fun rememberLocationPermissionController(
    onPermissionGranted: () -> Unit = {}
): LocationPermissionController {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val prefs = remember(context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun resolvePermissionState(): LocationPermissionState {
        if (hasAnyLocationPermission(context)) {
            prefs.edit().putBoolean(KEY_DENIED_PERMANENTLY, false).apply()
            return LocationPermissionState.GRANTED
        }
        val showRationale = activity?.let {
            ActivityCompat.shouldShowRequestPermissionRationale(
                it,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) || ActivityCompat.shouldShowRequestPermissionRationale(
                it,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        } ?: false

        if (showRationale) {
            prefs.edit().putBoolean(KEY_DENIED_PERMANENTLY, false).apply()
            return LocationPermissionState.DENIED
        }
        if (prefs.getBoolean(KEY_DENIED_PERMANENTLY, false)) {
            return LocationPermissionState.PERMANENTLY_DENIED
        }
        return if (prefs.getBoolean(KEY_REQUESTED_BEFORE, false)) {
            // Covers "Only this time" expiration when user returns to the screen later.
            LocationPermissionState.DENIED
        } else {
            LocationPermissionState.NOT_REQUESTED
        }
    }

    var controllerRef by remember { mutableStateOf<LocationPermissionController?>(null) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        prefs.edit().putBoolean(KEY_REQUESTED_BEFORE, true).apply()
        val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            hasAnyLocationPermission(context)

        if (granted) {
            prefs.edit().putBoolean(KEY_DENIED_PERMANENTLY, false).apply()
            controllerRef?.state = LocationPermissionState.GRANTED
            onPermissionGranted()
        } else {
            val showRationale = activity?.let {
                ActivityCompat.shouldShowRequestPermissionRationale(
                    it,
                    Manifest.permission.ACCESS_FINE_LOCATION
                ) || ActivityCompat.shouldShowRequestPermissionRationale(
                    it,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            } ?: false

            if (showRationale) {
                prefs.edit().putBoolean(KEY_DENIED_PERMANENTLY, false).apply()
                controllerRef?.state = LocationPermissionState.DENIED
            } else {
                prefs.edit().putBoolean(KEY_DENIED_PERMANENTLY, true).apply()
                controllerRef?.state = LocationPermissionState.PERMANENTLY_DENIED
            }
        }
    }

    val controller = remember {
        LocationPermissionController(
            state = resolvePermissionState(),
            onRequestPermission = {
                launcher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            },
            onOpenSettings = {
                val intent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null)
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }
        )
    }
    controllerRef = controller

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val previous = controller.state
                val updated = resolvePermissionState()
                controller.state = updated
                if (previous != LocationPermissionState.GRANTED &&
                    updated == LocationPermissionState.GRANTED
                ) {
                    onPermissionGranted()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    return controller
}

private fun hasAnyLocationPermission(context: Context): Boolean {
    val fine = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_COARSE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    return fine || coarse
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
