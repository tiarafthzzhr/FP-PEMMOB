package com.snapmap.app.ui.screens.entrydetail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.snapmap.app.data.local.entity.TripEntity
import com.snapmap.app.data.local.relation.PhotoWithTags
import com.snapmap.app.data.repository.PhotoRepository
import com.snapmap.app.data.repository.TripRepository
import com.snapmap.app.ui.navigation.Screen
import com.snapmap.app.util.ExposureUtil
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class EntryDetailUiState(
    val isLoading: Boolean = true,
    val item: PhotoWithTags? = null,
    val trip: TripEntity? = null,
) {
    /**
     * Kondisi cahaya: utamakan EV dari EXIF (kamera belakang), fallback ke sensor lux (depan HP).
     * Null jika keduanya tidak tersedia.
     */
    val lightLevel: ExposureUtil.LightLevel?
        get() {
            val p = item?.photo ?: return null
            ExposureUtil.ev100(p.apertureFNumber, p.exposureTimeSec, p.iso)?.let { return ExposureUtil.levelFromEv(it) }
            return p.lightLux?.let { ExposureUtil.levelFromLux(it) }
        }
}

sealed interface DetailEvent {
    data object Deleted : DetailEvent
    data object NotFound : DetailEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class EntryDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val photoRepository: PhotoRepository,
    private val tripRepository: TripRepository,
) : ViewModel() {

    private val entryId: Long = savedStateHandle[Screen.ARG_ENTRY_ID] ?: Screen.NO_ID

    private val _events = Channel<DetailEvent>(Channel.BUFFERED)
    val events: Flow<DetailEvent> = _events.receiveAsFlow()

    private var deleting = false

    val uiState: StateFlow<EntryDetailUiState> = photoRepository.observeWithTags(entryId)
        .flatMapLatest { item ->
            val tripId = item?.photo?.tripId
            if (item == null) {
                if (!deleting) _events.trySend(DetailEvent.NotFound)
                flowOf(EntryDetailUiState(isLoading = false))
            } else if (tripId == null) {
                flowOf(EntryDetailUiState(isLoading = false, item = item))
            } else {
                tripRepository.observeTrip(tripId).map { EntryDetailUiState(false, item, it?.trip) }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EntryDetailUiState())

    fun delete() {
        val entry = uiState.value.item?.photo ?: return
        deleting = true
        viewModelScope.launch {
            photoRepository.deleteEntry(entry)
            _events.send(DetailEvent.Deleted)
        }
    }
}
