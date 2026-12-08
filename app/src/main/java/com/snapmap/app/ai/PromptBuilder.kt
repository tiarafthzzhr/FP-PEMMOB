package com.snapmap.app.ai

import com.snapmap.app.domain.model.CaptionStyle

/** Data konteks satu foto untuk prompt caption. */
data class CaptionContext(
    val placeName: String?,
    val nearbyLandmarks: List<String>,
    val takenAtText: String,
    val directionText: String?,
    val moodText: String?,
    val tags: List<String>,
    val userNote: String?,
)

/** Ringkasan satu entri untuk prompt cerita trip. */
data class TripEntryContext(
    val timeText: String,
    val title: String?,
    val placeName: String?,
    val note: String?,
    val moodText: String?,
)

/**
 * Menyusun prompt Gemini. Output diminta berupa JSON agar mudah di-parse;
 * landmark terdekat ikut disebut supaya caption "paham" konteks lokasi di Surabaya (Paket A).
 */
object PromptBuilder {

    private fun styleInstruction(style: CaptionStyle): String = when (style) {
        CaptionStyle.FORMAL -> "Gunakan Bahasa Indonesia baku dan sopan, seperti tulisan jurnal perjalanan di majalah."
        CaptionStyle.SANTAI -> "Gunakan Bahasa Indonesia santai dan hangat, seperti caption media sosial anak muda. Boleh 1 emoji."
        CaptionStyle.SUROBOYOAN -> "Gunakan gaya bahasa Suroboyoan yang akrab dan lucu (contoh kata: rek, cak, ning, koyok, mangan, sumpek), tetap sopan dan mudah dimengerti. Boleh 1 emoji."
    }

    fun caption(ctx: CaptionContext, style: CaptionStyle): String = buildString {
        appendLine("Kamu adalah penulis jurnal perjalanan. Lihat foto ini lalu tulis judul dan catatan singkat untuk jurnal perjalanan di Surabaya.")
        appendLine(styleInstruction(style))
        appendLine()
        appendLine("Konteks foto:")
        ctx.placeName?.let { appendLine("- Lokasi: $it") }
        if (ctx.nearbyLandmarks.isNotEmpty()) appendLine("- Landmark terdekat: ${ctx.nearbyLandmarks.joinToString()}")
        appendLine("- Waktu: ${ctx.takenAtText}")
        ctx.directionText?.let { appendLine("- Kamera menghadap: $it") }
        ctx.moodText?.let { appendLine("- Perasaan: $it") }
        if (ctx.tags.isNotEmpty()) appendLine("- Objek terdeteksi: ${ctx.tags.joinToString()}")
        ctx.userNote?.takeIf { it.isNotBlank() }?.let { appendLine("- Catatan pengguna (kembangkan): $it") }
        appendLine()
        appendLine("Aturan: judul maksimal 6 kata; catatan 2–3 kalimat; jangan mengarang fakta sejarah yang tidak ada di konteks.")
        append("""Balas HANYA dengan JSON: {"title": "...", "note": "..."}""")
    }

    fun tripSummary(title: String, dateRange: String, steps: Int, entries: List<TripEntryContext>, style: CaptionStyle): String = buildString {
        appendLine("Rangkum perjalanan berikut menjadi cerita pendek yang enak dibaca (1 paragraf, 4–6 kalimat).")
        appendLine(styleInstruction(style))
        appendLine()
        appendLine("Trip: $title ($dateRange), total $steps langkah.")
        appendLine("Momen (urut waktu):")
        entries.take(30).forEachIndexed { i, e ->
            append("${i + 1}. ${e.timeText}")
            e.placeName?.let { append(" di $it") }
            e.title?.let { append(" — $it") }
            e.moodText?.let { append(" (perasaan: $it)") }
            e.note?.takeIf { it.isNotBlank() }?.let { append(": ${it.take(200)}") }
            appendLine()
        }
        appendLine()
        appendLine("Jangan mengarang tempat yang tidak disebut.")
        append("""Balas HANYA dengan JSON: {"summary": "..."}""")
    }
}
