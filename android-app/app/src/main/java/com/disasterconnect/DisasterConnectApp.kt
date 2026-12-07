package com.disasterconnect

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import java.io.File
import org.osmdroid.config.Configuration

@HiltAndroidApp
class DisasterConnectApp : Application() {
    override fun onCreate() {
        super.onCreate()
        initOsmdroid()
    }

    private fun initOsmdroid() {
        val osmdroidConfig = Configuration.getInstance()
        osmdroidConfig.load(this, getSharedPreferences("osmdroid_prefs", MODE_PRIVATE))
        osmdroidConfig.userAgentValue = "${BuildConfig.APPLICATION_ID}/${BuildConfig.VERSION_NAME}"

        val basePath = File(cacheDir, "osmdroid").apply { mkdirs() }
        val tileCache = File(basePath, "tiles").apply { mkdirs() }
        osmdroidConfig.osmdroidBasePath = basePath
        osmdroidConfig.osmdroidTileCache = tileCache
    }
}
