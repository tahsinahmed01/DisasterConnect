package com.disasterconnect.core.offline

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.disasterconnect.domain.model.ReportCategory
import java.util.Locale

object OfflineSmsDispatcher {

    private const val MAX_DESCRIPTION_SNIPPET = 85

    fun buildSosSmsBody(
        category: ReportCategory,
        description: String,
        clientUuid: String,
        latitude: Double,
        longitude: Double
    ): String {
        val normalizedDesc = description
            .trim()
            .replace(Regex("\\s+"), " ")
            .let { text ->
                if (text.length <= MAX_DESCRIPTION_SNIPPET) text
                else text.take(MAX_DESCRIPTION_SNIPPET - 3).trimEnd() + "..."
            }
        val shortRef = clientUuid.trim().take(8).ifEmpty { "LOCAL" }
        val coords = String.format(Locale.US, "%.5f,%.5f", latitude, longitude)
        return "[DISASTERCONNECT SOS] ${category.label.uppercase(Locale.US)} | " +
            "$normalizedDesc | Ref:$shortRef | https://maps.google.com/?q=$coords"
    }

    fun createSmsIntent(phoneNumber: String, body: String): Intent {
        val target = phoneNumber.trim()
        return Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(target)}")).apply {
            putExtra("sms_body", body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun openSmsComposer(context: Context, phoneNumber: String, body: String): Boolean {
        val intent = createSmsIntent(phoneNumber, body)
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
}
