package com.snapmap.app.ui.screens.onboarding

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.ui.graphics.vector.ImageVector
import com.snapmap.app.R
import com.snapmap.app.util.PermissionUtil

/** Satu langkah permintaan izin beserta penjelasannya (rationale). */
data class PermissionStep(
    val permissions: Array<String>,
    val icon: ImageVector,
    @param:StringRes val title: Int,
    @param:StringRes val rationale: Int,
    val isGranted: (Context) -> Boolean,
)

/**
 * Urutan izin (Bagian 6.1): Kamera → Lokasi → Activity Recognition (API 29+) → Notifikasi (API 33+).
 * Izin yang tidak ada di versi Android perangkat otomatis dilewati.
 */
fun permissionSteps(): List<PermissionStep> = buildList {
    add(
        PermissionStep(
            arrayOf(Manifest.permission.CAMERA),
            Icons.Filled.PhotoCamera, R.string.perm_camera_title, R.string.perm_camera_rationale,
            PermissionUtil::hasCamera,
        )
    )
    add(
        PermissionStep(
            // Android 12+ mewajibkan COARSE diminta bersama FINE
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            Icons.Filled.LocationOn, R.string.perm_location_title, R.string.perm_location_rationale,
            PermissionUtil::hasLocation,
        )
    )
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        add(
            PermissionStep(
                arrayOf(Manifest.permission.ACTIVITY_RECOGNITION),
                Icons.AutoMirrored.Filled.DirectionsWalk, R.string.perm_activity_title, R.string.perm_activity_rationale,
                PermissionUtil::hasActivityRecognition,
            )
        )
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        add(
            PermissionStep(
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                Icons.Filled.NotificationsActive, R.string.perm_notif_title, R.string.perm_notif_rationale,
                PermissionUtil::hasNotifications,
            )
        )
    }
}
