package com.disasterconnect.core.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.disasterconnect.MainActivity
import com.disasterconnect.R

sealed interface NotificationDeepLink {
    data class ReportDetail(val serverId: String) : NotificationDeepLink
    data object Announcements : NotificationDeepLink
}

object NotificationHelper {
    const val CHANNEL_EMERGENCY_ALERTS = "emergency_alerts"
    const val CHANNEL_REPORT_UPDATES = "report_updates"

    const val EXTRA_NOTIFICATION_TYPE = "notification_type"
    const val EXTRA_REPORT_ID = "report_id"

    fun createNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val alertsChannel = NotificationChannel(
            CHANNEL_EMERGENCY_ALERTS,
            "Emergency Alerts & Incidents",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Critical disaster bulletins and new nearby emergency reports."
        }

        val updatesChannel = NotificationChannel(
            CHANNEL_REPORT_UPDATES,
            "Report Status Updates",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Status transitions and coordinator notes for your submitted reports."
        }

        manager.createNotificationChannel(alertsChannel)
        manager.createNotificationChannel(updatesChannel)
    }

    fun showNotification(
        context: Context,
        title: String,
        body: String,
        channelId: String,
        type: String?,
        reportId: String?
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        createNotificationChannels(context)

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_NOTIFICATION_TYPE, type)
            if (!reportId.isNullOrBlank()) {
                putExtra(EXTRA_REPORT_ID, reportId)
            }
        }

        val requestCode = ((reportId ?: type ?: title).hashCode())
        val pendingIntent = PendingIntent.getActivity(
            context,
            requestCode,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setPriority(
                if (channelId == CHANNEL_EMERGENCY_ALERTS) {
                    NotificationCompat.PRIORITY_HIGH
                } else {
                    NotificationCompat.PRIORITY_DEFAULT
                }
            )
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(context)
            .notify(System.currentTimeMillis().toInt(), notification)
    }

    fun parseDeepLink(intent: Intent?): NotificationDeepLink? {
        if (intent == null) return null
        val type = intent.getStringExtra(EXTRA_NOTIFICATION_TYPE)
            ?: intent.getStringExtra("type")
        val reportId = intent.getStringExtra(EXTRA_REPORT_ID)
            ?: intent.getStringExtra("report_id")

        if (!reportId.isNullOrBlank()) {
            return NotificationDeepLink.ReportDetail(reportId)
        }
        if (type == "announcement") {
            return NotificationDeepLink.Announcements
        }
        return null
    }
}
