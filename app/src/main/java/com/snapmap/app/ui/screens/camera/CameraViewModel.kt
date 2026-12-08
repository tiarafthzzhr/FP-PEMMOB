package com.snapmap.app.ui.screens.camera

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.snapmap.app.data.repository.CaptureDraft
import com.snapmap.app.data.repository.CaptureDraftStore
import com.snapmap.app.data.repository.LocationFix
import com.snapmap.app.data.repository.LocationRepository
import com.snapmap.app.data.storage.PhotoFileManager
import com.snapmap.app.domain.model.PhotoSource
import com.snapmap.app.sensor.DeviceSensors
import com.snapmap.app.util.GeoUtil
import kotlinx.coroutines.flow.combine
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

/** Status GPS untuk overlay kecil di kamera. */
sealed interface GpsStatus {
    data object NoPermission : GpsStatus
    data object Searching : GpsStatus
    data class Ready(val accuracyMeters: Float?) : GpsStatus
}

/** Data overlay kompas di kamera. */
data class CompassUi(
    val azimuth: Float,
    val needsCalibration: Boolean,
    /** Arah kiblat (derajat dari Utara) jika lokasi sudah diketahui. */
    val qibla: Float?,
)

data class CameraUiState(
    val isCapturing: Boolean = false,
    val errorMessage: String? = null,
)

sealed interface CameraEvent {
    data class OpenEditor(val photoPath: String) : CameraEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CameraViewModel @Inject constructor(
    private val locationRepository: LocationRepository,
    private val fileManager: PhotoFileManager,
    private val draftStore: CaptureDraftStore,
    private val sensors: DeviceSensors,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    private val _events = Channel<CameraEvent>(Channel.BUFFERED)
    val events: Flow<CameraEvent> = _events.receiveAsFlow()

    private val locationPermission = MutableStateFlow(locationRepository.hasPermission())

    /** Fix GPS terakhir selama kamera terbuka, dipakai saat shutter ditekan. */
    @Volatile
    private var lastFix: LocationFix? = null

    /**
     * Update GPS akurasi tinggi tiap 2 detik — HANYA selama layar kamera dikoleksi (WhileSubscribed),
     * sehingga GPS mati otomatis saat kamera ditutup.
     */
    val gpsStatus: StateFlow<GpsStatus> = locationPermission
        .flatMapLatest { granted ->
            if (!granted) flowOf(GpsStatus.NoPermission)
            else locationRepository.locationUpdates(intervalMillis = 2_000, highAccuracy = true)
                .onEach { lastFix = it }
                .map<LocationFix, GpsStatus> { GpsStatus.Ready(it.accuracyMeters) }
                .onStart { emit(GpsStatus.Searching) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(3_000), GpsStatus.Searching)

    val compassAvailable: Boolean = sensors.hasCompass

    // Nilai sensor terakhir, "dibekukan" saat shutter ditekan
    @Volatile private var lastAzimuth: Float? = null
    @Volatile private var lastLux: Float? = null
    private var pendingAzimuth: Float? = null
    private var pendingLux: Float? = null

    /** Kompas (+ kiblat) hanya aktif selama layar kamera terlihat. */
    val compass: StateFlow<CompassUi?> = combine(
        sensors.compass(),
        sensors.light().onStart { emit(-1f) },
    ) { reading, lux ->
        lastAzimuth = reading.azimuth
        if (lux >= 0f) lastLux = lux
        val qibla = lastFix?.let { GeoUtil.qiblaBearing(it.latitude, it.longitude).toFloat() }
        CompassUi(reading.azimuth, reading.needsCalibration, qibla)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(3_000), null)

    private var pendingLocation: Deferred<LocationFix?>? = null
    private var pendingTakenAt: Long = 0L

    /** Dipanggil ulang setelah dialog izin / kembali dari Pengaturan. */
    fun refreshPermissions() {
        locationPermission.value = locationRepository.hasPermission()
    }

    /**
     * Shutter ditekan: catat waktu & mulai ambil lokasi DI MOMEN YANG SAMA dengan foto
     * (pakai fix terakhir jika ≤ 30 detik, jika tidak minta lokasi baru).
     * @return file tujuan untuk CameraX.
     */
    fun onShutterPressed(isFrontCamera: Boolean = false): File {
        _uiState.update { it.copy(isCapturing = true, errorMessage = null) }
        pendingTakenAt = System.currentTimeMillis()
        // Kamera depan menghadap ke arah sebaliknya dari kamera belakang
        pendingAzimuth = lastAzimuth?.let { if (isFrontCamera) (it + 180f) % 360f else it }
        pendingLux = lastLux
        val fixAtShutter = lastFix
        pendingLocation = viewModelScope.async {
            fixAtShutter?.takeIf { it.ageMillis <= LocationRepository.FRESH_MAX_AGE_MS }
                ?: locationRepository.getFreshLocation(highAccuracy = true)
        }
        return fileManager.createCaptureFile()
    }

    /** CameraX selesai menulis file mentah → kompres, gabungkan metadata, buka editor. */
    fun onPhotoCaptured(captureFile: File) {
        viewModelScope.launch {
            runCatching {
                val uri = Uri.fromFile(captureFile)
                val exif = fileManager.readExif(uri)
                val saved = fileManager.savePhoto(uri)
                val fix = pendingLocation?.await()
                fileManager.deleteFile(captureFile.absolutePath)

                draftStore.put(
                    CaptureDraft(
                        filePath = saved.filePath,
                        thumbnailPath = saved.thumbnailPath,
                        takenAt = pendingTakenAt,
                        source = PhotoSource.CAMERA.name,
                        latitude = fix?.latitude,
                        longitude = fix?.longitude,
                        accuracyMeters = fix?.accuracyMeters,
                        azimuthDegrees = pendingAzimuth,
                        lightLux = pendingLux,
                        iso = exif.iso,
                        exposureTimeSec = exif.exposureTimeSec,
                        apertureFNumber = exif.apertureFNumber,
                    )
                )
                saved.filePath
            }.onSuccess { path ->
                _uiState.update { it.copy(isCapturing = false) }
                _events.send(CameraEvent.OpenEditor(path))
            }.onFailure {
                onCaptureFailed(it.message)
            }
        }
    }

    fun onCaptureFailed(message: String?) {
        pendingLocation?.cancel()
        _uiState.update { it.copy(isCapturing = false, errorMessage = message ?: "") }
    }

    fun clearError() = _uiState.update { it.copy(errorMessage = null) }
}
