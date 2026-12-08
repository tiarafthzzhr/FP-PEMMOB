package com.snapmap.app.util

import com.snapmap.app.data.local.entity.PhotoEntryEntity
import com.snapmap.app.ui.screens.stats.StatsCalculator
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class StatsTest {
    private fun at(month: Int, day: Int = 10): Long =
        Calendar.getInstance().apply { set(2026, month, day, 12, 0, 0) }.timeInMillis

    @Test
    fun monthlyCounts_lastSixMonths() {
        val now = at(Calendar.DECEMBER, 5)
        val result = StatsCalculator.monthlyCounts(listOf(at(Calendar.DECEMBER), at(Calendar.DECEMBER), at(Calendar.OCTOBER), at(Calendar.JANUARY)), now)
        assertEquals(6, result.size)
        assertEquals(2, result.last().count)       // Desember
        assertEquals(1, result[result.size - 3].count) // Oktober
        assertEquals(3, result.sumOf { it.count })  // Januari di luar rentang
    }

    @Test
    fun directionHistogram_countsPerSector() {
        fun p(az: Float?) = PhotoEntryEntity(filePath = "f", thumbnailPath = "t", takenAt = 0, source = "CAMERA", azimuthDegrees = az)
        val h = StatsCalculator.directionHistogram(listOf(p(0f), p(350f), p(90f), p(null)))
        assertEquals(2, h[0])
        assertEquals(1, h[2])
        assertEquals(3, h.sum())
    }
}
