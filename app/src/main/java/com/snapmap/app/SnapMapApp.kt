package com.snapmap.app

import android.app.Application
import com.snapmap.app.service.NotificationHelper
import dagger.hilt.android.HiltAndroidApp
import org.osmdroid.config.Configuration
import java.io.File

/**
 * Titik masuk aplikasi. @HiltAndroidApp membuat container dependency injection Hilt.
 * Di sini juga konfigurasi osmdroid; notification channel dibuat di NotificationHelper.
 */
@HiltAndroidApp
class SnapMapApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // osmdroid: user-agent wajib diisi sesuai kebijakan tile OpenStreetMap,
        // cache tile disimpan di folder aplikasi (tile yang pernah dilihat bisa tampil offline).
        Configuration.getInstance().apply {
            userAgentValue = BuildConfig.APPLICATION_ID
            osmdroidBasePath = File(cacheDir, "osmdroid")
            osmdroidTileCache = File(cacheDir, "osmdroid/tiles")
        }
        NotificationHelper.createChannels(this)
    }
}
