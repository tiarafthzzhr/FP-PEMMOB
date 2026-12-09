package com.snapmap.app.data.repository

import android.net.Uri
import com.snapmap.app.data.storage.PhotoFileManager
import com.snapmap.app.domain.model.PhotoSource
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Impor foto dari galeri: salin ke penyimpanan aplikasi, baca EXIF (tanggal, GPS, eksposur),
 * lalu simpan sebagai draft agar editor bisa membukanya. Dipakai layar Peta dan halaman Trip.
 */
@Singleton
class GalleryImporter @Inject constructor(
    private val fileManager: PhotoFileManager,
    private val draftStore: CaptureDraftStore,
) {
    /** @return path foto tersimpan untuk dibuka di editor. Melempar exception bila gagal. */
    suspend fun import(uri: Uri): String {
        val exif = fileManager.readExif(uri)
        val saved = fileManager.savePhoto(uri)
        draftStore.put(
            CaptureDraft(
                filePath = saved.filePath,
                thumbnailPath = saved.thumbnailPath,
                takenAt = exif.takenAt ?: System.currentTimeMillis(),
                source = PhotoSource.GALLERY.name,
                latitude = exif.latitude,
                longitude = exif.longitude,
                iso = exif.iso,
                exposureTimeSec = exif.exposureTimeSec,
                apertureFNumber = exif.apertureFNumber,
            )
        )
        return saved.filePath
    }
}
