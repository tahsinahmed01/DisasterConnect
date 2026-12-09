package com.disasterconnect

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.disasterconnect.core.network.NetworkMonitor
import com.disasterconnect.core.notifications.NotificationHelper
import com.disasterconnect.core.realtime.RealtimeSocketClient
import com.disasterconnect.data.sync.SyncScheduler
import dagger.hilt.android.HiltAndroidApp
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration as OsmConfiguration

@HiltAndroidApp
class DisasterConnectApp : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var networkMonitor: NetworkMonitor

    @Inject
    lateinit var syncScheduler: SyncScheduler

    @Inject
    lateinit var realtimeSocketClient: RealtimeSocketClient

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        initOsmdroid()
        NotificationHelper.createNotificationChannels(this)
        observeNetworkForSync()
        realtimeSocketClient.startObservingLifecycle()
    }

    private fun initOsmdroid() {
        val osmdroidConfig = OsmConfiguration.getInstance()
        osmdroidConfig.load(this, getSharedPreferences("osmdroid_prefs", MODE_PRIVATE))
        osmdroidConfig.userAgentValue = "${BuildConfig.APPLICATION_ID}/${BuildConfig.VERSION_NAME}"

        val basePath = File(cacheDir, "osmdroid").apply { mkdirs() }
        val tileCache = File(basePath, "tiles").apply { mkdirs() }
        osmdroidConfig.osmdroidBasePath = basePath
        osmdroidConfig.osmdroidTileCache = tileCache
    }

    private fun observeNetworkForSync() {
        // Trigger sync automatically on app start
        syncScheduler.enqueueSync(replaceExisting = false)

        // Trigger sync automatically whenever connectivity transitions back to online
        appScope.launch {
            networkMonitor.isOnline
                .drop(1)
                .collect { online ->
                    if (online) {
                        syncScheduler.enqueueSync(replaceExisting = true)
                    }
                }
        }
    }
}
