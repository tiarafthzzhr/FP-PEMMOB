package com.snapmap.app.ui.screens.share

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.snapmap.app.R
import com.snapmap.app.data.local.entity.PhotoEntryEntity
import com.snapmap.app.data.local.entity.TripEntity
import com.snapmap.app.data.local.relation.photosByTime
import com.snapmap.app.data.repository.LatLng
import com.snapmap.app.data.repository.PhotoRepository
import com.snapmap.app.data.repository.RouteRepository
import com.snapmap.app.data.repository.TripRepository
import com.snapmap.app.domain.model.Mood
import com.snapmap.app.share.EntryPosterData
import com.snapmap.app.share.PosterRenderer
import com.snapmap.app.share.PosterStop
import com.snapmap.app.share.ShareImageStore
import com.snapmap.app.share.TripPosterData
import com.snapmap.app.ui.navigation.Screen
import com.snapmap.app.util.DateFormatter
import com.snapmap.app.util.DirectionUtil
import com.snapmap.app.util.GeoUtil
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import javax.inject.Inject

/** Bentuk yang bisa dibagikan. */
enum class ShareFormat { POLAROID, MAP_POSTER, ORIGINAL }

/** Langkah di layar Bagikan: pilih format → (atur peta) → pratinjau. */
enum class ShareStep { OPTIONS, MAP_SETUP, PREVIEW }

data class ShareUiState(
    val isLoading: Boolean = true,
    val isTrip: Boolean = false,
    val title: String = "",
    /** Foto berurutan waktu (entri tunggal = 1 foto). */
    val photos: List<PhotoEntryEntity> = emptyList(),
    val trip: TripEntity? = null,
    /** Titik foto yang punya lokasi, urut waktu = urutan pin di peta. */
    val stops: List<LatLng> = emptyList(),
    /** Garis rute yang digambar: mengikuti jalan (OSRM) atau garis lurus antar titik. */
    val route: List<LatLng> = emptyList(),
    val followRoads: Boolean = true,
    val isRouting: Boolean = false,
    /** true jika rute jalan gagal diambil (offline) dan dipakai garis lurus. */
    val routeFallback: Boolean = false,
    val step: ShareStep = ShareStep.OPTIONS,
    val format: ShareFormat? = null,
    val isRendering: Boolean = false,
    val result: Bitmap? = null,
    val isSaving: Boolean = false,
) {
    val canMapPoster: Boolean get() = stops.isNotEmpty()
    /** Trip tanpa foto: tampilkan ajakan menambah foto, bukan kartu yang mati semua. */
    val isEmptyTrip: Boolean get() = isTrip && photos.isEmpty()
    val tripId: Long? get() = trip?.id
    val coverPhoto: PhotoEntryEntity?
        get() = trip?.coverPhotoId?.let { id -> photos.firstOrNull { it.id == id } } ?: photos.firstOrNull()
}

sealed interface ShareEvent {
    data class LaunchShare(val uri: Uri, val text: String) : ShareEvent
    data class ShareOriginal(val photoPath: String) : ShareEvent
    data object Saved : ShareEvent
    data object Failed : ShareEvent
    data object NotFound : ShareEvent
}

@HiltViewModel
class ShareViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @param:ApplicationContext private val context: Context,
    private val photoRepository: PhotoRepository,
    private val tripRepository: TripRepository,
    private val routeRepository: RouteRepository,
    private val imageStore: ShareImageStore,
) : ViewModel() {

    private val entryId: Long = savedStateHandle[Screen.ARG_ENTRY_ID] ?: Screen.NO_ID
    private val tripId: Long = savedStateHandle[Screen.ARG_TRIP_ID] ?: Screen.NO_ID

    private val _state = MutableStateFlow(ShareUiState())
    val uiState: StateFlow<ShareUiState> = _state.asStateFlow()

    private val _events = Channel<ShareEvent>(Channel.BUFFERED)
    val events: Flow<ShareEvent> = _events.receiveAsFlow()

    private var routeJob: Job? = null

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        if (tripId != Screen.NO_ID) {
            // Diamati terus: foto yang baru ditambahkan dari layar ini langsung muncul saat kembali
            tripRepository.observeTrip(tripId).collect { twp ->
                if (twp == null) {
                    _events.send(ShareEvent.NotFound)
                    return@collect
                }
                val s = _state.value
                if (s.isLoading || (s.step == ShareStep.OPTIONS && !s.isRendering)) {
                    setLoaded(isTrip = true, title = twp.trip.title, photos = twp.photosByTime, trip = twp.trip)
                }
            }
        } else {
            val photo = photoRepository.getById(entryId) ?: return _events.send(ShareEvent.NotFound)
            val title = photo.title ?: photo.placeName ?: context.getString(R.string.detail_untitled)
            setLoaded(isTrip = false, title = title, photos = listOf(photo), trip = null)
        }
    }

    private fun setLoaded(isTrip: Boolean, title: String, photos: List<PhotoEntryEntity>, trip: TripEntity?) {
        val stops = photos.mapNotNull { p -> if (p.latitude != null && p.longitude != null) LatLng(p.latitude, p.longitude) else null }
        _state.value = ShareUiState(isLoading = false, isTrip = isTrip, title = title, photos = photos, trip = trip, stops = stops, route = stops)
    }

    fun selectFormat(format: ShareFormat) {
        val s = _state.value
        when (format) {
            ShareFormat.ORIGINAL -> s.photos.firstOrNull()?.let { viewModelScope.launch { _events.send(ShareEvent.ShareOriginal(it.filePath)) } }
            ShareFormat.POLAROID -> {
                _state.update { it.copy(format = format, step = ShareStep.PREVIEW, result = null) }
                render(null)
            }
            ShareFormat.MAP_POSTER -> {
                if (!s.canMapPoster) return
                _state.update { it.copy(format = format, step = ShareStep.MAP_SETUP, result = null) }
                if (s.isTrip) refreshRoute()
            }
        }
    }

    fun setFollowRoads(enabled: Boolean) {
        _state.update { it.copy(followRoads = enabled) }
        refreshRoute()
    }

    /** Ambil rute jalan dari OSRM; jika gagal/dimatikan pakai garis lurus antar titik foto. */
    private fun refreshRoute() {
        val s = _state.value
        routeJob?.cancel()
        if (!s.followRoads || s.stops.size < 2) {
            _state.update { it.copy(route = it.stops, isRouting = false, routeFallback = false) }
            return
        }
        routeJob = viewModelScope.launch {
            _state.update { it.copy(isRouting = true) }
            val road = routeRepository.roadRoute(s.stops)
            _state.update { it.copy(route = road ?: it.stops, isRouting = false, routeFallback = road == null) }
        }
    }

    /** Dipanggil layar setelah peta di-capture menjadi bitmap. */
    fun renderWithMap(map: Bitmap) {
        _state.update { it.copy(step = ShareStep.PREVIEW, result = null) }
        render(map)
    }

    private fun render(map: Bitmap?) {
        val s = _state.value
        val format = s.format ?: return
        viewModelScope.launch {
            _state.update { it.copy(isRendering = true) }
            val bmp = runCatching {
                withContext(Dispatchers.Default) { draw(s, format, map) }
            }.getOrNull()
            _state.update { it.copy(isRendering = false, result = bmp) }
            if (bmp == null) {
                _state.update { it.copy(step = ShareStep.OPTIONS) }
                _events.send(ShareEvent.Failed)
            }
        }
    }

    private fun draw(s: ShareUiState, format: ShareFormat, map: Bitmap?): Bitmap? {
        val appLabel = context.getString(R.string.share_footer)
        return when {
            format == ShareFormat.POLAROID -> s.coverPhoto?.let { PosterRenderer.polaroid(entryData(s, it), appLabel) }
            map == null -> null
            s.isTrip -> PosterRenderer.tripRoutePoster(tripData(s), map, appLabel) { n -> context.getString(R.string.share_more_places, n) }
            else -> s.photos.firstOrNull()?.let { PosterRenderer.entryMapPoster(entryData(s, it), map, appLabel) }
        }
    }

    private fun entryData(s: ShareUiState, photo: PhotoEntryEntity): EntryPosterData {
        val trip = s.trip
        return if (s.isTrip && trip != null) {
            EntryPosterData(
                photoPath = photo.filePath,
                title = trip.title,
                place = context.getString(R.string.share_places_count, s.photos.size),
                dateText = DateFormatter.range(trip.startTime, trip.endTime),
                extraText = if (trip.totalSteps > 0) DateFormatter.km(trip.totalSteps) else null,
            )
        } else {
            val extras = listOfNotNull(
                photo.azimuthDegrees?.let { "🧭 ${DirectionUtil.toLabel(it)}" },
                Mood.fromKey(photo.mood)?.emoji,
            )
            EntryPosterData(
                photoPath = photo.filePath,
                title = s.title,
                place = photo.placeName ?: photo.latitude?.let { lat -> photo.longitude?.let { DateFormatter.coordinates(lat, it) } },
                dateText = DateFormatter.full(photo.takenAt),
                extraText = extras.joinToString("  ").ifBlank { null },
            )
        }
    }

    private fun tripData(s: ShareUiState): TripPosterData {
        val trip = s.trip
        val located = s.photos.filter { it.latitude != null && it.longitude != null }
        val steps = trip?.totalSteps ?: 0
        val distance = if (steps > 0) DateFormatter.km(steps) else formatKm(pathMeters(s.route))
        return TripPosterData(
            title = s.title,
            dateText = trip?.let { DateFormatter.range(it.startTime, it.endTime) }.orEmpty(),
            photoCount = s.photos.size,
            distanceText = distance,
            stepsText = String.format(Locale.forLanguageTag("id-ID"), "%,d", steps),
            stops = located.mapIndexed { i, p ->
                PosterStop(
                    number = i + 1,
                    title = p.title ?: p.placeName ?: context.getString(R.string.detail_untitled),
                    timeText = DateFormatter.full(p.takenAt),
                    thumbPath = p.thumbnailPath,
                )
            },
        )
    }

    private fun pathMeters(points: List<LatLng>): Double =
        points.zipWithNext().sumOf { (a, b) -> GeoUtil.distanceMeters(a.lat, a.lng, b.lat, b.lng) }

    private fun formatKm(meters: Double) = String.format(Locale.forLanguageTag("id-ID"), "%.1f km", meters / 1000.0)

    fun backToOptions() = _state.update { it.copy(step = ShareStep.OPTIONS, result = null, format = null) }
    fun backToMapSetup() = _state.update { it.copy(step = ShareStep.MAP_SETUP, result = null) }

    fun share() {
        val s = _state.value
        val bmp = s.result ?: return
        viewModelScope.launch {
            runCatching { imageStore.toShareUri(bmp, fileName()) }
                .onSuccess { _events.send(ShareEvent.LaunchShare(it, context.getString(R.string.share_text, s.title))) }
                .onFailure { _events.send(ShareEvent.Failed) }
        }
    }

    fun saveToGallery() {
        val bmp = _state.value.result ?: return
        if (_state.value.isSaving) return
        viewModelScope.launch {
            _state.update { it.copy(isSaving = true) }
            val ok = imageStore.saveToGallery(bmp, fileName())
            _state.update { it.copy(isSaving = false) }
            _events.send(if (ok) ShareEvent.Saved else ShareEvent.Failed)
        }
    }

    private fun fileName() = "snapmap_${System.currentTimeMillis()}"
}
