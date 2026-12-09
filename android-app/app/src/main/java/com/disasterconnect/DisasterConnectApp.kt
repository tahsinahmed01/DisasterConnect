package com.disasterconnect

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.request.crossfade
import com.disasterconnect.core.network.NetworkMonitor
import com.disasterconnect.core.network.ServerConfig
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
import okio.Path.Companion.toOkioPath
import org.osmdroid.config.Configuration as OsmConfiguration

@HiltAndroidApp
class DisasterConnectApp : Application(), Configuration.Provider, SingletonImageLoader.Factory {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var networkMonitor: NetworkMonitor

    @Inject
    lateinit var syncScheduler: SyncScheduler

    @Inject
    lateinit var realtimeSocketClient: RealtimeSocketClient

    @Inject
    lateinit var serverConfig: ServerConfig

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        serverConfig.getBaseUrl()
        NotificationHelper.createNotificationChannels(this)
        observeNetworkForSync()
        realtimeSocketClient.startObservingLifecycle()
        appScope.launch(Dispatchers.IO) {
            initOsmdroid()
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        return ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(context.cacheDir, "coil_image_cache").toOkioPath())
                    .maxSizeBytes(50L * 1024 * 1024)
                    .build()
            }
            .crossfade(true)
            .build()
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
