package com.snapmap.app.ui.components.map

import android.content.Context
import android.view.MotionEvent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.TilesOverlay

/** Pusat Kota Surabaya (posisi awal peta, Bagian 6.2). */
val SURABAYA_CENTER = GeoPoint(-7.2575, 112.7521)
const val DEFAULT_ZOOM = 13.0

/** Membuat MapView osmdroid standar SnapMap (tile OpenStreetMap, gestur multitouch, tanpa tombol zoom). */
fun createMapView(context: Context, interactive: Boolean = true): MapView = MapView(context).apply {
    setTileSource(TileSourceFactory.MAPNIK)
    setMultiTouchControls(interactive)
    zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
    isTilesScaledToDpi = true
    minZoomLevel = 4.0
    maxZoomLevel = 19.5
    isVerticalMapRepetitionEnabled = false
    controller.setZoom(DEFAULT_ZOOM)
    controller.setCenter(SURABAYA_CENTER)
    if (!interactive) {
        // Mini-map: abaikan semua sentuhan
        setOnTouchListener { _, _: MotionEvent -> true }
    }
}

/**
 * MapView yang mengikuti lifecycle layar (onResume/onPause) dan ikut tema gelap:
 * di mode gelap warna tile dibalik (invert) agar peta tidak menyilaukan.
 */
@Composable
fun rememberMapView(interactive: Boolean = true): MapView {
    val context = LocalContext.current
    val mapView = remember { createMapView(context, interactive) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    DisposableEffect(lifecycle, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    LaunchedEffect(isDark) {
        mapView.overlayManager.tilesOverlay.setColorFilter(if (isDark) TilesOverlay.INVERT_COLORS else null)
        mapView.invalidate()
    }
    return mapView
}
