package com.snapmap.app.ai

import android.content.Context
import android.graphics.BitmapFactory
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.snapmap.app.data.repository.TagInput
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pelabelan gambar ON-DEVICE dengan ML Kit (tanpa internet, gratis).
 * Hanya label dengan confidence ≥ 0,7 yang dipakai, maksimal 5 label, lalu diterjemahkan ke Bahasa Indonesia.
 */
@Singleton
class ImageLabelerHelper @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val labeler by lazy {
        ImageLabeling.getClient(ImageLabelerOptions.Builder().setConfidenceThreshold(MIN_CONFIDENCE).build())
    }

    /** Mengembalikan daftar tag AI; daftar kosong jika gagal (tidak pernah melempar exception). */
    suspend fun label(photoPath: String): List<TagInput> = runCatching {
        // Decode thumbnail-size bitmap agar hemat memori; ML Kit cukup dengan resolusi kecil
        val bitmap = withContext(Dispatchers.IO) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(photoPath, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 640) sample *= 2
            BitmapFactory.decodeFile(photoPath, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return emptyList()
        val labels = labeler.process(InputImage.fromBitmap(bitmap, 0)).await()
        bitmap.recycle()
        selectTags(labels.map { it.text to it.confidence })
    }.getOrDefault(emptyList())

    companion object {
        const val MIN_CONFIDENCE = 0.7f
        const val MAX_TAGS = 5

        /** Filter confidence, urutkan, ambil 5 teratas, terjemahkan, buang duplikat. */
        fun selectTags(labels: List<Pair<String, Float>>): List<TagInput> =
            labels.filter { it.second >= MIN_CONFIDENCE }
                .sortedByDescending { it.second }
                .map { TagInput(LabelTranslator.translate(it.first), isAiGenerated = true, confidence = it.second) }
                .distinctBy { it.name }
                .take(MAX_TAGS)
    }
}
