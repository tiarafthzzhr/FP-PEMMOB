package com.snapmap.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.snapmap.app.data.local.entity.StampEntity
import kotlinx.coroutines.flow.Flow

/** Stempel Paspor Surabaya (Paket A). Dipakai penuh di Fase 4–5. */
@Dao
interface StampDao {
    /** IGNORE: stempel yang sudah didapat tidak ditimpa (tetap tanggal pertama). Return -1 jika sudah ada. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertOrIgnore(stamp: StampEntity): Long

    @Query("SELECT * FROM stamps ORDER BY collectedAt ASC")
    fun observeAll(): Flow<List<StampEntity>>

    @Query("DELETE FROM stamps")
    suspend fun deleteAll()
}
