package com.snapmap.app.ui.screens.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.snapmap.app.data.local.entity.PhotoEntryEntity
import com.snapmap.app.data.local.relation.TagWithCount
import com.snapmap.app.data.repository.PhotoRepository
import com.snapmap.app.data.repository.StampRepository
import com.snapmap.app.data.repository.TripRepository
import com.snapmap.app.util.DateFormatter
import com.snapmap.app.util.DirectionUtil
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import javax.inject.Inject

data class MonthCount(val label: String, val count: Int)

data class StatsUiState(
    val isLoading: Boolean = true,
    val photoCount: Int = 0,
    val tripCount: Int = 0,
    val totalSteps: Int = 0,
    val months: List<MonthCount> = emptyList(),
    val topTags: List<TagWithCount> = emptyList(),
    /** Jumlah foto per 8 mata angin (indeks sesuai DirectionUtil.LABELS). */
    val directionCounts: List<Int> = List(8) { 0 },
    val stampCount: Int = 0,
    val landmarkCount: Int = 0,
) {
    val distanceKm: Double get() = DateFormatter.stepsToKm(totalSteps)
    val favoriteDirection: Int? get() = directionCounts.withIndex().maxByOrNull { it.value }?.takeIf { it.value > 0 }?.index
    val isEmpty: Boolean get() = photoCount == 0 && tripCount == 0
}

@HiltViewModel
class StatsViewModel @Inject constructor(
    photoRepository: PhotoRepository,
    tripRepository: TripRepository,
    stampRepository: StampRepository,
) : ViewModel() {

    val uiState: StateFlow<StatsUiState> = combine(
        photoRepository.observeAll(),
        tripRepository.observeAll(),
        photoRepository.observeTagsWithCount(),
        stampRepository.observeCollected(),
        flow { emit(stampRepository.allLandmarks().size) },
    ) { photos, trips, tags, stamps, landmarkTotal ->
        StatsUiState(
            isLoading = false,
            photoCount = photos.size,
            tripCount = trips.size,
            totalSteps = trips.sumOf { it.totalSteps },
            months = StatsCalculator.monthlyCounts(photos.map { it.takenAt }, System.currentTimeMillis()),
            topTags = tags.take(5),
            directionCounts = StatsCalculator.directionHistogram(photos),
            stampCount = stamps.size,
            landmarkCount = landmarkTotal,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatsUiState())
}

/** Perhitungan statistik murni (mudah diuji). */
object StatsCalculator {
    private val monthFormat = SimpleDateFormat("MMM", Locale.forLanguageTag("id-ID"))

    /** Jumlah foto per bulan untuk [months] bulan terakhir (termasuk bulan ini), urut lama → baru. */
    fun monthlyCounts(times: List<Long>, now: Long, months: Int = 6): List<MonthCount> {
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val keys = (months - 1 downTo 0).map { back ->
            val c = cal.clone() as Calendar
            c.add(Calendar.MONTH, -back)
            c.get(Calendar.YEAR) * 12 + c.get(Calendar.MONTH) to monthFormat.format(Date(c.timeInMillis))
        }
        val counts = times.groupingBy { t ->
            val c = Calendar.getInstance().apply { timeInMillis = t }
            c.get(Calendar.YEAR) * 12 + c.get(Calendar.MONTH)
        }.eachCount()
        return keys.map { (key, label) -> MonthCount(label, counts[key] ?: 0) }
    }

    fun directionHistogram(photos: List<PhotoEntryEntity>): List<Int> {
        val counts = IntArray(8)
        photos.forEach { p -> p.azimuthDegrees?.let { counts[DirectionUtil.index(it)]++ } }
        return counts.toList()
    }
}
