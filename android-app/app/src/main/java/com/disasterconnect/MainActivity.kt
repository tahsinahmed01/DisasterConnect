package com.disasterconnect

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.disasterconnect.core.notifications.NotificationDeepLink
import com.disasterconnect.core.notifications.NotificationHelper
import com.disasterconnect.ui.navigation.DisasterConnectNavHost
import com.disasterconnect.ui.theme.DisasterConnectTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val pendingDeepLink = MutableStateFlow<NotificationDeepLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingDeepLink.value = NotificationHelper.parseDeepLink(intent)

        setContent {
            val deepLink = pendingDeepLink.collectAsStateWithLifecycle().value
            DisasterConnectTheme {
                DisasterConnectNavHost(
                    pendingDeepLink = deepLink,
                    onDeepLinkConsumed = { pendingDeepLink.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        NotificationHelper.parseDeepLink(intent)?.let {
            pendingDeepLink.value = it
        }
    }
}
