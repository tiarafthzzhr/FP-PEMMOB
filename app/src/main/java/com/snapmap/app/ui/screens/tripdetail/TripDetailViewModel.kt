package com.snapmap.app.ui.screens.tripdetail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.snapmap.app.ai.AiError
import com.snapmap.app.ai.AiRepository
import com.snapmap.app.ai.AiResult
import com.snapmap.app.ai.TripEntryContext
import com.snapmap.app.data.local.entity.PhotoEntryEntity
import com.snapmap.app.data.local.entity.TripEntity
import com.snapmap.app.data.local.entity.isActive
import com.snapmap.app.data.local.relation.photosByTime
import com.snapmap.app.data.repository.LocationRepository
import com.snapmap.app.data.repository.TripRepository
import kotlinx.coroutines.flow.asStateFlow
import org.osmdroid.util.GeoPoint
import com.snapmap.app.service.TripServiceController
import com.snapmap.app.ui.navigation.Screen
import com.snapmap.app.util.DateFormatter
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
import java.util.Calendar
import javax.inject.Inject

/** Kelompok foto per hari untuk timeline. */
data class DayGroup(val dayStart: Long, val label: String, val photos: List<PhotoEntryEntity>)

/** Status kartu ringkasan AI (diisi Fase 7). */
data class SummaryState(
    val isGenerating: Boolean = false,
    val error: AiError? = null,
)

data class TripDetailUiState(
    val isLoading: Boolean = true,
    val trip: TripEntity? = null,
    val photos: List<PhotoEntryEntity> = emptyList(),
    val days: List<DayGroup> = emptyList(),
    val coverPath: String? = null,
    val summary: SummaryState = SummaryState(),
) {
    val isActive: Boolean get() = trip?.isActive == true
    val locatedPhotos: List<PhotoEntryEntity> get() = photos.filter { it.latitude != null && it.longitude != null }
}

sealed interface TripDetailEvent {
    data object Deleted : TripDetailEvent
    data object NotFound : TripDetailEvent
}

@HiltViewModel
class TripDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val tripRepository: TripRepository,
    private val serviceController: TripServiceController,
    private val aiRepository: AiRepository,
    private val locationRepository: LocationRepository,
) : ViewModel() {

    private val tripId: Long = savedStateHandle[Screen.ARG_TRIP_ID] ?: Screen.NO_ID
    private val summary = MutableStateFlow(SummaryState())

    /** Posisi GPS sekarang: ditampilkan di Peta Trip selama trip aktif belum punya foto berlokasi. */
    private val _here = MutableStateFlow<GeoPoint?>(null)
    val here: StateFlow<GeoPoint?> = _here.asStateFlow()

    init {
        viewModelScope.launch {
            _here.value = locationRepository.getFreshLocation(highAccuracy = false)?.let { GeoPoint(it.latitude, it.longitude) }
        }
    }
    private var deleting = false

    private val _events = Channel<TripDetailEvent>(Channel.BUFFERED)
    val events: Flow<TripDetailEvent> = _events.receiveAsFlow()

    val uiState: StateFlow<TripDetailUiState> = combine(tripRepository.observeTrip(tripId), summary) { twp, sum ->
        if (twp == null) {
            if (!deleting) _events.trySend(TripDetailEvent.NotFound)
            return@combine TripDetailUiState(isLoading = false)
        }
        val photos = twp.photosByTime
        val cover = photos.firstOrNull { it.id == twp.trip.coverPhotoId } ?: photos.firstOrNull()
        TripDetailUiState(
            isLoading = false,
            trip = twp.trip,
            photos = photos,
            days = groupByDay(photos),
            coverPath = cover?.filePath,
            summary = sum,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TripDetailUiState())

    fun rename(title: String, description: String) {
        val trip = uiState.value.trip ?: return
        if (title.isBlank()) return
        viewModelScope.launch { tripRepository.rename(trip, title, description) }
    }

    fun endTrip() {
        val trip = uiState.value.trip ?: return
        viewModelScope.launch {
            tripRepository.endTrip(trip.id)
            serviceController.stop()
        }
    }

    fun setCover(photoId: Long) {
        viewModelScope.launch { tripRepository.updateCover(tripId, photoId) }
    }

    fun delete() {
        val trip = uiState.value.trip ?: return
        deleting = true
        viewModelScope.launch {
            if (trip.isActive) serviceController.stop()
            tripRepository.delete(trip)
            _events.send(TripDetailEvent.Deleted)
        }
    }

    fun clearSummaryError() = summary.update { it.copy(error = null) }

    /** Ringkasan cerita trip oleh Gemini dari judul, tempat, catatan, dan mood setiap entri. */
    fun generateSummary() {
        val state = uiState.value
        val trip = state.trip ?: return
        if (state.summary.isGenerating || state.photos.isEmpty()) return
        viewModelScope.launch {
            summary.value = SummaryState(isGenerating = true)
            val entries = state.photos.map {
                TripEntryContext(
                    timeText = DateFormatter.full(it.takenAt),
                    title = it.title,
                    placeName = it.placeName,
                    note = it.note,
                    moodText = it.mood?.lowercase(),
                )
            }
            when (val r = aiRepository.summarizeTrip(trip.title, DateFormatter.range(trip.startTime, trip.endTime), trip.totalSteps, entries)) {
                is AiResult.Success -> {
                    tripRepository.updateSummary(trip.id, r.value)
                    summary.value = SummaryState()
                }
                is AiResult.Failure -> summary.value = SummaryState(error = r.error)
            }
        }
    }

    companion object {
        /** Kelompokkan foto (sudah urut waktu) per hari kalender. */
        fun groupByDay(photos: List<PhotoEntryEntity>): List<DayGroup> {
            val cal = Calendar.getInstance()
            return photos.groupBy { p ->
                cal.timeInMillis = p.takenAt
                cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
                cal.timeInMillis
            }.map { (day, list) -> DayGroup(day, DateFormatter.dayLabel(day), list) }
        }
    }
}
