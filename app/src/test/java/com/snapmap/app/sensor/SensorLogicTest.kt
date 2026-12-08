package com.snapmap.app.sensor

import com.snapmap.app.data.preferences.StepState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SensorLogicTest {

    @Test
    fun angleSmoother_handlesWrapAroundNorth() {
        val s = AngleSmoother(alpha = 0.5f)
        s.update(350f)
        val result = s.update(10f)
        // Rata-rata yang benar di sekitar 0°, BUKAN 180°
        assertTrue("hasil = $result", result < 5f || result > 355f)
    }

    @Test
    fun stepTracker_newTripSetsBaseline() {
        val r = StepTracker.onCounter(StepState(), tripId = 7, value = 10_000f, lastTotal = 0)
        assertEquals(0, r.tripSteps)
        assertEquals(10_000f, r.state.baseline)
        val next = StepTracker.onCounter(r.state, 7, 10_250f, 0)
        assertEquals(250, next.tripSteps)
    }

    @Test
    fun stepTracker_rebootKeepsPreviousSteps() {
        val state = StepState(tripId = 7, baseline = 10_000f, accumulated = 0)
        // HP restart: counter mulai dari kecil lagi
        val r = StepTracker.onCounter(state, 7, 30f, lastTotal = 1_200)
        assertEquals(1_230, r.tripSteps)
        val next = StepTracker.onCounter(r.state, 7, 100f, lastTotal = 1_230)
        assertEquals(1_300, next.tripSteps)
    }

    @Test
    fun stepTracker_detectorCountsOnePerEvent() {
        var state = StepState()
        repeat(3) { state = StepTracker.onDetector(state, 1, 0).state }
        assertEquals(3, state.accumulated)
    }

    @Test
    fun shake_thresholdAndDebounce() {
        val logic = ShakeLogic()
        assertFalse(logic.onAccel(0f, 0f, 9.8f, 0))          // diam (1 g)
        assertTrue(logic.onAccel(30f, 0f, 9.8f, 2_000))       // goyang kuat
        assertFalse(logic.onAccel(30f, 0f, 9.8f, 2_500))      // masih dalam jeda 1 detik
        assertTrue(logic.onAccel(30f, 0f, 9.8f, 3_100))
    }

    @Test
    fun autoTheme_hysteresis() {
        assertTrue(AutoThemeLogic.isDark(5f, currentlyDark = false))
        assertFalse(AutoThemeLogic.isDark(50f, currentlyDark = true))
        assertTrue(AutoThemeLogic.isDark(20f, currentlyDark = true))
        assertFalse(AutoThemeLogic.isDark(20f, currentlyDark = false))
    }

    @Test
    fun reminderPolicy() {
        val now = 10_000_000L
        assertTrue(NewPlaceReminderPolicy.shouldRemind(600.0, now - 20 * 60_000, null, now))
        assertFalse(NewPlaceReminderPolicy.shouldRemind(300.0, now - 20 * 60_000, null, now))
        assertFalse(NewPlaceReminderPolicy.shouldRemind(600.0, now - 5 * 60_000, null, now))
        assertFalse(NewPlaceReminderPolicy.shouldRemind(600.0, now - 20 * 60_000, now - 10 * 60_000, now))
    }

    @Test
    fun viewCone_facing() {
        // Foto di Tugu Pahlawan menghadap Utara (0°), FOV 66°
        val lat = -7.2458
        val lng = 112.7378
        assertTrue(ViewConeUtil.isFacing(lat, lng, 0f, 66f, lat + 0.005, lng))          // tepat di utara
        assertFalse(ViewConeUtil.isFacing(lat, lng, 0f, 66f, lat - 0.005, lng))         // di selatan
        assertFalse(ViewConeUtil.isFacing(lat, lng, 0f, 66f, lat + 0.005, lng + 0.005)) // timur laut 45° > 33°
        assertFalse(ViewConeUtil.isFacing(lat, lng, 0f, 66f, lat + 0.1, lng))           // terlalu jauh
    }
}
