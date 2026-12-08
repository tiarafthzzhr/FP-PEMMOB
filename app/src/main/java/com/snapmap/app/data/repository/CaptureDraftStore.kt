package com.snapmap.app.data.repository

import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Metadata yang dikumpulkan "dalam satu momen" saat shutter ditekan (Bagian 6.3),
 * menunggu dilengkapi pengguna di Editor Entry.
 */
data class CaptureDraft(
    val filePath: String,
    val thumbnailPath: String,
    val takenAt: Long,
    val source: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val accuracyMeters: Float? = null,
    val azimuthDegrees: Float? = null,
    val lightLux: Float? = null,
    val iso: Int? = null,
    val exposureTimeSec: Double? = null,
    val apertureFNumber: Float? = null,
)

/**
 * Penampung draft sementara di memori, dengan kunci = path foto (argumen route `photoPath`).
 * Dipilih agar route tetap sederhana `entry_editor?photoPath=...` (lihat README, Catatan Keputusan).
 */
@Singleton
class CaptureDraftStore @Inject constructor() {
    private val drafts = ConcurrentHashMap<String, CaptureDraft>()

    fun put(draft: CaptureDraft) {
        drafts[draft.filePath] = draft
    }

    fun get(photoPath: String): CaptureDraft? = drafts[photoPath]

    fun remove(photoPath: String) {
        drafts.remove(photoPath)
    }
}
