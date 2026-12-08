package com.snapmap.app

import com.snapmap.app.data.repository.LatLng
import com.snapmap.app.data.repository.RouteMath
import org.junit.Assert.assertEquals
import org.junit.Test

class RouteMathTest {
    private val points = (0 until 60).map { LatLng(-7.0 - it * 0.001, 112.0 + it * 0.001) }

    @Test
    fun sampleKeepsFirstAndLastAndLimit() {
        val sampled = RouteMath.sampleWaypoints(points, 25)
        assertEquals(25, sampled.size)
        assertEquals(points.first(), sampled.first())
        assertEquals(points.last(), sampled.last())
    }

    @Test
    fun sampleReturnsAllWhenUnderLimit() {
        val few = points.take(5)
        assertEquals(few, RouteMath.sampleWaypoints(few, 25))
    }

    @Test
    fun osrmCoordinatesAreLngLat() {
        val s = RouteMath.toOsrmCoordinates(listOf(LatLng(-7.2459, 112.7378), LatLng(-7.25, 112.75)))
        assertEquals("112.737800,-7.245900;112.750000,-7.250000", s)
    }
}
