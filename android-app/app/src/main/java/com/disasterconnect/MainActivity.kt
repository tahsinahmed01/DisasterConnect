package com.disasterconnect

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.disasterconnect.ui.navigation.DisasterConnectNavHost
import com.disasterconnect.ui.theme.DisasterConnectTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DisasterConnectTheme {
                DisasterConnectNavHost()
            }
        }
    }
}
