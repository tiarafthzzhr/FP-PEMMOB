package com.snapmap.app.domain.model

/** Mood entri jurnal. Disimpan di database sebagai [name]. */
enum class Mood(val emoji: String) {
    SENANG("😄"),
    SANTAI("😌"),
    TAKJUB("🤩"),
    LELAH("😮‍💨"),
    SEDIH("😢");

    companion object {
        fun fromKey(key: String?): Mood? = entries.firstOrNull { it.name == key }
    }
}

/** Asal foto. Disimpan di kolom photo_entries.source. */
enum class PhotoSource { CAMERA, GALLERY }

/** Mode tema aplikasi (Pengaturan). AUTO = mengikuti sensor cahaya. */
enum class ThemeMode { LIGHT, DARK, SYSTEM, AUTO }

/** Gaya bahasa caption Gemini (Paket A). */
enum class CaptionStyle { FORMAL, SANTAI, SUROBOYOAN }
