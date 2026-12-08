package com.snapmap.app.util

import com.snapmap.app.data.local.entity.PhotoEntryEntity
import com.snapmap.app.ui.screens.tripdetail.TripDetailViewModel
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class TripLogicTest {

    private fun photo(id: Long, day: Int, hour: Int): PhotoEntryEntity {
        val cal = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, day, hour, 0, 0) }
        return PhotoEntryEntity(id = id, filePath = "f$id", thumbnailPath = "t$id", takenAt = cal.timeInMillis, source = "CAMERA")
    }

    @Test
    fun groupByDay_splitsPhotosPerCalendarDay() {
        val photos = listOf(photo(1, 5, 8), photo(2, 5, 21), photo(3, 6, 9))
        val groups = TripDetailViewModel.groupByDay(photos)
        assertEquals(2, groups.size)
        assertEquals(listOf(1L, 2L), groups[0].photos.map { it.id })
        assertEquals(listOf(3L), groups[1].photos.map { it.id })
    }

    @Test
    fun duration_format() {
        assertEquals("12 m", DateFormatter.duration(12 * 60_000L))
        assertEquals("2 j 15 m", DateFormatter.duration((2 * 60 + 15) * 60_000L))
        assertEquals("1 h 3 j", DateFormatter.duration(27 * 3_600_000L))
    }

    @Test
    fun stepsToKm_usesStepLength() {
        assertEquals(8.4, DateFormatter.stepsToKm(12_000), 0.001)
    }
}
