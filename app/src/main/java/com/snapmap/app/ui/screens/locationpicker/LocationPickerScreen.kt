package com.snapmap.app.ui.screens.locationpicker

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.snapmap.app.R
import com.snapmap.app.ui.components.map.rememberMapView
import com.snapmap.app.util.DateFormatter
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView

/**
 * Pemilih lokasi manual (untuk foto galeri tanpa GPS): geser peta, pin tetap di tengah,
 * lalu tekan "Gunakan lokasi ini".
 */
@Composable
fun LocationPickerScreen(
    initialLat: Double?,
    initialLng: Double?,
    onPicked: (lat: Double, lng: Double) -> Unit,
    onBack: () -> Unit,
) {
    val mapView = rememberMapView()
    var center by remember { mutableStateOf(mapView.mapCenter.let { GeoPoint(it.latitude, it.longitude) }) }
    var isMoving by remember { mutableStateOf(false) }

    DisposableEffect(mapView) {
        if (initialLat != null && initialLng != null) {
            mapView.controller.setZoom(17.0)
            mapView.controller.setCenter(GeoPoint(initialLat, initialLng))
            center = GeoPoint(initialLat, initialLng)
        }
        val listener = object : MapListener {
            override fun onScroll(event: ScrollEvent?): Boolean = update(mapView).let { false }
            override fun onZoom(event: ZoomEvent?): Boolean = update(mapView).let { false }
            fun update(map: MapView) {
                center = GeoPoint(map.mapCenter.latitude, map.mapCenter.longitude)
                isMoving = true
                map.removeCallbacks(settle)
                map.postDelayed(settle, 200)
            }
            val settle = Runnable { isMoving = false }
        }
        mapView.addMapListener(listener)
        onDispose { mapView.removeMapListener(listener) }
    }

    // Pin "terangkat" saat peta digeser, lalu turun saat berhenti
    val lift by animateFloatAsState(if (isMoving) -18f else 0f, spring(), label = "pinLift")

    Box(Modifier.fillMaxSize()) {
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())

        // Bayangan + pin di tengah layar
        Box(
            Modifier
                .align(Alignment.Center)
                .size(10.dp, 4.dp)
                .background(Color.Black.copy(alpha = 0.3f), CircleShape)
        )
        Icon(
            Icons.Filled.Place,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier
                .align(Alignment.Center)
                .offset(y = (-24).dp)
                .size(48.dp)
                .graphicsLayer { translationY = lift.dp.toPx() },
        )

        Row(
            Modifier
                .statusBarsPadding()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
            ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) }
            Spacer(Modifier.width(8.dp))
            Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 4.dp) {
                Text(
                    stringResource(R.string.picker_title),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }

        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 12.dp,
        ) {
            Column(
                Modifier
                    .navigationBarsPadding()
                    .padding(20.dp)
            ) {
                Text(stringResource(R.string.picker_hint), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    DateFormatter.coordinates(center.latitude, center.longitude),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = { onPicked(center.latitude, center.longitude) },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                ) {
                    Icon(Icons.Filled.Check, null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.picker_confirm))
                }
            }
        }
    }
}
