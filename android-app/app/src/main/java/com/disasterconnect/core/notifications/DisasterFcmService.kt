package com.disasterconnect.core.notifications

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

@AndroidEntryPoint
class DisasterFcmService : FirebaseMessagingService() {

    @Inject
    lateinit var fcmTokenManager: FcmTokenManager

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        serviceScope.launch {
            fcmTokenManager.registerToken(token)
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        val type = data["type"]
        val reportId = data["report_id"]

        val title = message.notification?.title
            ?: data["title"]
            ?: when (type) {
                "announcement" -> "Emergency Announcement"
                "new_report" -> "New Emergency Report"
                else -> "Report Status Update"
            }

        val body = message.notification?.body
            ?: data["body"]
            ?: "Tap to view details in DisasterConnect."

        val channelId = when (type) {
            "announcement", "new_report" -> NotificationHelper.CHANNEL_EMERGENCY_ALERTS
            else -> NotificationHelper.CHANNEL_REPORT_UPDATES
        }

        NotificationHelper.showNotification(
            context = applicationContext,
            title = title,
            body = body,
            channelId = channelId,
            type = type,
            reportId = reportId
        )
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }
}
