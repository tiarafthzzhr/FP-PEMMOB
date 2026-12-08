package com.snapmap.app.util

import kotlin.math.ln

/**
 * Exposure Value (EV) dari data EXIF kamera.
 *
 * Kenapa perlu: sensor cahaya (lux) ada di bagian DEPAN HP, sedangkan kamera di BELAKANG,
 * jadi lux tidak selalu mewakili cahaya objek yang difoto. EV dihitung dari setelan kamera
 * saat memotret sehingga lebih jujur menggambarkan terang-gelapnya pemandangan.
 *
 * Rumus (dinormalisasi ke ISO 100): EV100 = log2(N² / t) − log2(ISO / 100)
 *   N = f-number (aperture), t = exposure time (detik), ISO = sensitivitas sensor.
 */
object ExposureUtil {

    fun ev100(fNumber: Float?, exposureTimeSec: Double?, iso: Int?): Double? {
        if (fNumber == null || exposureTimeSec == null || iso == null) return null
        if (fNumber <= 0f || exposureTimeSec <= 0.0 || iso <= 0) return null
        val n = fNumber.toDouble()
        return log2(n * n / exposureTimeSec) - log2(iso / 100.0)
    }

    /** Kategori kasar untuk ditampilkan ke pengguna. */
    enum class LightLevel { DIM, NORMAL, BRIGHT }

    /** EV100 < 7 ≈ dalam ruangan/malam, 7–12 ≈ mendung/teduh, > 12 ≈ siang cerah. */
    fun levelFromEv(ev100: Double): LightLevel = when {
        ev100 < 7.0 -> LightLevel.DIM
        ev100 <= 12.0 -> LightLevel.NORMAL
        else -> LightLevel.BRIGHT
    }

    /** Kategori dari lux (fallback bila EV tidak tersedia): redup < 50, terang > 1000. */
    fun levelFromLux(lux: Float): LightLevel = when {
        lux < 50f -> LightLevel.DIM
        lux <= 1000f -> LightLevel.NORMAL
        else -> LightLevel.BRIGHT
    }

    private fun log2(x: Double): Double = ln(x) / ln(2.0)
}
