package com.snapmap.app.util

import kotlin.math.roundToInt

/** Mengubah azimuth (0–360°) menjadi 8 mata angin dalam Bahasa Indonesia. */
object DirectionUtil {
    val LABELS = listOf("Utara", "Timur Laut", "Timur", "Tenggara", "Selatan", "Barat Daya", "Barat", "Barat Laut")
    val SHORT = listOf("U", "TL", "T", "TG", "S", "BD", "B", "BL")

    /** Indeks 0..7; tiap mata angin mencakup 45° (Utara = 337,5°–22,5°). */
    fun index(azimuth: Float): Int {
        val normalized = GeoUtil.normalizeDegrees(azimuth.toDouble())
        return ((normalized + 22.5) / 45.0).toInt() % 8
    }

    fun toLabel(azimuth: Float): String = LABELS[index(azimuth)]

    fun toShort(azimuth: Float): String = SHORT[index(azimuth)]

    /** Contoh: "45° Timur Laut" */
    fun format(azimuth: Float): String =
        "${GeoUtil.normalizeDegrees(azimuth.toDouble()).roundToInt() % 360}° ${toLabel(azimuth)}"
}
