package com.snapmap.app.data.repository

import androidx.room.withTransaction
import com.snapmap.app.data.local.SnapMapDatabase
import com.snapmap.app.data.local.dao.TripDao
import com.snapmap.app.data.local.entity.TripEntity
import com.snapmap.app.data.local.relation.TripWithPhotos
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

/** Dilempar saat mencoba memulai trip padahal masih ada trip aktif. */
class ActiveTripExistsException(val activeTrip: TripEntity) :
    IllegalStateException("Masih ada trip aktif: ${activeTrip.title}")

@Singleton
class TripRepository @Inject constructor(
    private val db: SnapMapDatabase,
    private val tripDao: TripDao,
) {
    fun observeAll(): Flow<List<TripEntity>> = tripDao.observeAll()
    fun observeAllWithPhotos(): Flow<List<TripWithPhotos>> = tripDao.observeAllWithPhotos()
    fun observeActive(): Flow<TripEntity?> = tripDao.observeActive()
    fun observeTrip(id: Long): Flow<TripWithPhotos?> = tripDao.observeTripWithPhotos(id)

    suspend fun getActive(): TripEntity? = tripDao.getActive()
    suspend fun getById(id: Long): TripEntity? = tripDao.getById(id)

    /**
     * Membuat trip baru. Aturan: maksimal SATU trip aktif.
     * Pengecekan + insert dibungkus transaksi agar tidak ada dua trip aktif walau dipanggil bersamaan.
     */
    suspend fun startTrip(
        title: String,
        description: String? = null,
        now: Long = System.currentTimeMillis(),
    ): Result<Long> = runCatching {
        db.withTransaction {
            tripDao.getActive()?.let { throw ActiveTripExistsException(it) }
            tripDao.insert(
                TripEntity(
                    title = title.trim(),
                    description = description?.trim()?.ifBlank { null },
                    startTime = now,
                    createdAt = now,
                )
            )
        }
    }

    suspend fun endTrip(id: Long, now: Long = System.currentTimeMillis()) = tripDao.endTrip(id, now)

    suspend fun updateSteps(id: Long, steps: Int) = tripDao.updateSteps(id, steps)

    suspend fun updateSummary(id: Long, summary: String?) = tripDao.updateSummary(id, summary)

    suspend fun updateCover(id: Long, photoId: Long?) = tripDao.updateCover(id, photoId)

    suspend fun rename(trip: TripEntity, title: String, description: String?) =
        tripDao.update(trip.copy(title = title.trim(), description = description?.trim()?.ifBlank { null }))

    /** Menghapus trip. Foto TIDAK ikut terhapus (tripId menjadi null lewat foreign key SET NULL). */
    suspend fun delete(trip: TripEntity) = tripDao.delete(trip)
}
