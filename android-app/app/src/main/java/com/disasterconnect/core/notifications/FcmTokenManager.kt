package com.disasterconnect.core.notifications

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import com.disasterconnect.data.remote.api.DisasterConnectApi
import com.disasterconnect.data.remote.dto.DeviceTokenRequestDto
import com.disasterconnect.data.security.TokenStore
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.tasks.await

@Singleton
class FcmTokenManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: DisasterConnectApi,
    private val tokenStore: TokenStore
) {
    suspend fun syncCurrentToken() {
        if (tokenStore.getAccessToken().isNullOrBlank()) return
        runCatching {
            if (FirebaseApp.getApps(context).isEmpty()) return
            val token = FirebaseMessaging.getInstance().token.await()
            if (token.isNotBlank()) {
                registerToken(token)
            }
        }
    }

    suspend fun registerToken(fcmToken: String) {
        if (fcmToken.isBlank() || tokenStore.getAccessToken().isNullOrBlank()) return
        runCatching {
            api.registerDeviceToken(
                DeviceTokenRequestDto(
                    fcmToken = fcmToken,
                    platform = "android",
                    deviceId = resolveDeviceId()
                )
            )
        }
    }

    @SuppressLint("HardwareIds")
    private fun resolveDeviceId(): String? =
        runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
                ?.takeIf { it.isNotBlank() }
        }.getOrNull()
}
