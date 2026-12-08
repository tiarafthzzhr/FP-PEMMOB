package com.snapmap.app.data.storage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

/** Lokasi file hasil penyimpanan foto. */
data class SavedPhoto(val filePath: String, val thumbnailPath: String)

/** Metadata yang dibaca dari EXIF foto (semua opsional; galeri sering menghapus GPS). */
data class ExifMetadata(
    val latitude: Double? = null,
    val longitude: Double? = null,
    val takenAt: Long? = null,
    val iso: Int? = null,
    val exposureTimeSec: Double? = null,
    val apertureFNumber: Float? = null,
)

/**
 * Menyimpan foto ke internal storage (Bagian 5 spesifikasi):
 * - foto utama di filesDir/photos (sisi terpanjang ≤ 1920 px, JPEG 85)
 * - thumbnail di filesDir/thumbs (sisi terpanjang ≤ 400 px, JPEG 75)
 * - orientasi dibenarkan berdasarkan EXIF. Semua operasi berjalan di Dispatchers.IO.
 */
@Singleton
class PhotoFileManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val photosDir: File get() = File(context.filesDir, "photos").apply { mkdirs() }
    private val thumbsDir: File get() = File(context.filesDir, "thumbs").apply { mkdirs() }
    private val captureDir: File get() = File(context.cacheDir, "capture").apply { mkdirs() }

    /** File sementara untuk output CameraX; setelah itu diproses oleh [savePhoto]. */
    fun createCaptureFile(): File = File(captureDir, newFileName())

    /**
     * Mengompres foto dari [source] (file CameraX atau Uri galeri) lalu membuat thumbnail-nya.
     * @throws IOException jika foto tidak bisa dibaca.
     */
    suspend fun savePhoto(source: Uri): SavedPhoto = withContext(Dispatchers.IO) {
        val rotation = readOrientation(source)
        val full = decodeScaled(source, MAX_FULL_SIDE)?.let { applyOrientation(it, rotation) }
            ?: throw IOException("Foto tidak dapat dibaca: $source")

        val name = newFileName()
        val photoFile = File(photosDir, name)
        val thumbFile = File(thumbsDir, name)
        try {
            writeJpeg(full, photoFile, FULL_QUALITY)
            val thumb = scaleDown(full, MAX_THUMB_SIDE)
            writeJpeg(thumb, thumbFile, THUMB_QUALITY)
            if (thumb !== full) thumb.recycle()
        } catch (e: IOException) {
            photoFile.delete()
            thumbFile.delete()
            throw e
        } finally {
            full.recycle()
        }
        SavedPhoto(photoFile.absolutePath, thumbFile.absolutePath)
    }

    /** Membaca GPS, waktu, dan data eksposur dari EXIF. Tidak pernah melempar exception. */
    suspend fun readExif(source: Uri): ExifMetadata = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(source)?.use { input ->
                val exif = ExifInterface(input)
                val latLong = exif.latLong
                ExifMetadata(
                    latitude = latLong?.getOrNull(0),
                    longitude = latLong?.getOrNull(1),
                    takenAt = parseExifDate(exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
                        ?: parseExifDate(exif.getAttribute(ExifInterface.TAG_DATETIME)),
                    iso = exif.getAttributeInt(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, 0).takeIf { it > 0 },
                    exposureTimeSec = exif.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, 0.0).takeIf { it > 0 },
                    apertureFNumber = exif.getAttributeDouble(ExifInterface.TAG_F_NUMBER, 0.0)
                        .takeIf { it > 0 }?.toFloat(),
                )
            }
        }.getOrNull() ?: ExifMetadata()
    }

    /** Format tanggal EXIF: "yyyy:MM:dd HH:mm:ss" (waktu lokal kamera). */
    private fun parseExifDate(value: String?): Long? = value?.let {
        runCatching { SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).parse(it)?.time }.getOrNull()
    }

    /** Menghapus file foto + thumbnail milik sebuah entri. */
    suspend fun deletePhotoFiles(filePath: String, thumbnailPath: String) = withContext(Dispatchers.IO) {
        File(filePath).delete()
        File(thumbnailPath).delete()
    }

    /** Menghapus file sementara hasil kamera (dipakai saat entri baru dibatalkan). */
    suspend fun deleteFile(path: String) = withContext(Dispatchers.IO) { File(path).delete() }

    /** Untuk "Hapus semua data". */
    suspend fun deleteAll() = withContext(Dispatchers.IO) {
        photosDir.deleteRecursively()
        thumbsDir.deleteRecursively()
        captureDir.deleteRecursively()
    }

    // ---------------------------------------------------------------------------------------

    private fun readOrientation(source: Uri): Int = runCatching {
        context.contentResolver.openInputStream(source)?.use { ExifInterface(it).rotationDegrees }
    }.getOrNull() ?: 0

    /** Decode hemat memori: baca ukuran dulu, lalu decode dengan inSampleSize, baru skala presisi. */
    private fun decodeScaled(source: Uri, maxSide: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val options = BitmapFactory.Options().apply {
            inSampleSize = ImageSizing.inSampleSize(bounds.outWidth, bounds.outHeight, maxSide)
        }
        val decoded = context.contentResolver.openInputStream(source)?.use {
            BitmapFactory.decodeStream(it, null, options)
        } ?: return null
        val scaled = scaleDown(decoded, maxSide)
        if (scaled !== decoded) decoded.recycle()
        return scaled
    }

    private fun scaleDown(bitmap: Bitmap, maxSide: Int): Bitmap {
        val (w, h) = ImageSizing.fitWithin(bitmap.width, bitmap.height, maxSide)
        return if (w == bitmap.width && h == bitmap.height) bitmap
        else Bitmap.createScaledBitmap(bitmap, w, h, true)
    }

    private fun applyOrientation(bitmap: Bitmap, degrees: Int): Bitmap {
        if (degrees == 0) return bitmap
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }

    private fun writeJpeg(bitmap: Bitmap, file: File, quality: Int) {
        FileOutputStream(file).use { out ->
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)) {
                throw IOException("Gagal menulis JPEG: ${file.name}")
            }
        }
    }

    /** Format: SNAP_yyyyMMdd_HHmmss_<random4>.jpg */
    private fun newFileName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val random = Random.nextInt(0, 10_000).toString().padStart(4, '0')
        return "SNAP_${stamp}_$random.jpg"
    }

    companion object {
        const val MAX_FULL_SIDE = 1920
        const val MAX_THUMB_SIDE = 400
        const val FULL_QUALITY = 85
        const val THUMB_QUALITY = 75
    }
}

/** Perhitungan ukuran gambar (fungsi murni, mudah diuji). */
object ImageSizing {
    /** Ukuran baru agar sisi terpanjang ≤ [maxSide], rasio tetap. Gambar kecil tidak diperbesar. */
    fun fitWithin(width: Int, height: Int, maxSide: Int): Pair<Int, Int> {
        val longest = maxOf(width, height)
        if (longest <= maxSide) return width to height
        val scale = maxSide.toFloat() / longest
        return maxOf(1, Math.round(width * scale)) to maxOf(1, Math.round(height * scale))
    }

    /** Pangkat dua terbesar sehingga hasil decode masih ≥ [maxSide] (agar kualitas tidak turun). */
    fun inSampleSize(width: Int, height: Int, maxSide: Int): Int {
        var sample = 1
        val longest = maxOf(width, height)
        while (longest / (sample * 2) >= maxSide) sample *= 2
        return sample
    }
}
