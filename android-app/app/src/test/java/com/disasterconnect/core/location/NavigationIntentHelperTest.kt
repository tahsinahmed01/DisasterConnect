package com.disasterconnect.core.location

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class NavigationIntentHelperTest {

    @Test
    fun `formats google maps directions and navigation URIs in US locale`() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.FRANCE)
            assertEquals(
                "https://www.google.com/maps/dir/?api=1&destination=24.894900,91.868700&travelmode=driving",
                NavigationIntentHelper.buildGoogleMapsDirectionsUrl(24.8949, 91.8687)
            )
            assertEquals(
                "google.navigation:q=24.894900,91.868700",
                NavigationIntentHelper.buildGoogleNavigationUri(24.8949, 91.8687)
            )
        } finally {
            Locale.setDefault(previous)
        }
    }
}
