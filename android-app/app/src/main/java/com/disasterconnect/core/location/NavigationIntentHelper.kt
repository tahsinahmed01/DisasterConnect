package com.disasterconnect.core.location

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import java.util.Locale

object NavigationIntentHelper {

    private const val GOOGLE_MAPS_PACKAGE = "com.google.android.apps.maps"

    fun buildGoogleMapsDirectionsUrl(latitude: Double, longitude: Double): String {
        val lat = String.format(Locale.US, "%.6f", latitude)
        val lng = String.format(Locale.US, "%.6f", longitude)
        return "https://www.google.com/maps/dir/?api=1&destination=$lat,$lng&travelmode=driving"
    }

    fun buildGoogleNavigationUri(latitude: Double, longitude: Double): String {
        val lat = String.format(Locale.US, "%.6f", latitude)
        val lng = String.format(Locale.US, "%.6f", longitude)
        return "google.navigation:q=$lat,$lng"
    }

    fun buildGeoUri(latitude: Double, longitude: Double, label: String?): String {
        val lat = String.format(Locale.US, "%.6f", latitude)
        val lng = String.format(Locale.US, "%.6f", longitude)
        val encodedLabel = Uri.encode(label?.trim()?.takeIf { it.isNotEmpty() } ?: "Destination")
        return "geo:0,0?q=$lat,$lng($encodedLabel)"
    }

    fun openDirections(
        context: Context,
        latitude: Double,
        longitude: Double,
        label: String? = null
    ) {
        val candidates = listOf(
            Intent(
                Intent.ACTION_VIEW,
                Uri.parse(buildGoogleMapsDirectionsUrl(latitude, longitude))
            ).apply {
                setPackage(GOOGLE_MAPS_PACKAGE)
            },
            Intent(
                Intent.ACTION_VIEW,
                Uri.parse(buildGoogleNavigationUri(latitude, longitude))
            ).apply {
                setPackage(GOOGLE_MAPS_PACKAGE)
            },
            Intent(
                Intent.ACTION_VIEW,
                Uri.parse(buildGoogleMapsDirectionsUrl(latitude, longitude))
            ),
            Intent(
                Intent.ACTION_VIEW,
                Uri.parse(buildGeoUri(latitude, longitude, label))
            )
        )

        for (intent in candidates) {
            if (context !is Activity) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(intent)
                return
            } catch (_: ActivityNotFoundException) {
                // Try the next navigation fallback.
            } catch (_: SecurityException) {
                // Try the next navigation fallback.
            }
        }

        Toast.makeText(
            context,
            "No maps or browser app available to open directions.",
            Toast.LENGTH_SHORT
        ).show()
    }
}
