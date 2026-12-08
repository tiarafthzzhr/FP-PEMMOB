package com.snapmap.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.snapmap.app.data.local.entity.TripEntity
import com.snapmap.app.data.local.relation.TripWithPhotos
import kotlinx.coroutines.flow.Flow

@Dao
interface TripDao {
    @Insert
    suspend fun insert(trip: TripEntity): Long

    @Update
    suspend fun update(trip: TripEntity)

    @Delete
    suspend fun delete(trip: TripEntity)

    @Query("SELECT * FROM trips ORDER BY startTime DESC")
    fun observeAll(): Flow<List<TripEntity>>

    /** Trip yang sedang berjalan (endTime null), atau null jika tidak ada. */
    @Query("SELECT * FROM trips WHERE endTime IS NULL ORDER BY startTime DESC LIMIT 1")
    fun observeActive(): Flow<TripEntity?>

    @Query("SELECT * FROM trips WHERE endTime IS NULL ORDER BY startTime DESC LIMIT 1")
    suspend fun getActive(): TripEntity?

    @Query("SELECT * FROM trips WHERE id = :id")
    suspend fun getById(id: Long): TripEntity?

    @Transaction
    @Query("SELECT * FROM trips WHERE id = :id")
    fun observeTripWithPhotos(id: Long): Flow<TripWithPhotos?>

    @Transaction
    @Query("SELECT * FROM trips ORDER BY startTime DESC")
    fun observeAllWithPhotos(): Flow<List<TripWithPhotos>>

    @Query("UPDATE trips SET totalSteps = :steps WHERE id = :id")
    suspend fun updateSteps(id: Long, steps: Int)

    @Query("UPDATE trips SET endTime = :endTime WHERE id = :id")
    suspend fun endTrip(id: Long, endTime: Long)

    @Query("UPDATE trips SET aiSummary = :summary WHERE id = :id")
    suspend fun updateSummary(id: Long, summary: String?)

    @Query("UPDATE trips SET coverPhotoId = :photoId WHERE id = :id")
    suspend fun updateCover(id: Long, photoId: Long?)

    @Query("DELETE FROM trips")
    suspend fun deleteAll()
}
