package com.snapmap.app.ui.screens.map

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.snapmap.app.data.local.entity.TripEntity
import com.snapmap.app.data.local.relation.PhotoWithTags
import com.snapmap.app.data.local.relation.TagWithCount
import com.snapmap.app.data.repository.CaptureDraft
import com.snapmap.app.data.repository.CaptureDraftStore
import com.snapmap.app.data.repository.LocationFix
import com.snapmap.app.data.repository.LocationRepository
import com.snapmap.app.data.repository.PhotoRepository
import com.snapmap.app.data.repository.TripRepository
import com.snapmap.app.data.storage.PhotoFileManager
import com.snapmap.app.domain.model.PhotoSource
import com.snapmap.app.data.preferences.UserPreferences
import com.snapmap.app.sensor.DeviceSensors
import com.snapmap.app.sensor.ViewConeUtil
import com.snapmap.app.service.TripServiceController
import com.snapmap.app.util.GeoUtil
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Filter marker di peta (Bagian 6.2). */
sealed interface MapFilter {
    data object All : MapFilter
    data class Trip(val tripId: Long) : MapFilter
    data class Tag(val name: String) : MapFilter
}

data class MapUiState(
    val isLoading: Boolean = true,
    /** Foto yang punya koordinat & lolos filter. */
    val photos: List<PhotoWithTags> = emptyList(),
    val totalPhotoCount: Int = 0,
    val trips: List<TripEntity> = emptyList(),
    val tags: List<TagWithCount> = emptyList(),
    val filter: MapFilter = MapFilter.All,
    val selectedId: Long? = null,
    val isImporting: Boolean = false,
    val userLocation: LocationFix? = null,
    val activeTrip: TripEntity? = null,
    val activeTripPhotoCount: Int = 0,
    /** Hasil tekan-lama: titik + foto-foto yang menghadap ke titik itu. */
    val facingQuery: FacingQuery? = null,
) {
    val selected: PhotoWithTags? get() = photos.firstOrNull { it.photo.id == selectedId }
}

data class FacingQuery(val latitude: Double, val longitude: Double, val photos: List<PhotoWithTags>)

sealed interface MapEvent {
    data class OpenEditor(val photoPath: String) : MapEvent
    data object ImportFailed : MapEvent
    data object LocationUnavailable : MapEvent
    data class CenterOn(val fix: LocationFix) : MapEvent
}

@HiltViewModel
class MapViewModel @Inject constructor(
    private val photoRepository: PhotoRepository,
    private val tripRepository: TripRepository,
    private val serviceController: TripServiceController,
    private val locationRepository: LocationRepository,
    private val fileManager: PhotoFileManager,
    private val draftStore: CaptureDraftStore,
    private val sensors: DeviceSensors,
    preferences: UserPreferences,
) : ViewModel() {

    /** Lebar kerucut pandang di peta = field of view kamera belakang perangkat ini. */
    val cameraFov: Float get() = sensors.backCameraFovDegrees

    /** Shake to snap: event goyangan hanya jika pengaturan aktif (dikoleksi saat layar Peta tampil). */
    @OptIn(ExperimentalCoroutinesApi::class)
    val shakeEvents: Flow<Unit> = preferences.settings
        .map { it.shakeToSnap }
        .distinctUntilChanged()
        .flatMapLatest { enabled -> if (enabled) sensors.shakes() else emptyFlow() }

    private val filter = MutableStateFlow<MapFilter>(MapFilter.All)
    private val selectedId = MutableStateFlow<Long?>(null)
    private val local = MutableStateFlow(LocalState())

    private data class LocalState(
        val isImporting: Boolean = false,
        val userLocation: LocationFix? = null,
        val facing: FacingQuery? = null,
    )

    private val _events = Channel<MapEvent>(Channel.BUFFERED)
    val events: Flow<MapEvent> = _events.receiveAsFlow()

    val uiState: StateFlow<MapUiState> = combine(
        photoRepository.observeMapPhotos(),
        tripRepository.observeAll(),
        photoRepository.observeTagsWithCount(),
        combine(filter, selectedId, ::Pair),
        combine(local, tripRepository.observeActive(), ::Pair),
    ) { photos, trips, tags, (f, sel), (loc, active) ->
        // Filter jika trip/tag yang dipilih sudah tidak ada → kembali ke "Semua"
        val validFilter = when (f) {
            is MapFilter.Trip -> if (trips.any { it.id == f.tripId }) f else MapFilter.All
            is MapFilter.Tag -> if (tags.any { it.name == f.name }) f else MapFilter.All
            MapFilter.All -> f
        }
        val filtered = when (validFilter) {
            MapFilter.All -> photos
            is MapFilter.Trip -> photos.filter { it.photo.tripId == validFilter.tripId }
            is MapFilter.Tag -> photos.filter { p -> p.tags.any { it.name == validFilter.name } }
        }
        MapUiState(
            isLoading = false,
            photos = filtered,
            totalPhotoCount = photos.size,
            trips = trips,
            tags = tags.filter { it.photoCount > 0 },
            filter = validFilter,
            selectedId = sel?.takeIf { id -> filtered.any { it.photo.id == id } },
            isImporting = loc.isImporting,
            userLocation = loc.userLocation,
            activeTrip = active,
            facingQuery = loc.facing,
            activeTripPhotoCount = active?.let { a -> photos.count { it.photo.tripId == a.id } } ?: 0,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MapUiState())

    fun setFilter(value: MapFilter) {
        filter.value = value
        selectedId.value = null
    }

    fun select(id: Long?) {
        selectedId.value = id
    }

    /** Fokus ke satu entri (dari tombol "Buka di peta" di Detail Entri). */
    fun focus(id: Long) {
        filter.value = MapFilter.All
        selectedId.value = id
    }

    /** Tekan lama di peta → cari foto yang kerucut pandangnya mengarah ke titik tersebut. */
    fun findFacing(lat: Double, lng: Double) {
        val fov = cameraFov
        val matches = uiState.value.photos.filter { item ->
            val p = item.photo
            val az = p.azimuthDegrees ?: return@filter false
            ViewConeUtil.isFacing(p.latitude!!, p.longitude!!, az, fov, lat, lng)
        }.sortedBy { GeoUtil.distanceMeters(it.photo.latitude!!, it.photo.longitude!!, lat, lng) }
        local.update { it.copy(facing = FacingQuery(lat, lng, matches)) }
    }

    fun clearFacing() = local.update { it.copy(facing = null) }

    /** "Akhiri Trip" dari banner trip aktif. */
    fun endActiveTrip() {
        val trip = uiState.value.activeTrip ?: return
        viewModelScope.launch {
            tripRepository.endTrip(trip.id)
            serviceController.stop()
        }
    }

    /** Tombol "lokasi saya": ambil lokasi sekali, tampilkan titik biru, lalu geser peta. */
    fun locateMe() {
        viewModelScope.launch {
            if (!locationRepository.hasPermission()) {
                _events.send(MapEvent.LocationUnavailable)
                return@launch
            }
            val fix = locationRepository.getFreshLocation(highAccuracy = true)
            if (fix == null) {
                _events.send(MapEvent.LocationUnavailable)
            } else {
                local.update { it.copy(userLocation = fix) }
                _events.send(MapEvent.CenterOn(fix))
            }
        }
    }

    /**
     * Impor foto dari galeri: salin + kompres ke storage aplikasi, baca waktu & GPS dari EXIF
     * (sering kosong karena dihapus galeri — pengguna bisa memilih lokasi di peta), lalu buka editor.
     */
    fun importFromGallery(uri: Uri) {
        if (local.value.isImporting) return
        viewModelScope.launch {
            local.update { it.copy(isImporting = true) }
            runCatching {
                val exif = fileManager.readExif(uri)
                val saved = fileManager.savePhoto(uri)
                draftStore.put(
                    CaptureDraft(
                        filePath = saved.filePath,
                        thumbnailPath = saved.thumbnailPath,
                        takenAt = exif.takenAt ?: System.currentTimeMillis(),
                        source = PhotoSource.GALLERY.name,
                        latitude = exif.latitude,
                        longitude = exif.longitude,
                        iso = exif.iso,
                        exposureTimeSec = exif.exposureTimeSec,
                        apertureFNumber = exif.apertureFNumber,
                    )
                )
                saved.filePath
            }.onSuccess { path ->
                local.update { it.copy(isImporting = false) }
                _events.send(MapEvent.OpenEditor(path))
            }.onFailure {
                local.update { it.copy(isImporting = false) }
                _events.send(MapEvent.ImportFailed)
            }
        }
    }
}
