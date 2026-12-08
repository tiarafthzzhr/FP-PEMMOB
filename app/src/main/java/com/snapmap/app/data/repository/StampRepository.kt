package com.snapmap.app.data.repository

import com.snapmap.app.data.local.dao.StampDao
import com.snapmap.app.data.local.entity.StampEntity
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Stempel Paspor Surabaya (Paket A): foto yang diambil ≤ 150 m dari landmark
 * otomatis "mencap" landmark itu di paspor. Satu landmark hanya bisa dicap sekali.
 */
@Singleton
class StampRepository @Inject constructor(
    private val stampDao: StampDao,
    private val landmarkRepository: LandmarkRepository,
) {
    fun observeCollected(): Flow<List<StampEntity>> = stampDao.observeAll()

    suspend fun allLandmarks(): List<Landmark> = landmarkRepository.all()

    /** Cek landmark di sekitar foto; kembalikan landmark yang BARU didapat stempelnya. */
    suspend fun collectNear(lat: Double, lng: Double, photoId: Long, now: Long = System.currentTimeMillis()): List<Landmark> =
        landmarkRepository.nearby(lat, lng, LandmarkRepository.STAMP_RADIUS_M)
            .map { it.landmark }
            .filter { stampDao.insertOrIgnore(StampEntity(it.id, photoId, now)) != -1L }
}
