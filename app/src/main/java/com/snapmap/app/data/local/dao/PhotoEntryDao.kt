package com.snapmap.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.snapmap.app.data.local.entity.PhotoEntryEntity
import com.snapmap.app.data.local.relation.PhotoWithTags
import kotlinx.coroutines.flow.Flow

@Dao
interface PhotoEntryDao {
    @Insert
    suspend fun insert(entry: PhotoEntryEntity): Long

    @Update
    suspend fun update(entry: PhotoEntryEntity)

    @Delete
    suspend fun delete(entry: PhotoEntryEntity)

    @Query("SELECT * FROM photo_entries ORDER BY takenAt DESC")
    fun observeAll(): Flow<List<PhotoEntryEntity>>

    @Query("SELECT * FROM photo_entries WHERE id = :id")
    fun observeById(id: Long): Flow<PhotoEntryEntity?>

    @Query("SELECT * FROM photo_entries WHERE id = :id")
    suspend fun getById(id: Long): PhotoEntryEntity?

    @Transaction
    @Query("SELECT * FROM photo_entries WHERE id = :id")
    fun observeWithTags(id: Long): Flow<PhotoWithTags?>

    @Query("SELECT * FROM photo_entries WHERE tripId = :tripId ORDER BY takenAt ASC")
    fun observeByTrip(tripId: Long): Flow<List<PhotoEntryEntity>>

    /** Hanya foto yang punya koordinat — dipakai sebagai marker di peta. */
    @Transaction
    @Query("SELECT * FROM photo_entries WHERE latitude IS NOT NULL AND longitude IS NOT NULL ORDER BY takenAt ASC")
    fun observeWithLocation(): Flow<List<PhotoWithTags>>

    /** Foto yang memiliki tag tertentu (untuk filter chip tag di peta). */
    @Transaction
    @Query(
        """
        SELECT p.* FROM photo_entries p
        INNER JOIN photo_tag_cross_ref x ON x.photoId = p.id
        INNER JOIN tags t ON t.id = x.tagId
        WHERE t.name = :tagName
        ORDER BY p.takenAt ASC
        """
    )
    fun observeByTag(tagName: String): Flow<List<PhotoWithTags>>

    /** Foto terakhir dalam trip yang punya lokasi (untuk pengingat tempat baru). */
    @Query(
        """
        SELECT * FROM photo_entries
        WHERE tripId = :tripId AND latitude IS NOT NULL AND longitude IS NOT NULL
        ORDER BY takenAt DESC LIMIT 1
        """
    )
    suspend fun getLastLocatedInTrip(tripId: Long): PhotoEntryEntity?

    @Query("SELECT * FROM photo_entries")
    suspend fun getAll(): List<PhotoEntryEntity>

    @Query("DELETE FROM photo_entries")
    suspend fun deleteAll()
}
