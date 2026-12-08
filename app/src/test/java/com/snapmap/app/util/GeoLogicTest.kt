package com.snapmap.app.util

import com.snapmap.app.data.repository.Landmark
import com.snapmap.app.data.repository.LandmarkRepository
import com.snapmap.app.ui.components.map.ClusterItem
import com.snapmap.app.ui.components.map.PhotoClusterer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeoLogicTest {

    @Test
    fun distance_tuguPahlawanToHouseOfSampoerna_isAbout1point3km() {
        // Tugu Pahlawan (-7.2458, 112.7378) → House of Sampoerna (-7.2311, 112.7343)
        val d = GeoUtil.distanceMeters(-7.2458, 112.7378, -7.2311, 112.7343)
        assertTrue("jarak = $d", d in 1500.0..1800.0)
    }

    @Test
    fun bearing_dueNorthAndEast() {
        assertEquals(0.0, GeoUtil.bearingDegrees(0.0, 0.0, 1.0, 0.0), 0.01)
        assertEquals(90.0, GeoUtil.bearingDegrees(0.0, 0.0, 0.0, 1.0), 0.01)
    }

    @Test
    fun qibla_fromSurabaya_isNorthWest() {
        val q = GeoUtil.qiblaBearing(-7.2575, 112.7521)
        assertTrue("kiblat = $q", q in 290.0..298.0)
    }

    @Test
    fun angleDifference_wrapsAround() {
        assertEquals(20.0, GeoUtil.angleDifference(350.0, 10.0), 0.001)
        assertEquals(-20.0, GeoUtil.angleDifference(10.0, 350.0), 0.001)
    }

    @Test
    fun direction_labels() {
        assertEquals("Utara", DirectionUtil.toLabel(0f))
        assertEquals("Utara", DirectionUtil.toLabel(359f))
        assertEquals("Timur Laut", DirectionUtil.toLabel(45f))
        assertEquals("Barat Laut", DirectionUtil.toLabel(294f))
        assertEquals("45° Timur Laut", DirectionUtil.format(45f))
        assertEquals("0° Utara", DirectionUtil.format(-360f))
    }

    @Test
    fun clusterer_groupsNearbyPoints() {
        val items = listOf(
            ClusterItem(1, 0f, 0f),
            ClusterItem(2, 10f, 10f),
            ClusterItem(3, 200f, 200f),
        )
        val groups = PhotoClusterer.cluster(items, radiusPx = 50f)
        assertEquals(2, groups.size)
        assertEquals(setOf(1L, 2L), groups.first { it.size == 2 }.map { it.id }.toSet())
    }

    @Test
    fun clusterer_emptyInput() {
        assertTrue(PhotoClusterer.cluster(emptyList(), 50f).isEmpty())
    }

    @Test
    fun landmarks_nearbySortedByDistance() {
        val list = listOf(
            Landmark("a", "Jauh", -7.2600, 112.7400, ""),
            Landmark("b", "Dekat", -7.2459, 112.7379, ""),
            Landmark("c", "Luar radius", -7.3500, 112.7000, ""),
        )
        val result = LandmarkRepository.nearbyIn(list, -7.2458, 112.7378, 2_000.0)
        assertEquals(listOf("b", "a"), result.map { it.landmark.id })
    }
}
