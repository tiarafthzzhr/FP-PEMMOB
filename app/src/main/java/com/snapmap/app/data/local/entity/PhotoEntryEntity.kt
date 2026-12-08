package com.snapmap.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Satu entri jurnal = satu foto + seluruh metadata sensornya.
 * Foto boleh tanpa trip (tripId null); jika trip dihapus, tripId otomatis menjadi null.
 */
@Entity(
    tableName = "photo_entries",
    foreignKeys = [
        ForeignKey(
            entity = TripEntity::class,
            parentColumns = ["id"],
            childColumns = ["tripId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("tripId"), Index("takenAt")],
)
data class PhotoEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tripId: Long? = null,
    val filePath: String,
    val thumbnailPath: String,

    // --- Lokasi (GPS) ---
    val latitude: Double? = null,
    val longitude: Double? = null,
    val accuracyMeters: Float? = null,
    val placeName: String? = null,

    // --- Sensor lain ---
    /** Arah hadap kamera 0–360° (0 = Utara), dari CompassSensor. */
    val azimuthDegrees: Float? = null,
    /** Cahaya sekitar (lux) dari light sensor. Catatan: sensor ada di depan HP. */
    val lightLux: Float? = null,

    // --- Data eksposur dari EXIF (untuk menghitung EV, Paket A) ---
    val iso: Int? = null,
    val exposureTimeSec: Double? = null,
    val apertureFNumber: Float? = null,

    val takenAt: Long,
    /** "CAMERA" atau "GALLERY" — lihat [com.snapmap.app.domain.model.PhotoSource]. */
    val source: String,

    // --- Jurnal ---
    val title: String? = null,
    val note: String? = null,
    /** Salah satu nilai [com.snapmap.app.domain.model.Mood]. */
    val mood: String? = null,
    val aiCaptionGenerated: Boolean = false,

    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

val PhotoEntryEntity.hasLocation: Boolean get() = latitude != null && longitude != null
