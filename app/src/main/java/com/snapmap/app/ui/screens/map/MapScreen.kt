package com.snapmap.app.ui.screens.map

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Luggage
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.snapmap.app.R
import com.snapmap.app.data.local.relation.PhotoWithTags
import com.snapmap.app.ui.components.map.MapPhoto
import com.snapmap.app.ui.components.map.PhotoMarkerLayer
import com.snapmap.app.ui.components.map.rememberMapView
import com.snapmap.app.ui.components.pressScale
import com.snapmap.app.ui.components.doodle
import com.snapmap.app.ui.components.SnappyBubble
import com.snapmap.app.ui.theme.Lilac
import com.snapmap.app.ui.theme.HotPink
import com.snapmap.app.ui.theme.SoftPink
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import com.snapmap.app.ui.screens.tripdetail.ConfirmDialog
import com.snapmap.app.util.DateFormatter
import kotlinx.coroutines.flow.StateFlow
import org.osmdroid.util.GeoPoint
import java.io.File

/**
 * Layar Peta (Bagian 6.2): peta OpenStreetMap dengan marker thumbnail + kerucut arah,
 * clustering, filter trip/tag, tombol lokasi saya, impor galeri, dan kamera.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(
    savedPlaceFlow: StateFlow<String?>,
    onSavedMessageShown: () -> Unit,
    focusEntryFlow: StateFlow<Long?>,
    onFocusConsumed: () -> Unit,
    onOpenCamera: () -> Unit,
    onOpenEditor: (photoPath: String) -> Unit,
    onOpenDetail: (entryId: Long) -> Unit,
    onOpenTrip: (tripId: Long) -> Unit,
    viewModel: MapViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val savedPlace by savedPlaceFlow.collectAsStateWithLifecycle()
    val focusEntry by focusEntryFlow.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val savedWithPlace = stringResource(R.string.map_saved_with_place, savedPlace ?: "")
    val savedPlain = stringResource(R.string.map_saved)
    val msgImportFailed = stringResource(R.string.map_import_failed)
    val msgNoLocation = stringResource(R.string.map_location_unavailable)

    val mapView = rememberMapView()
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val accent = MaterialTheme.colorScheme.secondary.toArgb()
    val clusterColor = MaterialTheme.colorScheme.primary.toArgb()
    val userColor = Color(0xFF2563EB).toArgb()
    val layer = remember(mapView) {
        PhotoMarkerLayer(
            mapView = mapView,
            scope = scope,
            accentColor = accent,
            clusterColor = clusterColor,
            onPhotoClick = viewModel::select,
            onMapTap = { viewModel.select(null) },
            onMapLongPress = { p ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.findFacing(p.latitude, p.longitude)
            },
        )
    }

    // Shake to snap: hanya saat layar Peta benar-benar tampil (RESUMED)
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.shakeEvents.collect {
                vibrate(context)
                onOpenCamera()
            }
        }
    }

    val pickMedia = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.importFromGallery(uri)
    }

    var confirmEndTrip by remember { mutableStateOf(false) }

    // Zoom ke semua foto hanya sekali saat data pertama kali tersedia
    var didInitialZoom by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state.photos) {
        layer.submit(state.photos.mapNotNull { it.toMapPhoto() }, viewModel.cameraFov)
        if (!didInitialZoom && state.photos.isNotEmpty() && focusEntry == null) {
            didInitialZoom = true
            layer.zoomToAll()
        }
    }
    LaunchedEffect(state.selectedId) { layer.setSelected(state.selectedId) }
    LaunchedEffect(state.userLocation) {
        layer.setUserLocation(state.userLocation?.let { GeoPoint(it.latitude, it.longitude) }, userColor)
    }
    LaunchedEffect(state.filter) {
        // Saat filter berganti, sesuaikan zoom ke foto hasil filter
        if (didInitialZoom) layer.zoomToAll()
    }

    // "Buka di peta" dari Detail Entri
    LaunchedEffect(focusEntry, state.isLoading) {
        val id = focusEntry ?: return@LaunchedEffect
        if (state.isLoading) return@LaunchedEffect
        viewModel.focus(id)
        state.photos.firstOrNull { it.photo.id == id }?.photo?.let { p ->
            mapView.controller.animateTo(GeoPoint(p.latitude!!, p.longitude!!), 17.5, 700L)
        }
        didInitialZoom = true
        onFocusConsumed()
    }

    LaunchedEffect(savedPlace) {
        val place = savedPlace ?: return@LaunchedEffect
        onSavedMessageShown()
        snackbarHostState.showSnackbar(if (place.isNotBlank()) savedWithPlace else savedPlain)
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is MapEvent.OpenEditor -> onOpenEditor(event.photoPath)
                MapEvent.ImportFailed -> snackbarHostState.showSnackbar(msgImportFailed)
                MapEvent.LocationUnavailable -> snackbarHostState.showSnackbar(msgNoLocation)
                is MapEvent.CenterOn -> mapView.controller.animateTo(
                    GeoPoint(event.fix.latitude, event.fix.longitude), 17.0, 700L,
                )
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())

        // Scrim tipis di atas agar ikon status bar terbaca
        Box(
            Modifier
                .fillMaxWidth()
                .height(110.dp)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.28f), Color.Transparent)))
        )

        Column(
            Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterBar(state = state, onFilter = viewModel::setFilter)
            AnimatedVisibility(
                visible = state.activeTrip != null,
                enter = fadeIn() + slideInVertically { -it },
                exit = fadeOut() + slideOutVertically { -it },
            ) {
                state.activeTrip?.let { trip ->
                    ActiveTripBanner(
                        trip = trip,
                        photoCount = state.activeTripPhotoCount,
                        onClick = { onOpenTrip(trip.id) },
                        onEnd = { confirmEndTrip = true },
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }
        }

        // Maskot Snappy + balon kata (sama dengan web); saat kosong berisi petunjuk mulai
        val tips = listOf(
            "Ketuk pin foto atau geser petanya ya 💕",
            "Goyang HP buat buka kamera cepat 📳",
            "Kumpulin semua stempel Paspor Surabaya! 🏅",
            "Tekan lama di peta: cari foto yang menghadap titik itu 🔦",
            "Bagikan trip jadi poster rute ala Google Maps 🗺️",
        )
        var tipIdx by rememberSaveable { mutableStateOf(-1) }
        val mascotMsg = when {
            tipIdx >= 0 -> tips[tipIdx % tips.size]
            !state.isLoading && state.totalPhotoCount == 0 -> stringResource(R.string.map_hint)
            else -> "Haii! Ada ${state.totalPhotoCount} momen di petamu. Ketuk pin fotonya ya 💕"
        }
        SnappyBubble(
            message = mascotMsg,
            onTap = { tipIdx++ },
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 8.dp, end = 84.dp, bottom = 22.dp),
        )

        // FAB: lokasi saya, galeri, kamera
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Gaya kartun doodle (sama dengan web): kotak putih bergaris tinta, kamera besar lilac
            DoodleFab("🖼️", stringResource(R.string.fab_gallery), busy = state.isImporting) {
                pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            DoodleFab("🎯", stringResource(R.string.map_my_location), onClick = viewModel::locateMe)
            DoodleFab("📷", stringResource(R.string.fab_camera), big = true, onClick = onOpenCamera)
        }

        // Attribution OSM (wajib menurut lisensi tile OpenStreetMap)
        Text(
            stringResource(R.string.map_osm_attribution),
            style = MaterialTheme.typography.labelSmall,
            color = Color.DarkGray,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(4.dp)
                .background(Color.White.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
                .padding(horizontal = 4.dp),
        )

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 88.dp),
        )
    }

    if (confirmEndTrip) {
        ConfirmDialog(
            title = stringResource(R.string.trip_end_title),
            body = stringResource(R.string.trip_end_body),
            confirm = stringResource(R.string.trip_end),
            onConfirm = { confirmEndTrip = false; viewModel.endActiveTrip() },
            onDismiss = { confirmEndTrip = false },
        )
    }

    // Hasil "foto yang menghadap titik ini"
    state.facingQuery?.let { query ->
        ModalBottomSheet(onDismissRequest = viewModel::clearFacing) {
            FacingSheet(query = query, onOpen = { id ->
                viewModel.clearFacing()
                onOpenDetail(id)
            })
        }
    }

    // Bottom sheet pratinjau saat marker diketuk
    val selected = state.selected
    if (selected != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { viewModel.select(null) },
            sheetState = sheetState,
        ) {
            PhotoPreviewSheet(
                item = selected,
                tripTitle = state.trips.firstOrNull { it.id == selected.photo.tripId }?.title,
                onOpenDetail = {
                    viewModel.select(null)
                    onOpenDetail(selected.photo.id)
                },
            )
        }
    }
}

private fun PhotoWithTags.toMapPhoto(): MapPhoto? {
    val lat = photo.latitude ?: return null
    val lng = photo.longitude ?: return null
    return MapPhoto(photo.id, lat, lng, photo.thumbnailPath, photo.azimuthDegrees)
}

@Composable
private fun FilterBar(state: MapUiState, onFilter: (MapFilter) -> Unit, modifier: Modifier = Modifier) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "all") {
            MapFilterChip(
                selected = state.filter == MapFilter.All,
                label = stringResource(R.string.map_filter_all),
                icon = Icons.Filled.Explore,
                onClick = { onFilter(MapFilter.All) },
            )
        }
        items(state.trips, key = { "trip_${it.id}" }) { trip ->
            MapFilterChip(
                selected = (state.filter as? MapFilter.Trip)?.tripId == trip.id,
                label = trip.title,
                icon = Icons.Filled.Luggage,
                onClick = { onFilter(MapFilter.Trip(trip.id)) },
            )
        }
        items(state.tags, key = { "tag_${it.name}" }) { tag ->
            MapFilterChip(
                selected = (state.filter as? MapFilter.Tag)?.name == tag.name,
                label = "#${tag.name}",
                icon = Icons.Filled.Sell,
                onClick = { onFilter(MapFilter.Tag(tag.name)) },
            )
        }
    }
}

@Composable
private fun MapFilterChip(
    selected: Boolean,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    // Chip gaya web: pil putih bergaris tinta, terpilih = hot pink
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(50)
    Box(
        Modifier
            .padding(end = 2.dp, bottom = 3.dp)
            .pressScale(interaction, 0.92f)
            .doodle(shape, shadow = 2.dp)
            .background(if (selected) HotPink else Color.White, shape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 5.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            fontSize = 13.sp,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 200.dp),
        )
    }
}

/** Tombol peta gaya stiker: emoji di kotak bergaris tinta + bayangan tegas. */
@Composable
private fun DoodleFab(
    emoji: String,
    description: String,
    big: Boolean = false,
    busy: Boolean = false,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(if (big) 22.dp else 16.dp)
    Box(
        modifier = Modifier
            .size(if (big) 68.dp else 52.dp)
            .pressScale(interaction, 0.88f)
            .doodle(shape)
            .background(if (big) Lilac else Color.White, shape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
        else Text(emoji, fontSize = if (big) 30.sp else 22.sp)
    }
}

@Composable
private fun EmptyHint(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.96f),
        shadowElevation = 6.dp,
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Info, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                stringResource(R.string.map_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PhotoPreviewSheet(item: PhotoWithTags, tripTitle: String?, onOpenDetail: () -> Unit) {
    val photo = item.photo
    val context = LocalContext.current
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .navigationBarsPadding()
            .padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(File(photo.thumbnailPath)).crossfade(true).build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(96.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    photo.title ?: photo.placeName ?: stringResource(R.string.detail_untitled),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (photo.placeName != null) {
                    SheetInfo(Icons.Filled.Place, photo.placeName)
                }
                SheetInfo(Icons.Filled.AccessTime, DateFormatter.full(photo.takenAt))
                if (tripTitle != null) SheetInfo(Icons.Filled.Luggage, tripTitle)
            }
        }
        if (item.tags.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(item.tags, key = { it.id }) { tag ->
                    AssistChip(onClick = {}, label = { Text("#${tag.name}") }, shape = RoundedCornerShape(50))
                }
            }
        }
        Button(
            onClick = onOpenDetail,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
        ) {
            Text(stringResource(R.string.map_open_detail))
            Spacer(Modifier.width(8.dp))
            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(18.dp))
        }
    }
}

@Composable
private fun SheetInfo(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Banner trip aktif: judul, durasi berjalan, langkah, jumlah foto, dan tombol Akhiri. */
@Composable
private fun ActiveTripBanner(
    trip: com.snapmap.app.data.local.entity.TripEntity,
    photoCount: Int,
    onClick: () -> Unit,
    onEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(trip.id) {
        while (true) {
            now = System.currentTimeMillis()
            kotlinx.coroutines.delay(1_000)
        }
    }
    val interaction = remember { MutableInteractionSource() }
    // Banner lilac bergaris tinta seperti versi web
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        modifier = modifier
            .fillMaxWidth()
            .pressScale(interaction, 0.97f)
            .doodle(RoundedCornerShape(18.dp)),
        shape = RoundedCornerShape(18.dp),
        color = Lilac,
        contentColor = Color.White,
    ) {
        Row(Modifier.padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "🚶 " + trip.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stringResource(
                        R.string.map_active_trip_info,
                        DateFormatter.duration(now - trip.startTime),
                        trip.totalSteps,
                        photoCount,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                )
            }
            Box(
                Modifier
                    .doodle(RoundedCornerShape(14.dp), shadow = 3.dp)
                    .background(SoftPink, RoundedCornerShape(14.dp))
                    .clickable(onClick = onEnd)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Text(stringResource(R.string.trip_end), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onBackground)
            }
        }
    }
}

@Composable
private fun FacingSheet(query: FacingQuery, onOpen: (Long) -> Unit) {
    val context = LocalContext.current
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .navigationBarsPadding()
            .padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            if (query.photos.isEmpty()) stringResource(R.string.map_facing_empty)
            else stringResource(R.string.map_facing_title, query.photos.size),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            DateFormatter.coordinates(query.latitude, query.longitude),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (query.photos.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(query.photos, key = { it.photo.id }) { item ->
                    val interaction = remember { MutableInteractionSource() }
                    Column(
                        Modifier
                            .width(110.dp)
                            .pressScale(interaction)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(interactionSource = interaction, indication = null) { onOpen(item.photo.id) },
                    ) {
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(File(item.photo.thumbnailPath)).crossfade(true).build(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(110.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        )
                        Text(
                            item.photo.title ?: item.photo.placeName ?: DateFormatter.date(item.photo.takenAt),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

/** Getar singkat saat shake terdeteksi. */
private fun vibrate(context: android.content.Context) {
    runCatching {
        val vibrator = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            context.getSystemService(android.os.VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(android.os.Vibrator::class.java)
        }
        vibrator?.vibrate(android.os.VibrationEffect.createOneShot(80, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
    }
}
