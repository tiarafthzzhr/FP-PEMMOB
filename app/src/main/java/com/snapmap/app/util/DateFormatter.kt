package com.snapmap.app.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Format tanggal/jam dalam Bahasa Indonesia. */
object DateFormatter {
    private val indonesian: Locale = Locale.forLanguageTag("id-ID")

    /** Contoh: "Sabtu, 5 Des 2026 • 14.32" */
    fun full(millis: Long): String =
        SimpleDateFormat("EEEE, d MMM yyyy '•' HH.mm", indonesian).format(Date(millis))

    /** Contoh: "5 Des 2026" */
    fun date(millis: Long): String = SimpleDateFormat("d MMM yyyy", indonesian).format(Date(millis))

    /** Contoh: "Sabtu, 5 Desember 2026" (judul grup timeline). */
    fun dayLabel(millis: Long): String = SimpleDateFormat("EEEE, d MMMM yyyy", indonesian).format(Date(millis))

    /** Contoh: "14.32" */
    fun time(millis: Long): String = SimpleDateFormat("HH.mm", indonesian).format(Date(millis))

    /** Contoh: "-7.24580, 112.73780" */
    fun coordinates(lat: Double, lng: Double): String = String.format(Locale.US, "%.5f, %.5f", lat, lng)

    /** Durasi singkat, contoh: "2 j 15 m" atau "12 m". */
    fun duration(millis: Long): String {
        val totalMinutes = (millis.coerceAtLeast(0) / 60_000)
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return when {
            hours >= 24 -> "${hours / 24} h ${hours % 24} j"
            hours > 0 -> "$hours j $minutes m"
            else -> "$minutes m"
        }
    }

    /** Rentang tanggal trip, contoh: "5 Des 2026 – 7 Des 2026" atau satu tanggal jika sama hari. */
    fun range(start: Long, end: Long?): String {
        val s = date(start)
        if (end == null) return s
        val e = date(end)
        return if (s == e) s else "$s – $e"
    }

    /** Estimasi jarak jalan kaki dari langkah (langkah × 0,7 m), dalam km. */
    fun stepsToKm(steps: Int): Double = steps * STEP_LENGTH_M / 1000.0

    fun km(steps: Int): String = String.format(indonesian, "%.1f km", stepsToKm(steps))

    const val STEP_LENGTH_M = 0.7
}
