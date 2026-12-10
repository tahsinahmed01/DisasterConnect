package com.disasterconnect.core.network

import com.disasterconnect.data.remote.DynamicBaseUrlInterceptor
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerConfigAndInterceptorTest {

    @Test
    fun `detects emulator build properties accurately`() {
        assertTrue(
            ServerConfig.isEmulatorDevice(
                fingerprint = "google/sdk_gphone64_x86_64/emu64xa:14/UE1A.230829.036/112233:userdebug/dev-keys",
                model = "sdk_gphone64_x86_64",
                product = "sdk_gphone64_x86_64",
                manufacturer = "Google",
                brand = "google",
                device = "emu64xa",
                hardware = "ranchu"
            )
        )
    }

    @Test
    fun `detects physical Samsung A52s device as non-emulator`() {
        assertFalse(
            ServerConfig.isEmulatorDevice(
                fingerprint = "samsung/a52sxqeea/a52sxq:14/UP1A.231005.007/A528BXXS8GXC1:user/release-keys",
                model = "SM-A528B",
                product = "a52sxqeea",
                manufacturer = "samsung",
                brand = "samsung",
                device = "a52sxq",
                hardware = "qcom"
            )
        )
    }

    @Test
    fun `normalizes and validates custom base URLs`() {
        assertEquals(
            "http://192.168.1.25:3000/",
            ServerConfig.normalizeBaseUrl("http://192.168.1.25:3000")
        )
        assertEquals(
            "http://192.168.1.25:3000/",
            ServerConfig.normalizeBaseUrl("  192.168.1.25:3000  ")
        )
        assertEquals(
            "https://api.disasterconnect.app/v1/",
            ServerConfig.normalizeBaseUrl("https://api.disasterconnect.app/v1")
        )
        assertNull(ServerConfig.normalizeBaseUrl(""))
        assertNull(ServerConfig.normalizeBaseUrl("   "))
        assertNull(ServerConfig.normalizeBaseUrl("ftp://example.com"))
    }

    @Test
    fun `rewrites retrofit request URL cleanly across emulator, usb phone, wifi, and cloud prefix`() {
        val original = "http://10.0.2.2:3000/reports?status=submitted&page=1".toHttpUrl()

        assertEquals(
            "http://127.0.0.1:3000/reports?status=submitted&page=1",
            DynamicBaseUrlInterceptor.rewriteUrl(original, "http://127.0.0.1:3000/".toHttpUrl()).toString()
        )
        assertEquals(
            "http://192.168.0.105:3000/reports?status=submitted&page=1",
            DynamicBaseUrlInterceptor.rewriteUrl(original, "http://192.168.0.105:3000/".toHttpUrl()).toString()
        )
        assertEquals(
            "https://api.example.com/api/reports?status=submitted&page=1",
            DynamicBaseUrlInterceptor.rewriteUrl(original, "https://api.example.com/api/".toHttpUrl()).toString()
        )
        assertEquals(
            "https://disasterconnect-api-6jyo.onrender.com/",
            ServerConfig.DEFAULT_CLOUD_BASE_URL
        )
        assertEquals(
            "https://disasterconnect-api-6jyo.onrender.com/reports?status=submitted&page=1",
            DynamicBaseUrlInterceptor.rewriteUrl(
                original,
                ServerConfig.DEFAULT_CLOUD_BASE_URL.toHttpUrl()
            ).toString()
        )
    }
}
