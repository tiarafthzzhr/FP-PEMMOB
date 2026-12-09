package com.snapmap.app.ui.screens.trips

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.snapmap.app.data.local.entity.TripEntity
import com.snapmap.app.data.local.entity.isActive
import com.snapmap.app.data.local.relation.photosByTime
import com.snapmap.app.data.repository.ActiveTripExistsException
import com.snapmap.app.data.repository.StampRepository
import com.snapmap.app.data.repository.TripRepository
import com.snapmap.app.service.TripServiceController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Data satu kartu trip di daftar. */
data class TripCard(
    val trip: TripEntity,
    val photoCount: Int,
    val coverPath: String?,
) {
    val isActive: Boolean get() = trip.isActive
}

data class TripsUiState(
    val isLoading: Boolean = true,
    val trips: List<TripCard> = emptyList(),
    val stampCount: Int = 0,
    val landmarkCount: Int = 0,
) {
    val hasActiveTrip: Boolean get() = trips.any { it.isActive }
}

sealed interface TripsEvent {
    data class Started(val tripId: Long) : TripsEvent
    data class ActiveExists(val title: String) : TripsEvent
    data object Failed : TripsEvent
}

@HiltViewModel
class TripsViewModel @Inject constructor(
    private val tripRepository: TripRepository,
    stampRepository: StampRepository,
    private val serviceController: TripServiceController,
) : ViewModel() {

    private val _events = Channel<TripsEvent>(Channel.BUFFERED)
    val events: Flow<TripsEvent> = _events.receiveAsFlow()

    private val landmarkCount = kotlinx.coroutines.flow.flow { emit(stampRepository.allLandmarks().size) }

    val uiState: StateFlow<TripsUiState> = combine(
        tripRepository.observeAllWithPhotos(),
        stampRepository.observeCollected(),
        landmarkCount,
    ) { list, stamps, total ->
        TripsUiState(
            isLoading = false,
            trips = list.map { twp ->
                val sorted = twp.photosByTime
                // Sampul: foto pilihan pengguna, jika tidak ada pakai foto pertama
                val cover = sorted.firstOrNull { it.id == twp.trip.coverPhotoId } ?: sorted.firstOrNull()
                TripCard(twp.trip, sorted.size, cover?.thumbnailPath)
            },
            stampCount = stamps.size,
            landmarkCount = total,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TripsUiState())

    /** [endActiveFirst] = trip yang masih aktif diakhiri dulu (pengguna sudah konfirmasi). */
    fun startTrip(title: String, description: String, endActiveFirst: Boolean = false) {
        viewModelScope.launch {
            if (endActiveFirst) {
                uiState.value.trips.firstOrNull { it.trip.isActive }?.let { active ->
                    tripRepository.endTrip(active.trip.id)
                    serviceController.stop()
                }
            }
            tripRepository.startTrip(title, description)
                .onSuccess { id ->
                    serviceController.start()
                    _events.send(TripsEvent.Started(id))
                }
                .onFailure { e ->
                    _events.send(
                        if (e is ActiveTripExistsException) TripsEvent.ActiveExists(e.activeTrip.title) else TripsEvent.Failed
                    )
                }
        }
    }

    fun delete(trip: TripEntity) {
        viewModelScope.launch {
            if (trip.isActive) serviceController.stop()
            tripRepository.delete(trip)
        }
    }
}
