package com.snapmap.app.ui.screens.entrydetail

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Luggage
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.snapmap.app.R
import com.snapmap.app.ui.components.doodle
import com.snapmap.app.data.local.entity.PhotoEntryEntity
import com.snapmap.app.domain.model.Mood
import com.snapmap.app.ui.components.StaggeredItem
import com.snapmap.app.ui.components.map.MapPhoto
import com.snapmap.app.ui.components.map.PhotoMarkerLayer
import com.snapmap.app.ui.components.map.rememberMapView
import com.snapmap.app.ui.screens.entryeditor.labelRes
import com.snapmap.app.util.DateFormatter
import com.snapmap.app.util.DirectionUtil
import com.snapmap.app.util.ExposureUtil
import org.osmdroid.util.GeoPoint
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EntryDetailScreen(
    onBack: () -> Unit,
    onEdit: (entryId: Long) -> Unit,
    onShare: (entryId: Long) -> Unit,
    onShowOnMap: (entryId: Long) -> Unit,
    viewModel: EntryDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    var showViewer by remember { mutableStateOf(false) }
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        viewModel.events.collect {
            when (it) {
                DetailEvent.Deleted, DetailEvent.NotFound -> onBack()
            }
        }
    }

    val item = state.item
    if (item == null) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), Alignment.Center) {
            if (state.isLoading) CircularProgressIndicator()
        }
        return
    }
    val photo = item.photo

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
        ) {
            // ---- Foto besar (ketuk untuk zoom) ----
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(380.dp)
                    .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { showViewer = true }
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(context).data(File(photo.filePath)).crossfade(true).build(),
                    contentDescription = photo.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.5f), Color.Transparent)))
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RoundIconButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back), onBack)
                    Spacer(Modifier.weight(1f))
                    RoundIconButton(Icons.Filled.Share, stringResource(R.string.detail_share)) { onShare(photo.id) }
                    Spacer(Modifier.width(8.dp))
                    RoundIconButton(Icons.Filled.Edit, stringResource(R.string.detail_edit)) { onEdit(photo.id) }
                    Spacer(Modifier.width(8.dp))
                    RoundIconButton(Icons.Filled.Delete, stringResource(R.string.detail_delete)) { confirmDelete = true }
                }
                Mood.fromKey(photo.mood)?.let { mood ->
                    Text(
                        mood.emoji,
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(16.dp)
                            .background(Color.White.copy(alpha = 0.9f), RoundedCornerShape(50))
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
            }

            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                StaggeredItem(0) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            photo.title ?: photo.placeName ?: stringResource(R.string.detail_untitled),
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        Mood.fromKey(photo.mood)?.let {
                            Text(
                                stringResource(R.string.detail_mood, it.emoji, stringResource(it.labelRes())),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                        photo.note?.let {
                            Text(it, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }

                if (item.tags.isNotEmpty()) {
                    StaggeredItem(1) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item.tags.forEach { tag ->
                                SuggestionChip(
                                    onClick = {},
                                    label = { Text(if (tag.isAiGenerated) "✨ #${tag.name}" else "#${tag.name}") },
                                    shape = RoundedCornerShape(50),
                                )
                            }
                        }
                    }
                }

                StaggeredItem(2) {
                    Card(
                        modifier = Modifier.doodle(RoundedCornerShape(20.dp)),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            DetailRow(Icons.Filled.Place, MaterialTheme.colorScheme.secondary,
                                photo.placeName ?: stringResource(R.string.editor_place_unknown),
                                if (photo.latitude != null && photo.longitude != null)
                                    DateFormatter.coordinates(photo.latitude, photo.longitude)
                                else stringResource(R.string.editor_no_location))
                            DetailRow(Icons.Filled.AccessTime, MaterialTheme.colorScheme.primary,
                                DateFormatter.full(photo.takenAt), null)
                            photo.azimuthDegrees?.let { az ->
                                DetailRow(Icons.Filled.Explore, MaterialTheme.colorScheme.tertiary,
                                    stringResource(R.string.detail_direction, DirectionUtil.format(az)), null)
                            }
                            state.lightLevel?.let { level ->
                                DetailRow(Icons.Filled.LightMode, Color(0xFFF59E0B),
                                    stringResource(level.labelRes()), null)
                            }
                            state.trip?.let { trip ->
                                DetailRow(Icons.Filled.Luggage, MaterialTheme.colorScheme.primary,
                                    stringResource(R.string.detail_trip, trip.title), null)
                            }
                        }
                    }
                }

                if (photo.latitude != null && photo.longitude != null) {
                    StaggeredItem(3) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            MiniMap(photo)
                            FilledTonalButton(
                                onClick = { onShowOnMap(photo.id) },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.Filled.Map, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.detail_show_on_map))
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.detail_delete_title)) },
            text = { Text(stringResource(R.string.detail_delete_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    viewModel.delete()
                }) { Text(stringResource(R.string.detail_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }

    if (showViewer) {
        ZoomablePhotoDialog(path = photo.filePath, onDismiss = { showViewer = false })
    }
}

@Composable
private fun RoundIconButton(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = Color.Black.copy(alpha = 0.4f),
            contentColor = Color.White,
        ),
    ) { Icon(icon, contentDescription = description) }
}

@Composable
private fun DetailRow(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, title: String, subtitle: String?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(36.dp)
                .background(tint.copy(alpha = 0.12f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp)) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            subtitle?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Peta kecil non-interaktif berisi satu marker foto. */
@Composable
private fun MiniMap(photo: PhotoEntryEntity) {
    val mapView = rememberMapView(interactive = false)
    val scope = rememberCoroutineScope()
    val accent = MaterialTheme.colorScheme.secondary.toArgb()
    val cluster = MaterialTheme.colorScheme.primary.toArgb()
    val layer = remember(mapView) {
        PhotoMarkerLayer(mapView, scope, accent, cluster, clusteringEnabled = false, onPhotoClick = {})
    }
    LaunchedEffect(photo.id, photo.latitude, photo.longitude) {
        val point = GeoPoint(photo.latitude!!, photo.longitude!!)
        mapView.controller.setZoom(16.5)
        mapView.controller.setCenter(point)
        layer.submit(listOf(MapPhoto(photo.id, point.latitude, point.longitude, photo.thumbnailPath, photo.azimuthDegrees)))
    }
    AndroidView(
        factory = { mapView },
        modifier = Modifier
            .fillMaxWidth()
            .height(180.dp)
            .clip(RoundedCornerShape(20.dp)),
    )
}

/** Penampil foto layar penuh dengan pinch-to-zoom dan ketuk dua kali untuk reset. */
@Composable
private fun ZoomablePhotoDialog(path: String, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        var scale by remember { mutableFloatStateOf(1f) }
        var offset by remember { mutableStateOf(Offset.Zero) }
        val transform = rememberTransformableState { zoomChange, panChange, _ ->
            scale = (scale * zoomChange).coerceIn(1f, 5f)
            offset = if (scale == 1f) Offset.Zero else offset + panChange
        }
        val animatedScale by animateFloatAsState(scale, label = "zoom")
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = {
                        scale = if (scale > 1f) 1f else 2.5f
                        offset = Offset.Zero
                    })
                }
                .transformable(transform)
        ) {
            AsyncImage(
                model = File(path),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = animatedScale
                        scaleY = animatedScale
                        translationX = offset.x
                        translationY = offset.y
                    },
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(12.dp),
                colors = IconButtonDefaults.iconButtonColors(containerColor = Color.Black.copy(alpha = 0.5f), contentColor = Color.White),
            ) { Icon(Icons.Filled.Close, stringResource(R.string.action_close)) }
        }
    }
}

fun ExposureUtil.LightLevel.labelRes(): Int = when (this) {
    ExposureUtil.LightLevel.DIM -> R.string.light_dim
    ExposureUtil.LightLevel.NORMAL -> R.string.light_normal
    ExposureUtil.LightLevel.BRIGHT -> R.string.light_bright
}
