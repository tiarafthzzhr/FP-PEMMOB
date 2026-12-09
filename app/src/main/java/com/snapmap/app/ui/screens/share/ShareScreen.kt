package com.snapmap.app.ui.screens.share

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.activity.compose.BackHandler
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.snapmap.app.R
import com.snapmap.app.ui.components.doodle
import com.snapmap.app.share.RouteStyle
import com.snapmap.app.share.ShareImageStore
import com.snapmap.app.ui.components.AddPhotoButtons
import com.snapmap.app.ui.components.StaggeredItem
import com.snapmap.app.ui.components.map.rememberMapView
import com.snapmap.app.util.PermissionUtil
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import java.io.File

/** Rasio area peta di poster (lebar/tinggi), harus sama dengan PosterRenderer agar hasil capture tidak terpotong aneh. */
private const val TRIP_MAP_RATIO = 960f / 860f
private const val ENTRY_MAP_RATIO = 960f / 580f

@Composable
fun ShareScreen(
    onBack: () -> Unit,
    onOpenCamera: (tripId: Long) -> Unit,
    onOpenEditor: (photoPath: String, tripId: Long) -> Unit,
    viewModel: ShareViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val savedMsg = stringResource(R.string.share_saved)
    val failedMsg = stringResource(R.string.share_failed)
    val deniedMsg = stringResource(R.string.share_permission_denied)
    val chooserTitle = stringResource(R.string.share_send)

    // Android 8–9: simpan ke galeri butuh izin penyimpanan
    var pendingDeniedMessage by remember { mutableStateOf(false) }
    val storagePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.saveToGallery() else pendingDeniedMessage = true
    }
    LaunchedEffect(pendingDeniedMessage) {
        if (pendingDeniedMessage) { snackbar.showSnackbar(deniedMsg); pendingDeniedMessage = false }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is ShareEvent.LaunchShare -> launch(context, ShareImageStore.shareIntent(event.uri, event.text, chooserTitle))
                is ShareEvent.ShareOriginal -> shareOriginal(context, event.photoPath, chooserTitle)
                ShareEvent.Saved -> snackbar.showSnackbar(savedMsg)
                ShareEvent.Failed -> snackbar.showSnackbar(failedMsg)
                ShareEvent.NotFound -> onBack()
            }
        }
    }

    val onSave = {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            !PermissionUtil.isGranted(context, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        ) {
            storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            viewModel.saveToGallery()
        }
    }

    val handleBack = {
        when (state.step) {
            ShareStep.OPTIONS -> onBack()
            ShareStep.MAP_SETUP -> viewModel.backToOptions()
            ShareStep.PREVIEW -> viewModel.backToOptions()
        }
    }
    BackHandler(enabled = state.step != ShareStep.OPTIONS) { handleBack() }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = handleBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) }
                Text(stringResource(R.string.share_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            if (state.isLoading) {
                Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
                return@Column
            }
            AnimatedContent(
                targetState = state.step,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                modifier = Modifier.weight(1f),
                label = "shareStep",
            ) { step ->
                when (step) {
                    ShareStep.OPTIONS -> OptionsList(state, viewModel::selectFormat) {
                        val id = state.tripId ?: return@OptionsList
                        AddPhotoButtons(
                            onCamera = { onOpenCamera(id) },
                            onGalleryPhoto = { path -> onOpenEditor(path, id) },
                        )
                    }
                    ShareStep.MAP_SETUP -> MapSetup(state, viewModel::setFollowRoads, viewModel::renderWithMap)
                    ShareStep.PREVIEW -> Preview(
                        state = state,
                        onShare = viewModel::share,
                        onSave = onSave,
                        onEditMap = viewModel::backToMapSetup,
                        onChangeFormat = viewModel::backToOptions,
                    )
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp))
    }
}

// ---------------- Langkah 1: pilihan bentuk ----------------

@Composable
private fun OptionsList(state: ShareUiState, onSelect: (ShareFormat) -> Unit, addPhoto: @Composable () -> Unit) {
    val mapTitle = if (state.isTrip) R.string.share_map_trip_title else R.string.share_map_entry_title
    val mapDesc = if (state.isTrip) R.string.share_map_trip_desc else R.string.share_map_entry_desc
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            stringResource(R.string.share_subtitle, state.title),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (state.isEmptyTrip) {
            // Trip kosong: beri jalan keluar, jangan hanya kartu yang tidak bisa ditekan
            Card(
                modifier = Modifier.doodle(RoundedCornerShape(24.dp)),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.share_empty_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        stringResource(R.string.share_empty_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                    )
                    Spacer(Modifier.height(4.dp))
                    addPhoto()
                }
            }
        }
        StaggeredItem(0) {
            OptionCard(R.string.share_polaroid_title, R.string.share_polaroid_desc, enabled = state.coverPhoto != null,
                illustration = { PolaroidIllustration() }) { onSelect(ShareFormat.POLAROID) }
        }
        StaggeredItem(1) {
            OptionCard(mapTitle, mapDesc, enabled = state.canMapPoster,
                disabledNote = R.string.share_no_location,
                illustration = { RouteIllustration(isTrip = state.isTrip) }) { onSelect(ShareFormat.MAP_POSTER) }
        }
        if (!state.isTrip) {
            StaggeredItem(2) {
                OptionCard(R.string.share_original_title, R.string.share_original_desc, enabled = true,
                    illustration = { OriginalIllustration() }) { onSelect(ShareFormat.ORIGINAL) }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun OptionCard(
    titleRes: Int,
    descRes: Int,
    enabled: Boolean,
    disabledNote: Int? = null,
    illustration: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp).doodle(RoundedCornerShape(24.dp)).clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(
            Modifier.padding(16.dp).then(if (enabled) Modifier else Modifier.background(Color.Transparent)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Ilustrasi "kertas" seperti dokumen, mirip kartu laporan
            Box(
                Modifier
                    .size(width = 96.dp, height = 116.dp)
                    .shadow(4.dp, RoundedCornerShape(8.dp))
                    .background(Color.White, RoundedCornerShape(8.dp))
                    .padding(8.dp),
                contentAlignment = Alignment.Center,
            ) { illustration() }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(titleRes),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(if (!enabled && disabledNote != null) disabledNote else descRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PolaroidIllustration() {
    Box(
        Modifier
            .rotate(-6f)
            .shadow(2.dp, RoundedCornerShape(2.dp))
            .background(Color.White)
            .border(1.dp, Color(0xFFE7E5E4))
            .padding(start = 5.dp, end = 5.dp, top = 5.dp, bottom = 18.dp)
    ) {
        Box(
            Modifier
                .size(56.dp)
                .background(Brush.verticalGradient(listOf(Color(0xFFFFD6E8), Color(0xFFFF9FC9), Color(0xFFC2185B))))
        )
    }
}

@Composable
private fun RouteIllustration(isTrip: Boolean) {
    Canvas(Modifier.fillMaxSize().clip(RoundedCornerShape(6.dp))) {
        drawRect(Color(0xFFE8F0E3))
        drawRect(Color(0xFFB9E0EE), topLeft = Offset(size.width * 0.7f, 0f), size = Size(size.width * 0.3f, size.height))
        val road = Color.White
        drawLine(road, Offset(0f, size.height * 0.35f), Offset(size.width, size.height * 0.3f), 6f)
        drawLine(road, Offset(size.width * 0.3f, 0f), Offset(size.width * 0.4f, size.height), 6f)
        drawLine(road, Offset(0f, size.height * 0.75f), Offset(size.width, size.height * 0.8f), 6f)
        val pts = if (isTrip) listOf(0.15f to 0.85f, 0.38f to 0.6f, 0.4f to 0.32f, 0.65f to 0.2f) else listOf(0.5f to 0.5f)
        if (pts.size > 1) {
            val path = Path().apply {
                moveTo(pts[0].first * size.width, pts[0].second * size.height)
                pts.drop(1).forEach { lineTo(it.first * size.width, it.second * size.height) }
            }
            drawPath(path, Color(0xFF1A56C4), style = Stroke(9f, cap = StrokeCap.Round))
            drawPath(path, Color(0xFF4285F4), style = Stroke(5f, cap = StrokeCap.Round))
        }
        pts.forEachIndexed { i, (x, y) ->
            val color = when {
                pts.size == 1 -> Color(0xFFEA4335)
                i == 0 -> Color(0xFF34A853)
                i == pts.lastIndex -> Color(0xFFEA4335)
                else -> Color(0xFF4285F4)
            }
            drawCircle(Color.White, 9f, Offset(x * size.width, y * size.height))
            drawCircle(color, 7f, Offset(x * size.width, y * size.height))
        }
    }
}

@Composable
private fun OriginalIllustration() {
    Canvas(Modifier.fillMaxSize()) {
        drawRoundRect(Color(0xFFFFEDD5), cornerRadius = CornerRadius(10f))
        val mountain = Path().apply {
            moveTo(size.width * 0.1f, size.height * 0.8f)
            lineTo(size.width * 0.4f, size.height * 0.4f)
            lineTo(size.width * 0.6f, size.height * 0.65f)
            lineTo(size.width * 0.75f, size.height * 0.5f)
            lineTo(size.width * 0.9f, size.height * 0.8f)
            close()
        }
        drawPath(mountain, Color(0xFFFF3D8B))
        drawCircle(Color(0xFFFDBA74), size.minDimension * 0.1f, Offset(size.width * 0.72f, size.height * 0.25f))
    }
}

// ---------------- Langkah 2: atur peta ----------------

@Composable
private fun MapSetup(state: ShareUiState, onFollowRoads: (Boolean) -> Unit, onCaptured: (Bitmap) -> Unit) {
    val mapView = rememberMapView(interactive = true)
    val stops = remember(state.stops) { state.stops.map { GeoPoint(it.lat, it.lng) } }

    // Poster selalu memakai warna peta asli, walaupun aplikasi sedang mode gelap
    LaunchedEffect(Unit) {
        mapView.overlayManager.tilesOverlay.setColorFilter(null)
        if (mapView.isLayoutOccurred) RouteStyle.frame(mapView, stops)
        else mapView.addOnFirstLayoutListener { _, _, _, _, _ -> RouteStyle.frame(mapView, stops) }
    }
    LaunchedEffect(state.route, stops) {
        RouteStyle.apply(mapView, state.route.map { GeoPoint(it.lat, it.lng) }, stops)
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.share_map_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(if (state.isTrip) TRIP_MAP_RATIO else ENTRY_MAP_RATIO)
                .clip(RoundedCornerShape(24.dp))
                .border(2.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(24.dp))
        ) {
            AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())
            if (state.isRouting) LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
            Text(
                stringResource(R.string.map_osm_attribution),
                style = MaterialTheme.typography.labelSmall,
                color = Color.DarkGray,
                modifier = Modifier.align(Alignment.BottomStart).background(Color.White.copy(alpha = 0.8f)).padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        if (state.isTrip && state.stops.size >= 2) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.share_follow_roads), style = MaterialTheme.typography.titleSmall)
                    Text(
                        stringResource(if (state.routeFallback) R.string.share_route_fallback else R.string.share_follow_roads_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.routeFallback) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = state.followRoads, onCheckedChange = onFollowRoads)
            }
        }
        Button(
            onClick = { captureMap(mapView)?.let(onCaptured) },
            enabled = !state.isRouting,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            Icon(Icons.Filled.Map, null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.share_make_poster))
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** Ambil tampilan peta (tile + rute + pin) yang sedang terlihat sebagai bitmap. */
private fun captureMap(mapView: MapView): Bitmap? {
    if (mapView.width == 0 || mapView.height == 0) return null
    return runCatching {
        Bitmap.createBitmap(mapView.width, mapView.height, Bitmap.Config.ARGB_8888).also {
            mapView.draw(android.graphics.Canvas(it))
        }
    }.getOrNull()
}

// ---------------- Langkah 3: pratinjau + bagikan / simpan ----------------

@Composable
private fun Preview(
    state: ShareUiState,
    onShare: () -> Unit,
    onSave: () -> Unit,
    onEditMap: () -> Unit,
    onChangeFormat: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        val bmp = state.result
        if (bmp == null || state.isRendering) {
            Box(Modifier.fillMaxWidth().height(420.dp), Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.share_rendering), style = MaterialTheme.typography.bodyMedium)
                }
            }
        } else {
            Image(
                bitmap = remember(bmp) { bmp.asImageBitmap() },
                contentDescription = state.title,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .aspectRatio(bmp.width.toFloat() / bmp.height)
                    .shadow(12.dp, RoundedCornerShape(12.dp))
                    .clip(RoundedCornerShape(12.dp)),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                Button(onClick = onShare, modifier = Modifier.weight(1f).height(52.dp)) {
                    Icon(Icons.Filled.Share, null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.share_send))
                }
                FilledTonalButton(onClick = onSave, enabled = !state.isSaving, modifier = Modifier.weight(1f).height(52.dp)) {
                    if (state.isSaving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Filled.Download, null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.share_save))
                }
            }
            Row(horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
                if (state.format == ShareFormat.MAP_POSTER) {
                    TextButton(onClick = onEditMap) { Text(stringResource(R.string.share_edit_map)) }
                }
                TextButton(onClick = onChangeFormat) { Text(stringResource(R.string.share_change_format)) }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

private fun launch(context: Context, intent: Intent) {
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // Tidak ada aplikasi penerima; abaikan tanpa crash
    }
}

/** Bagikan file foto asli lewat FileProvider (tanpa membuka path internal). */
private fun shareOriginal(context: Context, photoPath: String, chooserTitle: String) {
    val file = File(photoPath)
    if (!file.exists()) return
    val uri = runCatching { FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file) }.getOrNull() ?: return
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/jpeg"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    launch(context, Intent.createChooser(send, chooserTitle))
}
