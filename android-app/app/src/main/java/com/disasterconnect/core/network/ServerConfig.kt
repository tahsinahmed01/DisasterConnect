package com.disasterconnect.core.network

import android.content.Context
import android.os.Build
import com.disasterconnect.BuildConfig
import com.disasterconnect.domain.ServerEndpointConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

@Singleton
class ServerConfig @Inject constructor(
    @ApplicationContext context: Context
) : ServerEndpointConfig {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override val isEmulator: Boolean = isEmulatorDevice(
        fingerprint = Build.FINGERPRINT.orEmpty(),
        model = Build.MODEL.orEmpty(),
        product = Build.PRODUCT.orEmpty(),
        manufacturer = Build.MANUFACTURER.orEmpty(),
        brand = Build.BRAND.orEmpty(),
        device = Build.DEVICE.orEmpty(),
        hardware = Build.HARDWARE.orEmpty()
    )

    private val _activeBaseUrl = MutableStateFlow(computeBaseUrl())
    val activeBaseUrl: StateFlow<String> = _activeBaseUrl.asStateFlow()

    init {
        activeBaseUrlSnapshot = _activeBaseUrl.value
    }

    fun getDefaultBaseUrl(): String = DEFAULT_CLOUD_BASE_URL

    override fun getCustomBaseUrl(): String? =
        prefs.getString(KEY_CUSTOM_BASE_URL, null)
            ?.let(::normalizeBaseUrl)

    override fun getBaseUrl(): String = _activeBaseUrl.value

    override fun setCustomBaseUrl(rawUrl: String): Result<String> {
        val normalized = normalizeBaseUrl(rawUrl)
            ?: return Result.failure(
                IllegalArgumentException(
                    "Enter a valid http:// or https:// URL (e.g. http://192.168.1.10:3000/)"
                )
            )
        prefs.edit().putString(KEY_CUSTOM_BASE_URL, normalized).apply()
        _activeBaseUrl.value = normalized
        activeBaseUrlSnapshot = normalized
        return Result.success(normalized)
    }

    override fun clearCustomBaseUrl() {
        prefs.edit().remove(KEY_CUSTOM_BASE_URL).apply()
        val fallback = getDefaultBaseUrl()
        _activeBaseUrl.value = fallback
        activeBaseUrlSnapshot = fallback
    }

    override fun getEmergencySmsNumber(): String =
        prefs.getString(KEY_EMERGENCY_SMS_NUMBER, null)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: DEFAULT_EMERGENCY_SMS_NUMBER

    override fun setEmergencySmsNumber(phoneNumber: String) {
        val cleaned = phoneNumber.trim()
        if (cleaned.isEmpty()) {
            prefs.edit().remove(KEY_EMERGENCY_SMS_NUMBER).apply()
        } else {
            prefs.edit().putString(KEY_EMERGENCY_SMS_NUMBER, cleaned).apply()
        }
    }

    private fun computeBaseUrl(): String = getCustomBaseUrl() ?: getDefaultBaseUrl()

    companion object {
        private const val PREFS_NAME = "server_config_prefs"
        private const val KEY_CUSTOM_BASE_URL = "custom_base_url"
        private const val KEY_EMERGENCY_SMS_NUMBER = "emergency_sms_number"

        const val DEFAULT_CLOUD_BASE_URL = "https://disasterconnect-api-6jyo.onrender.com/"
        const val EMULATOR_BASE_URL = "http://10.0.2.2:3000/"
        const val USB_PHONE_BASE_URL = "http://127.0.0.1:3000/"
        const val DEFAULT_EMERGENCY_SMS_NUMBER = "+8801700000001"

        @Volatile
        private var activeBaseUrlSnapshot: String = DEFAULT_CLOUD_BASE_URL

        fun currentBaseUrl(): String = activeBaseUrlSnapshot

        fun isEmulatorDevice(
            fingerprint: String,
            model: String,
            product: String,
            manufacturer: String,
            brand: String,
            device: String,
            hardware: String
        ): Boolean {
            return fingerprint.startsWith("generic", ignoreCase = true) ||
                fingerprint.startsWith("unknown", ignoreCase = true) ||
                fingerprint.contains("emulator", ignoreCase = true) ||
                fingerprint.contains("sdk_gphone", ignoreCase = true) ||
                model.contains("google_sdk", ignoreCase = true) ||
                model.contains("emulator", ignoreCase = true) ||
                model.contains("android sdk built for x86", ignoreCase = true) ||
                manufacturer.contains("genymotion", ignoreCase = true) ||
                product.contains("sdk", ignoreCase = true) ||
                product.contains("emulator", ignoreCase = true) ||
                product.contains("simulator", ignoreCase = true) ||
                product.contains("vbox86p", ignoreCase = true) ||
                (brand.startsWith("generic", ignoreCase = true) &&
                    device.startsWith("generic", ignoreCase = true)) ||
                hardware.contains("goldfish", ignoreCase = true) ||
                hardware.contains("ranchu", ignoreCase = true)
        }

        fun normalizeBaseUrl(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null
            val candidate = if (trimmed.contains("://")) trimmed else "http://$trimmed"
            val parsed = candidate.toHttpUrlOrNull() ?: return null
            if ((parsed.scheme != "http" && parsed.scheme != "https") || parsed.host.isBlank()) {
                return null
            }
            val urlString = parsed.newBuilder()
                .query(null)
                .fragment(null)
                .build()
                .toString()
            return if (urlString.endsWith("/")) urlString else "$urlString/"
        }
    }
}
