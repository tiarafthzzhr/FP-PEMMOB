package com.snapmap.app.ui.screens.tripdetail

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Share
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.snapmap.app.R
import com.snapmap.app.ui.components.doodle
import com.snapmap.app.data.local.entity.PhotoEntryEntity
import com.snapmap.app.domain.model.Mood
import com.snapmap.app.ui.components.AddPhotoButtons
import com.snapmap.app.ui.components.StaggeredItem
import com.snapmap.app.ui.components.messageRes
import com.snapmap.app.ui.components.shimmer
import com.snapmap.app.ui.components.map.MapPhoto
import com.snapmap.app.ui.components.map.PhotoMarkerLayer
import com.snapmap.app.ui.components.map.rememberMapView
import com.snapmap.app.ui.screens.trips.ActiveBadge
import com.snapmap.app.ui.screens.trips.StartTripDialog
import com.snapmap.app.ui.theme.SnapMapTheme
import com.snapmap.app.util.DateFormatter
import kotlinx.coroutines.delay
import org.osmdroid.util.GeoPoint
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripDetailScreen(
    onBack: () -> Unit,
    onOpenEntry: (entryId: Long) -> Unit,
    onShare: (tripId: Long) -> Unit,
    onOpenCamera: (tripId: Long) -> Unit,
    onOpenEditor: (photoPath: String, tripId: Long) -> Unit,
    viewModel: TripDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showMenu by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var confirmEnd by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { onBack() }
    }

    val trip = state.trip
    if (trip == null) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), Alignment.Center) {
            if (state.isLoading) CircularProgressIndicator()
        }
        return
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // ---- Header sampul ----
        Box(
            Modifier
                .fillMaxWidth()
                .height(240.dp)
                .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
                .background(Brush.linearGradient(SnapMapTheme.extraColors.heroGradient))
        ) {
            state.coverPath?.let {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current).data(File(it)).crossfade(true).build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent, Color.Black.copy(alpha = 0.7f))))
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HeaderButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back), onBack)
                Spacer(Modifier.weight(1f))
                HeaderButton(Icons.Filled.Share, stringResource(R.string.trip_share)) { onShare(trip.id) }
                Spacer(Modifier.width(8.dp))
                Box {
                    HeaderButton(Icons.Filled.MoreVert, stringResource(R.string.trip_menu)) { showMenu = true }
                    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.trip_edit)) },
                            leadingIcon = { Icon(Icons.Filled.Edit, null) },
                            onClick = { showMenu = false; showRename = true },
                        )
                        if (state.isActive) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.trip_end)) },
                                leadingIcon = { Icon(Icons.Filled.Flag, null) },
                                onClick = { showMenu = false; confirmEnd = true },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.detail_delete), color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.error) },
                            onClick = { showMenu = false; confirmDelete = true },
                        )
                    }
                }
            }
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(20.dp)
            ) {
                if (state.isActive) {
                    ActiveBadge()
                    Spacer(Modifier.height(8.dp))
                }
                Text(trip.title, style = MaterialTheme.typography.headlineSmall, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    DateFormatter.range(trip.startTime, trip.endTime),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.85f),
                )
            }
        }

        // ---- Statistik ringkas ----
        StatsRow(state)

        PrimaryTabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.background) {
            Tab(selected = tab == 0, onClick = { tab = 0 },
                text = { Text(stringResource(R.string.trip_tab_timeline)) },
                icon = { Icon(Icons.Filled.Timeline, null) })
            Tab(selected = tab == 1, onClick = { tab = 1 },
                text = { Text(stringResource(R.string.trip_tab_map)) },
                icon = { Icon(Icons.Filled.Map, null) })
        }

        AnimatedContent(
            targetState = tab,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            modifier = Modifier.weight(1f),
            label = "tripTab",
        ) { selected ->
            if (selected == 0) {
                Timeline(
                    state, onOpenEntry, viewModel::setCover,
                    addPhoto = {
                        AddPhotoButtons(
                            onCamera = { onOpenCamera(trip.id) },
                            onGalleryPhoto = { path -> onOpenEditor(path, trip.id) },
                        )
                    },
                ) {
                    SummaryCard(it, onGenerate = viewModel::generateSummary)
                }
            } else {
                val here by viewModel.here.collectAsStateWithLifecycle()
                TripMap(state.locatedPhotos, onOpenEntry, here = if (state.isActive) here else null)
            }
        }
    }

    if (showRename) {
        StartTripDialog(
            onDismiss = { showRename = false },
            onStart = { t, d -> showRename = false; viewModel.rename(t, d) },
            initialTitle = trip.title,
            initialDescription = trip.description.orEmpty(),
            titleRes = R.string.trip_edit,
            confirmRes = R.string.editor_save,
        )
    }
    if (confirmEnd) {
        ConfirmDialog(
            title = stringResource(R.string.trip_end_title),
            body = stringResource(R.string.trip_end_body),
            confirm = stringResource(R.string.trip_end),
            onConfirm = { confirmEnd = false; viewModel.endTrip() },
            onDismiss = { confirmEnd = false },
        )
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(R.string.trip_delete_title),
            body = stringResource(R.string.trip_delete_body, trip.title),
            confirm = stringResource(R.string.detail_delete),
            destructive = true,
            onConfirm = { confirmDelete = false; viewModel.delete() },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun HeaderButton(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        colors = IconButtonDefaults.iconButtonColors(containerColor = Color.Black.copy(alpha = 0.4f), contentColor = Color.White),
    ) { Icon(icon, description) }
}

@Composable
private fun StatsRow(state: TripDetailUiState) {
    val trip = state.trip ?: return
    // Durasi trip aktif diperbarui tiap menit
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state.isActive) {
        while (state.isActive) {
            now = System.currentTimeMillis()
            delay(30_000)
        }
    }
    val duration = (trip.endTime ?: now) - trip.startTime
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        StatItem(Icons.Filled.PhotoLibrary, state.photos.size.toString(), stringResource(R.string.trip_stat_photos))
        StatItem(Icons.AutoMirrored.Filled.DirectionsWalk, trip.totalSteps.toString(), stringResource(R.string.trip_stat_steps))
        StatItem(Icons.Filled.Straighten, DateFormatter.km(trip.totalSteps), stringResource(R.string.trip_stat_distance))
        StatItem(Icons.Filled.Schedule, DateFormatter.duration(duration), stringResource(R.string.trip_stat_duration))
    }
}

@Composable
private fun StatItem(icon: androidx.compose.ui.graphics.vector.ImageVector, value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.titleMedium)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Timeline(
    state: TripDetailUiState,
    onOpenEntry: (Long) -> Unit,
    onSetCover: (Long) -> Unit,
    addPhoto: @Composable () -> Unit,
    summaryCard: @Composable (TripDetailUiState) -> Unit,
) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
    ) {
        item(key = "add_photo") {
            Column(Modifier.padding(bottom = 12.dp)) {
                Text(
                    stringResource(R.string.trip_add_photo),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
                addPhoto()
            }
        }
        item(key = "summary") {
            Box(Modifier.padding(bottom = 12.dp)) { summaryCard(state) }
        }
        tripDescription(state)
        if (state.photos.isEmpty()) {
            item(key = "empty") {
                Text(
                    stringResource(R.string.trip_no_photos),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            }
        }
        var offset = 0
        state.days.forEach { day ->
            val dayOffset = offset
            offset += day.photos.size
            item(key = "day_${day.dayStart}") {
                Text(
                    day.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
                )
            }
            itemsIndexed(day.photos, key = { _, p -> p.id }) { i, photo ->
                StaggeredItem((dayOffset + i) % 8) {
                    TimelineRow(
                        photo = photo,
                        isCover = photo.id == state.trip?.coverPhotoId,
                        isLast = photo == day.photos.last(),
                        onClick = { onOpenEntry(photo.id) },
                        onSetCover = { onSetCover(photo.id) },
                    )
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.tripDescription(state: TripDetailUiState) {
    val desc = state.trip?.description ?: return
    item(key = "desc") {
        Text(desc, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 8.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TimelineRow(
    photo: PhotoEntryEntity,
    isCover: Boolean,
    isLast: Boolean,
    onClick: () -> Unit,
    onSetCover: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().height(96.dp)) {
        // Garis & titik timeline
        Box(Modifier.width(28.dp).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
            if (!isLast) {
                Box(
                    Modifier
                        .padding(top = 16.dp)
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                )
            }
            Box(
                Modifier
                    .padding(top = 10.dp)
                    .size(12.dp)
                    .background(MaterialTheme.colorScheme.secondary, CircleShape)
            )
        }
        Box(Modifier.weight(1f)) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp, end = 4.dp)
                    .doodle(RoundedCornerShape(18.dp))
                    .clip(RoundedCornerShape(18.dp))
                    .combinedClickable(
                        onClick = onClick,
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            menu = true
                        },
                    ),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            ) {
                Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current).data(File(photo.thumbnailPath)).crossfade(true).build(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(68.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            DateFormatter.time(photo.takenAt) + (Mood.fromKey(photo.mood)?.let { "  ${it.emoji}" } ?: ""),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            photo.title ?: photo.placeName ?: stringResource(R.string.detail_untitled),
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        photo.placeName?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (isCover) Icon(Icons.Filled.Image, stringResource(R.string.trip_cover), tint = MaterialTheme.colorScheme.secondary)
                }
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.trip_set_cover)) },
                    leadingIcon = { Icon(Icons.Filled.Image, null) },
                    onClick = { menu = false; onSetCover() },
                )
            }
        }
    }
}

/** Peta trip: semua foto berlokasi + polyline rute sesuai urutan waktu. */
@Composable
private fun TripMap(photos: List<PhotoEntryEntity>, onOpenEntry: (Long) -> Unit, here: GeoPoint? = null) {
    val mapView = rememberMapView()
    val scope = rememberCoroutineScope()
    val accent = MaterialTheme.colorScheme.secondary.toArgb()
    val cluster = MaterialTheme.colorScheme.primary.toArgb()
    val layer = remember(mapView) {
        PhotoMarkerLayer(mapView, scope, accent, cluster, clusteringEnabled = false, onPhotoClick = onOpenEntry)
    }
    // Trip aktif tanpa foto berlokasi: tampilkan titik posisi sekarang agar peta tidak kosong
    val showHere = photos.isEmpty() && here != null
    LaunchedEffect(photos, here) {
        layer.submit(photos.map { MapPhoto(it.id, it.latitude!!, it.longitude!!, it.thumbnailPath, it.azimuthDegrees) })
        layer.setRoute(photos.map { GeoPoint(it.latitude!!, it.longitude!!) })
        if (showHere) {
            layer.setUserLocation(here, accent)
            mapView.controller.setZoom(17.0)
            mapView.controller.setCenter(here)
        } else {
            layer.setUserLocation(null, accent)
            layer.zoomToAll(animated = false)
        }
    }
    // clipToBounds: MapView jangan menggambar di atas statistik & tab
    Box(Modifier.fillMaxSize().clipToBounds()) {
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize().clipToBounds())
        if (photos.isEmpty()) {
            Text(
                stringResource(if (showHere) R.string.trip_map_here else R.string.trip_no_located_photos),
                style = if (showHere) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
                modifier = Modifier
                    .align(if (showHere) Alignment.TopCenter else Alignment.Center)
                    .padding(12.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }
        Text(
            stringResource(R.string.map_osm_attribution),
            style = MaterialTheme.typography.labelSmall,
            color = Color.DarkGray,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .navigationBarsPadding()
                .padding(4.dp)
                .background(Color.White.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
                .padding(horizontal = 4.dp),
        )
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    body: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirm, color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Kartu cerita perjalanan dari Gemini: tombol buat/ulang, shimmer saat proses, dan pesan error. */
@Composable
private fun SummaryCard(state: TripDetailUiState, onGenerate: () -> Unit) {
    val trip = state.trip ?: return
    if (state.photos.isEmpty()) return
    val summary = trip.aiSummary
    Card(
        modifier = Modifier.doodle(RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.trip_ai_summary), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                if (!state.summary.isGenerating) {
                    TextButton(onClick = onGenerate) {
                        Text(stringResource(if (summary == null) R.string.trip_ai_generate else R.string.trip_ai_regenerate))
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            when {
                state.summary.isGenerating -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(3) { i ->
                        Box(
                            Modifier
                                .fillMaxWidth(if (i == 2) 0.6f else 1f)
                                .height(14.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .shimmer()
                        )
                    }
                }
                summary != null -> Text(summary, style = MaterialTheme.typography.bodyMedium)
                else -> Text(
                    stringResource(R.string.trip_ai_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                )
            }
            state.summary.error?.let { error ->
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(error.messageRes()),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
