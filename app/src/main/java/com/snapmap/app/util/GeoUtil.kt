package com.snapmap.app.util

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Perhitungan geografis sederhana (fungsi murni, mudah diuji). */
object GeoUtil {
    private const val EARTH_RADIUS_M = 6_371_000.0

    /** Koordinat Ka'bah, Makkah (untuk arah kiblat). */
    const val KAABA_LAT = 21.4225
    const val KAABA_LNG = 39.8262

    /** Jarak dua titik (meter) dengan rumus haversine. */
    fun distanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2) * sin(dLng / 2)
        return 2 * EARTH_RADIUS_M * atan2(sqrt(a), sqrt(1 - a))
    }

    /** Arah (bearing) dari titik 1 ke titik 2 dalam derajat 0–360 (0 = Utara, searah jarum jam). */
    fun bearingDegrees(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val dLng = Math.toRadians(lng2 - lng1)
        val y = sin(dLng) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLng)
        return normalizeDegrees(Math.toDegrees(atan2(y, x)))
    }

    /** Arah kiblat dari posisi pengguna. Dari Surabaya hasilnya sekitar 294° (Barat Laut). */
    fun qiblaBearing(lat: Double, lng: Double): Double = bearingDegrees(lat, lng, KAABA_LAT, KAABA_LNG)

    fun normalizeDegrees(deg: Double): Double = ((deg % 360) + 360) % 360

    /** Selisih sudut terkecil (−180..180), mis. antara 350° dan 10° = 20°. */
    fun angleDifference(a: Double, b: Double): Double {
        var d = normalizeDegrees(b - a)
        if (d > 180) d -= 360
        return d
    }
}
