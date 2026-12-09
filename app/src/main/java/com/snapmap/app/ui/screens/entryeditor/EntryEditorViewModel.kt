package com.snapmap.app.ui.screens.entryeditor

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.snapmap.app.ai.AiError
import com.snapmap.app.ai.AiRepository
import com.snapmap.app.ai.AiResult
import com.snapmap.app.ai.CaptionContext
import com.snapmap.app.ai.ImageLabelerHelper
import com.snapmap.app.data.repository.LandmarkRepository
import com.snapmap.app.util.DateFormatter
import com.snapmap.app.util.DirectionUtil
import com.snapmap.app.data.local.entity.PhotoEntryEntity
import com.snapmap.app.data.local.entity.TripEntity
import com.snapmap.app.data.repository.Landmark
import com.snapmap.app.data.repository.StampRepository
import com.snapmap.app.data.repository.CaptureDraft
import com.snapmap.app.data.repository.CaptureDraftStore
import com.snapmap.app.data.repository.LocationRepository
import com.snapmap.app.data.repository.PhotoRepository
import com.snapmap.app.data.repository.TagInput
import com.snapmap.app.data.repository.TripRepository
import com.snapmap.app.data.storage.PhotoFileManager
import com.snapmap.app.domain.model.Mood
import com.snapmap.app.domain.model.PhotoSource
import com.snapmap.app.ui.navigation.Screen
import com.snapmap.app.util.ExposureUtil
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

data class EntryEditorUiState(
    val isLoading: Boolean = true,
    val isNew: Boolean = true,
    val photoPath: String? = null,
    val thumbnailPath: String? = null,
    val takenAt: Long = 0L,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val accuracyMeters: Float? = null,
    val placeName: String? = null,
    val isGeocoding: Boolean = false,
    val isLocating: Boolean = false,
    val title: String = "",
    val note: String = "",
    val mood: Mood? = null,
    val activeTripTitle: String? = null,
    /** Pilihan trip di dropdown (null = tanpa trip). */
    val trips: List<TripEntity> = emptyList(),
    val selectedTripId: Long? = null,
    val isSaving: Boolean = false,
    val photoMissing: Boolean = false,
    /** true jika pengguna sudah mengubah isian (untuk konfirmasi saat batal). */
    val isDirty: Boolean = false,
    /** Metadata sensor saat foto diambil (untuk chip 🧭 ☀️). */
    val azimuthDegrees: Float? = null,
    val lightLevel: ExposureUtil.LightLevel? = null,
    /** Tag foto: hasil ML Kit (isAiGenerated) + tambahan manual. */
    val tags: List<TagInput> = emptyList(),
    val isLabeling: Boolean = false,
    val isGeneratingCaption: Boolean = false,
    /** true jika judul/catatan dibuat dengan bantuan AI (disimpan ke aiCaptionGenerated). */
    val aiCaptionUsed: Boolean = false,
) {
    val hasLocation: Boolean get() = latitude != null && longitude != null
}

sealed interface EditorEvent {
    data class Saved(val placeName: String?, val newStamps: List<Landmark> = emptyList()) : EditorEvent
    data object Closed : EditorEvent
    data class Message(val text: MessageType) : EditorEvent
    /** Caption AI sudah diisi; simpan isian lama untuk tombol "Batalkan". */
    data class CaptionApplied(val previousTitle: String, val previousNote: String) : EditorEvent
    data class AiFailed(val error: AiError) : EditorEvent
}

enum class MessageType { LOCATION_FAILED, SAVE_FAILED, PHOTO_REQUIRED }

/**
 * Editor entri: entri baru (dari draft kamera) atau edit entri lama (entryId).
 * Versi dasar Fase 2: judul, catatan, mood, lokasi + nama tempat otomatis.
 */
@HiltViewModel
class EntryEditorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val photoRepository: PhotoRepository,
    private val tripRepository: TripRepository,
    private val locationRepository: LocationRepository,
    private val fileManager: PhotoFileManager,
    private val draftStore: CaptureDraftStore,
    private val stampRepository: StampRepository,
    private val imageLabeler: ImageLabelerHelper,
    private val aiRepository: AiRepository,
    private val landmarkRepository: LandmarkRepository,
) : ViewModel() {

    private val photoPathArg: String? = savedStateHandle[Screen.ARG_PHOTO_PATH]
    private val entryIdArg: Long = savedStateHandle[Screen.ARG_ENTRY_ID] ?: Screen.NO_ID
    /** Trip tujuan bila foto ditambahkan dari halaman Trip (mengalahkan trip aktif). */
    private val tripIdArg: Long = savedStateHandle[Screen.ARG_TRIP_ID] ?: Screen.NO_ID

    private val _uiState = MutableStateFlow(EntryEditorUiState())
    val uiState: StateFlow<EntryEditorUiState> = _uiState.asStateFlow()

    private val _events = Channel<EditorEvent>(Channel.BUFFERED)
    val events: Flow<EditorEvent> = _events.receiveAsFlow()

    private var existing: PhotoEntryEntity? = null
    private var existingTags: List<TagInput> = emptyList()
    private var draft: CaptureDraft? = null

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val activeTrip = tripRepository.getActive()
        val trips = tripRepository.observeAll().first()
        if (entryIdArg != Screen.NO_ID) {
            // ---- Mode edit ----
            val withTags = photoRepository.observeWithTags(entryIdArg).first()
            val entry = withTags?.photo
            if (entry == null) {
                _events.send(EditorEvent.Closed)
                return
            }
            existing = entry
            existingTags = withTags.tags.map { TagInput(it.name, it.isAiGenerated) }
            _uiState.value = EntryEditorUiState(
                isLoading = false,
                isNew = false,
                photoPath = entry.filePath,
                thumbnailPath = entry.thumbnailPath,
                takenAt = entry.takenAt,
                latitude = entry.latitude,
                longitude = entry.longitude,
                accuracyMeters = entry.accuracyMeters,
                placeName = entry.placeName,
                title = entry.title.orEmpty(),
                note = entry.note.orEmpty(),
                mood = Mood.fromKey(entry.mood),
                activeTripTitle = null,
                trips = trips,
                selectedTripId = entry.tripId,
                azimuthDegrees = entry.azimuthDegrees,
                lightLevel = lightLevelOf(entry.apertureFNumber, entry.exposureTimeSec, entry.iso, entry.lightLux),
                tags = existingTags,
                aiCaptionUsed = entry.aiCaptionGenerated,
            )
        } else {
            // ---- Entri baru dari kamera ----
            val path = photoPathArg
            val d = path?.let { draftStore.get(it) }
            draft = d
            _uiState.value = EntryEditorUiState(
                isLoading = false,
                isNew = true,
                photoPath = path,
                thumbnailPath = d?.thumbnailPath ?: path,
                takenAt = d?.takenAt ?: System.currentTimeMillis(),
                latitude = d?.latitude,
                longitude = d?.longitude,
                accuracyMeters = d?.accuracyMeters,
                activeTripTitle = activeTrip?.title,
                // Dari halaman Trip → masuk ke trip itu; selain itu ke trip aktif (Bagian 6.3)
                trips = trips,
                selectedTripId = tripIdArg.takeIf { id -> id != Screen.NO_ID && trips.any { it.id == id } } ?: activeTrip?.id,
                azimuthDegrees = d?.azimuthDegrees,
                lightLevel = d?.let { lightLevelOf(it.apertureFNumber, it.exposureTimeSec, it.iso, it.lightLux) },
                photoMissing = path == null || !File(path).exists(),
            )
        }
        val state = _uiState.value
        if (state.hasLocation && state.placeName == null) geocode(state.latitude!!, state.longitude!!)
        // Entri baru: langsung jalankan pelabelan AI on-device di background
        if (state.isNew && !state.photoMissing && state.photoPath != null) runLabeling(state.photoPath)
    }

    private fun runLabeling(path: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLabeling = true) }
            val aiTags = imageLabeler.label(path)
            _uiState.update { s ->
                // Gabungkan dengan tag manual yang mungkin sudah diketik selama proses
                val merged = (s.tags + aiTags).distinctBy { PhotoRepository.normalizeTag(it.name) }
                s.copy(isLabeling = false, tags = merged)
            }
        }
    }

    /** "✨ Buatkan dengan AI": Gemini menulis judul + catatan dari foto dan konteksnya. */
    fun generateCaption() {
        val state = _uiState.value
        val path = state.photoPath ?: return
        if (state.isGeneratingCaption || state.photoMissing) return
        viewModelScope.launch {
            _uiState.update { it.copy(isGeneratingCaption = true) }
            val landmarks = if (state.latitude != null && state.longitude != null) {
                landmarkRepository.nearby(state.latitude, state.longitude, LandmarkRepository.CONTEXT_RADIUS_M).map { it.landmark.name }
            } else emptyList()
            val ctx = CaptionContext(
                placeName = state.placeName,
                nearbyLandmarks = landmarks,
                takenAtText = DateFormatter.full(state.takenAt),
                directionText = state.azimuthDegrees?.let { DirectionUtil.format(it) },
                moodText = state.mood?.name?.lowercase(),
                tags = state.tags.map { it.name },
                userNote = state.note,
            )
            when (val result = aiRepository.generateCaption(path, ctx)) {
                is AiResult.Success -> {
                    val previousTitle = state.title
                    val previousNote = state.note
                    _uiState.update {
                        it.copy(
                            isGeneratingCaption = false,
                            title = result.value.title.ifBlank { it.title }.take(80),
                            note = result.value.note.ifBlank { it.note }.take(2000),
                            aiCaptionUsed = true,
                            isDirty = true,
                        )
                    }
                    _events.send(EditorEvent.CaptionApplied(previousTitle, previousNote))
                }
                is AiResult.Failure -> {
                    _uiState.update { it.copy(isGeneratingCaption = false) }
                    _events.send(EditorEvent.AiFailed(result.error))
                }
            }
        }
    }

    fun undoCaption(previousTitle: String, previousNote: String) =
        _uiState.update { it.copy(title = previousTitle, note = previousNote) }

    fun addTag(name: String) {
        val normalized = PhotoRepository.normalizeTag(name).take(30)
        if (normalized.isEmpty()) return
        _uiState.update { s ->
            if (s.tags.any { PhotoRepository.normalizeTag(it.name) == normalized }) s
            else s.copy(tags = s.tags + TagInput(normalized, isAiGenerated = false), isDirty = true)
        }
    }

    fun removeTag(name: String) = _uiState.update { s ->
        s.copy(tags = s.tags.filterNot { it.name == name }, isDirty = true)
    }

    /** EV dari EXIF kamera diutamakan; lux sensor depan sebagai cadangan. */
    private fun lightLevelOf(f: Float?, t: Double?, iso: Int?, lux: Float?): ExposureUtil.LightLevel? =
        ExposureUtil.ev100(f, t, iso)?.let { ExposureUtil.levelFromEv(it) } ?: lux?.let { ExposureUtil.levelFromLux(it) }

    private fun geocode(lat: Double, lng: Double) {
        viewModelScope.launch {
            _uiState.update { it.copy(isGeocoding = true) }
            val name = locationRepository.reverseGeocode(lat, lng)
            _uiState.update { it.copy(isGeocoding = false, placeName = name) }
        }
    }

    fun onTitleChange(value: String) = _uiState.update { it.copy(title = value.take(80), isDirty = true) }
    fun onNoteChange(value: String) = _uiState.update { it.copy(note = value.take(2000), isDirty = true) }
    fun onTripSelect(tripId: Long?) = _uiState.update { it.copy(selectedTripId = tripId, isDirty = true) }

    fun onMoodSelect(mood: Mood) =
        _uiState.update { it.copy(mood = if (it.mood == mood) null else mood, isDirty = true) }

    /** "Pakai lokasi saat ini" bila foto belum punya koordinat. */
    fun useCurrentLocation() {
        if (_uiState.value.isLocating) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLocating = true) }
            val fix = locationRepository.getFreshLocation(highAccuracy = true)
            if (fix == null) {
                _uiState.update { it.copy(isLocating = false) }
                _events.send(EditorEvent.Message(MessageType.LOCATION_FAILED))
            } else {
                _uiState.update {
                    it.copy(
                        isLocating = false,
                        latitude = fix.latitude,
                        longitude = fix.longitude,
                        accuracyMeters = fix.accuracyMeters,
                        placeName = null,
                        isDirty = true,
                    )
                }
                geocode(fix.latitude, fix.longitude)
            }
        }
    }

    /** Lokasi dipilih manual lewat Pemilih Lokasi (mis. foto galeri tanpa GPS). */
    fun setManualLocation(lat: Double, lng: Double) {
        _uiState.update {
            it.copy(latitude = lat, longitude = lng, accuracyMeters = null, placeName = null, isDirty = true)
        }
        geocode(lat, lng)
    }

    fun save() {
        val state = _uiState.value
        if (state.isSaving) return
        val photoPath = state.photoPath
        if (photoPath == null || state.photoMissing) {
            viewModelScope.launch { _events.send(EditorEvent.Message(MessageType.PHOTO_REQUIRED)) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            runCatching {
                val now = System.currentTimeMillis()
                val old = existing
                val entryId: Long
                if (old == null) {
                    val d = draft
                    entryId = photoRepository.addEntry(
                        PhotoEntryEntity(
                            tripId = state.selectedTripId,
                            filePath = photoPath,
                            thumbnailPath = state.thumbnailPath ?: photoPath,
                            latitude = state.latitude,
                            longitude = state.longitude,
                            accuracyMeters = state.accuracyMeters,
                            placeName = state.placeName,
                            azimuthDegrees = d?.azimuthDegrees,
                            lightLux = d?.lightLux,
                            iso = d?.iso,
                            exposureTimeSec = d?.exposureTimeSec,
                            apertureFNumber = d?.apertureFNumber,
                            takenAt = state.takenAt,
                            source = d?.source ?: PhotoSource.CAMERA.name,
                            title = state.title.trim().ifBlank { null },
                            note = state.note.trim().ifBlank { null },
                            mood = state.mood?.name,
                            aiCaptionGenerated = state.aiCaptionUsed,
                            createdAt = now,
                            updatedAt = now,
                        ),
                        state.tags,
                    )
                    draftStore.remove(photoPath)
                } else {
                    entryId = old.id
                    photoRepository.updateEntry(
                        old.copy(
                            tripId = state.selectedTripId,
                            latitude = state.latitude,
                            longitude = state.longitude,
                            accuracyMeters = state.accuracyMeters,
                            placeName = state.placeName,
                            title = state.title.trim().ifBlank { null },
                            note = state.note.trim().ifBlank { null },
                            mood = state.mood?.name,
                            aiCaptionGenerated = state.aiCaptionUsed,
                        ),
                        state.tags,
                    )
                }
                // Stempel Paspor: foto ≤ 150 m dari landmark mendapat cap baru
                if (state.latitude != null && state.longitude != null) {
                    runCatching { stampRepository.collectNear(state.latitude, state.longitude, entryId) }.getOrDefault(emptyList())
                } else emptyList()
            }.onSuccess { stamps ->
                _uiState.update { it.copy(isSaving = false, isDirty = false) }
                _events.send(EditorEvent.Saved(state.placeName, stamps))
            }.onFailure {
                _uiState.update { it.copy(isSaving = false) }
                _events.send(EditorEvent.Message(MessageType.SAVE_FAILED))
            }
        }
    }

    /** Batal: untuk entri baru, file foto & thumbnail dihapus agar tidak jadi sampah. */
    fun discard() {
        viewModelScope.launch {
            val state = _uiState.value
            if (state.isNew) {
                state.photoPath?.let { path ->
                    fileManager.deletePhotoFiles(path, state.thumbnailPath ?: path)
                    draftStore.remove(path)
                }
            }
            _events.send(EditorEvent.Closed)
        }
    }
}
