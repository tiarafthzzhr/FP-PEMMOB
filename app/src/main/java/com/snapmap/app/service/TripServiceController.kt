package com.snapmap.app.service

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Pintu tunggal untuk menyalakan/mematikan [TripTrackingService]. */
@Singleton
class TripServiceController @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private fun granted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    /** Service hanya berguna jika minimal izin lokasi ATAU aktivitas fisik diberikan. */
    fun canTrack(): Boolean =
        granted(Manifest.permission.ACCESS_FINE_LOCATION) ||
            granted(Manifest.permission.ACCESS_COARSE_LOCATION) ||
            (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) ||
            granted(Manifest.permission.ACTIVITY_RECOGNITION)

    fun start() {
        if (!canTrack()) return
        runCatching {
            ContextCompat.startForegroundService(context, Intent(context, TripTrackingService::class.java))
        }
    }

    fun stop() {
        context.stopService(Intent(context, TripTrackingService::class.java))
    }
}
