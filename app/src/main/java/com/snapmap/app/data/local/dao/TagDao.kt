package com.snapmap.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.snapmap.app.data.local.entity.PhotoTagCrossRef
import com.snapmap.app.data.local.entity.TagEntity
import com.snapmap.app.data.local.relation.TagWithCount
import kotlinx.coroutines.flow.Flow

@Dao
interface TagDao {
    /** Mengembalikan -1 jika nama tag sudah ada (karena index unique). */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertOrIgnore(tag: TagEntity): Long

    @Query("SELECT * FROM tags WHERE name = :name LIMIT 1")
    suspend fun getByName(name: String): TagEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCrossRef(ref: PhotoTagCrossRef)

    @Query("DELETE FROM photo_tag_cross_ref WHERE photoId = :photoId")
    suspend fun clearTagsForPhoto(photoId: Long)

    /** Semua tag yang dipakai minimal satu foto, urut dari yang terbanyak. */
    @Query(
        """
        SELECT t.id, t.name, t.isAiGenerated, COUNT(x.photoId) AS photoCount
        FROM tags t
        INNER JOIN photo_tag_cross_ref x ON x.tagId = t.id
        GROUP BY t.id
        ORDER BY photoCount DESC, t.name ASC
        """
    )
    fun observeAllWithCount(): Flow<List<TagWithCount>>

    /** Hapus tag yatim (tidak dipakai foto mana pun). */
    @Query("DELETE FROM tags WHERE id NOT IN (SELECT DISTINCT tagId FROM photo_tag_cross_ref)")
    suspend fun deleteUnused()

    @Query("DELETE FROM tags")
    suspend fun deleteAll()
}
