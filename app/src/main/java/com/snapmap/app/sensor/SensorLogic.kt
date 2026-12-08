package com.snapmap.app.sensor

import com.snapmap.app.data.preferences.StepState
import com.snapmap.app.util.GeoUtil
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Logika sensor yang murni (tanpa Android) agar mudah diuji unit test.
 */

/**
 * Low-pass filter untuk sudut kompas. Tidak boleh merata-rata derajat langsung
 * (rata-rata 350° dan 10° = 180°, salah!), jadi yang dihaluskan adalah komponen sin & cos-nya.
 */
class AngleSmoother(private val alpha: Float = 0.15f) {
    private var sinAvg = 0.0
    private var cosAvg = 0.0
    private var initialized = false

    fun update(degrees: Float): Float {
        val rad = Math.toRadians(degrees.toDouble())
        if (!initialized) {
            sinAvg = sin(rad); cosAvg = cos(rad); initialized = true
        } else {
            sinAvg += alpha * (sin(rad) - sinAvg)
            cosAvg += alpha * (cos(rad) - cosAvg)
        }
        return GeoUtil.normalizeDegrees(Math.toDegrees(atan2(sinAvg, cosAvg))).toFloat()
    }

    fun reset() { initialized = false }
}

/**
 * Penghitung langkah trip dari TYPE_STEP_COUNTER (nilai kumulatif sejak HP terakhir dinyalakan).
 * Langkah trip = accumulated + (nilaiSensor − baseline).
 */
object StepTracker {
    data class Result(val state: StepState, val tripSteps: Int)

    /**
     * @param lastTotal langkah trip terakhir yang tersimpan (dipakai jika counter ter-reset karena reboot)
     */
    fun onCounter(state: StepState, tripId: Long, value: Float, lastTotal: Int): Result {
        // Trip baru / state milik trip lain → mulai baseline dari nilai sekarang
        if (state.tripId != tripId || state.baseline == StepState.NO_BASELINE) {
            val fresh = StepState(tripId, value, if (state.tripId == tripId) state.accumulated else lastTotal)
            return Result(fresh, fresh.accumulated)
        }
        // Nilai lebih kecil dari baseline → HP habis restart, counter mulai lagi dari 0
        if (value < state.baseline) {
            val reset = StepState(tripId, 0f, lastTotal)
            return Result(reset, lastTotal + value.toInt())
        }
        return Result(state, state.accumulated + (value - state.baseline).toInt())
    }

    /** Fallback TYPE_STEP_DETECTOR: setiap event = 1 langkah. */
    fun onDetector(state: StepState, tripId: Long, lastTotal: Int): Result {
        val base = if (state.tripId == tripId) state.accumulated else lastTotal
        val next = StepState(tripId, StepState.NO_BASELINE, base + 1)
        return Result(next, next.accumulated)
    }
}

/** Deteksi goyangan: gaya-G > 2,7 dengan jeda minimal 1 detik antar-goyangan. */
class ShakeLogic(
    private val thresholdG: Float = 2.7f,
    private val debounceMs: Long = 1_000,
) {
    private var lastShake = 0L

    /** x, y, z dalam m/s² dari accelerometer. */
    fun onAccel(x: Float, y: Float, z: Float, nowMs: Long): Boolean {
        val g = 9.80665f
        val gForce = sqrt((x / g) * (x / g) + (y / g) * (y / g) + (z / g) * (z / g))
        if (gForce > thresholdG && nowMs - lastShake > debounceMs) {
            lastShake = nowMs
            return true
        }
        return false
    }
}

/**
 * Tema otomatis dari sensor cahaya dengan histeresis agar tidak berkedip:
 * gelap jika < 10 lux, terang jika > 30 lux, di antaranya pertahankan tema sebelumnya.
 */
object AutoThemeLogic {
    const val DARK_BELOW_LUX = 10f
    const val LIGHT_ABOVE_LUX = 30f

    fun isDark(lux: Float, currentlyDark: Boolean): Boolean = when {
        lux < DARK_BELOW_LUX -> true
        lux > LIGHT_ABOVE_LUX -> false
        else -> currentlyDark
    }
}

/**
 * Pengingat tempat baru: kirim notifikasi jika pengguna sudah ≥ 500 m dari foto terakhir,
 * belum memotret ≥ 15 menit, dan pengingat terakhir ≥ 30 menit lalu.
 */
object NewPlaceReminderPolicy {
    const val MIN_DISTANCE_M = 500.0
    const val MIN_SINCE_PHOTO_MS = 15 * 60_000L
    const val MIN_SINCE_REMINDER_MS = 30 * 60_000L

    fun shouldRemind(
        distanceFromLastPhotoM: Double?,
        lastPhotoAt: Long?,
        lastReminderAt: Long?,
        now: Long,
    ): Boolean {
        val farEnough = distanceFromLastPhotoM == null || distanceFromLastPhotoM >= MIN_DISTANCE_M
        val quietEnough = lastPhotoAt == null || now - lastPhotoAt >= MIN_SINCE_PHOTO_MS
        val notSpammy = lastReminderAt == null || now - lastReminderAt >= MIN_SINCE_REMINDER_MS
        return farEnough && quietEnough && notSpammy
    }
}

/** "Foto mana yang menghadap titik ini?" — memakai azimuth + field of view kamera. */
object ViewConeUtil {
    const val MAX_DISTANCE_M = 3_000.0

    fun isFacing(
        photoLat: Double, photoLng: Double, azimuth: Float, fovDegrees: Float,
        targetLat: Double, targetLng: Double, maxDistanceM: Double = MAX_DISTANCE_M,
    ): Boolean {
        val distance = GeoUtil.distanceMeters(photoLat, photoLng, targetLat, targetLng)
        if (distance > maxDistanceM) return false
        if (distance < 15) return true // titik praktis di posisi foto
        val bearing = GeoUtil.bearingDegrees(photoLat, photoLng, targetLat, targetLng)
        return kotlin.math.abs(GeoUtil.angleDifference(azimuth.toDouble(), bearing)) <= fovDegrees / 2.0
    }
}
