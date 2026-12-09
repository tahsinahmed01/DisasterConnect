package com.disasterconnect.core.offline

import android.os.Build
import com.disasterconnect.domain.model.ReportCategory
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineDispatchTest {

    @Test
    fun `buildSosSmsBody produces compact formatted SOS with Google Maps coordinates`() {
        val sms = OfflineSmsDispatcher.buildSosSmsBody(
            category = ReportCategory.MEDICAL,
            description = "Critical injury near Sylhet Zindabazar clock tower with blocked ambulance route and power outage",
            clientUuid = "12345678-aaaa-bbbb-cccc-000000000001",
            latitude = 24.89491,
            longitude = 91.86872
        )

        assertTrue(sms.startsWith("[DISASTERCONNECT SOS] MEDICAL"))
        assertTrue(sms.contains("Ref:12345678"))
        assertTrue(sms.contains("https://maps.google.com/?q=24.89491,91.86872"))
        assertTrue("Expected compact SOS body <= 240 chars, was ${sms.length}", sms.length <= 240)
    }

    @Test
    fun `requiredPermissions returns OS-version-appropriate Bluetooth and Nearby permissions`() {
        val android10Perms = NearbySosManager.requiredPermissions(Build.VERSION_CODES.Q)
        assertEquals(listOf(android.Manifest.permission.ACCESS_FINE_LOCATION), android10Perms)

        val android12Perms = NearbySosManager.requiredPermissions(Build.VERSION_CODES.S)
        assertTrue(android12Perms.contains(android.Manifest.permission.BLUETOOTH_ADVERTISE))
        assertTrue(android12Perms.contains(android.Manifest.permission.BLUETOOTH_SCAN))
        assertTrue(!android12Perms.contains(android.Manifest.permission.NEARBY_WIFI_DEVICES))

        val android13Perms = NearbySosManager.requiredPermissions(Build.VERSION_CODES.TIRAMISU)
        assertTrue(android13Perms.contains(android.Manifest.permission.NEARBY_WIFI_DEVICES))
        assertTrue(android13Perms.contains(android.Manifest.permission.BLUETOOTH_CONNECT))
    }

    @Test
    fun `OfflineSosPayload serializes and deserializes cleanly`() {
        val json = Json { ignoreUnknownKeys = true }
        val payload = OfflineSosPayload(
            clientUuid = "6f1c2d3e-4b5a-4c6d-8e7f-90a1b2c3d4e5",
            category = "flood",
            description = "Flood water inside ground floor",
            latitude = 24.901,
            longitude = 91.872,
            createdAt = "2026-12-10T00:00:00Z"
        )
        val encoded = json.encodeToString(payload)
        val decoded = json.decodeFromString<OfflineSosPayload>(encoded)
        assertEquals(payload, decoded)
    }
}
