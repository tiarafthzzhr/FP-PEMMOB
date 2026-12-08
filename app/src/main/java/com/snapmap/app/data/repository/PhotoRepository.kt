package com.snapmap.app.data.repository

import androidx.room.withTransaction
import com.snapmap.app.data.local.SnapMapDatabase
import com.snapmap.app.data.local.dao.PhotoEntryDao
import com.snapmap.app.data.local.dao.TagDao
import com.snapmap.app.data.local.entity.PhotoEntryEntity
import com.snapmap.app.data.local.entity.PhotoTagCrossRef
import com.snapmap.app.data.local.entity.TagEntity
import com.snapmap.app.data.local.relation.PhotoWithTags
import com.snapmap.app.data.local.relation.TagWithCount
import com.snapmap.app.data.storage.PhotoFileManager
import kotlinx.coroutines.flow.Flow
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** Tag yang akan dipasang ke foto (dari ML Kit atau input manual). */
data class TagInput(
    val name: String,
    val isAiGenerated: Boolean,
    val confidence: Float? = null,
)

@Singleton
class PhotoRepository @Inject constructor(
    private val db: SnapMapDatabase,
    private val photoDao: PhotoEntryDao,
    private val tagDao: TagDao,
    private val fileManager: PhotoFileManager,
) {
    fun observeAll(): Flow<List<PhotoEntryEntity>> = photoDao.observeAll()
    fun observeById(id: Long): Flow<PhotoEntryEntity?> = photoDao.observeById(id)
    fun observeWithTags(id: Long): Flow<PhotoWithTags?> = photoDao.observeWithTags(id)
    fun observeByTrip(tripId: Long): Flow<List<PhotoEntryEntity>> = photoDao.observeByTrip(tripId)
    fun observeMapPhotos(): Flow<List<PhotoWithTags>> = photoDao.observeWithLocation()
    fun observeByTag(tagName: String): Flow<List<PhotoWithTags>> = photoDao.observeByTag(normalizeTag(tagName))
    fun observeTagsWithCount(): Flow<List<TagWithCount>> = tagDao.observeAllWithCount()

    suspend fun getById(id: Long): PhotoEntryEntity? = photoDao.getById(id)
    suspend fun getLastLocatedInTrip(tripId: Long): PhotoEntryEntity? = photoDao.getLastLocatedInTrip(tripId)
    suspend fun getAll(): List<PhotoEntryEntity> = photoDao.getAll()

    /** Menyimpan entri baru beserta tag-nya dalam satu transaksi. Mengembalikan id entri. */
    suspend fun addEntry(entry: PhotoEntryEntity, tags: List<TagInput> = emptyList()): Long =
        db.withTransaction {
            val id = photoDao.insert(entry)
            attachTags(id, tags)
            id
        }

    /** Memperbarui entri dan mengganti seluruh tag-nya. */
    suspend fun updateEntry(entry: PhotoEntryEntity, tags: List<TagInput>) = db.withTransaction {
        photoDao.update(entry.copy(updatedAt = System.currentTimeMillis()))
        tagDao.clearTagsForPhoto(entry.id)
        attachTags(entry.id, tags)
        tagDao.deleteUnused()
    }

    /** Menghapus entri dari database, lalu file foto & thumbnail-nya. */
    suspend fun deleteEntry(entry: PhotoEntryEntity) {
        db.withTransaction {
            photoDao.delete(entry) // cross-ref tag ikut terhapus (CASCADE)
            tagDao.deleteUnused()
        }
        fileManager.deletePhotoFiles(entry.filePath, entry.thumbnailPath)
    }

    private suspend fun attachTags(photoId: Long, tags: List<TagInput>) {
        tags.distinctBy { normalizeTag(it.name) }
            .filter { normalizeTag(it.name).isNotEmpty() }
            .forEach { input ->
                val name = normalizeTag(input.name)
                val tagId = tagDao.insertOrIgnore(TagEntity(name = name, isAiGenerated = input.isAiGenerated))
                    .takeIf { it > 0 }
                    ?: tagDao.getByName(name)?.id
                    ?: return@forEach
                tagDao.insertCrossRef(PhotoTagCrossRef(photoId, tagId, input.confidence))
            }
    }

    companion object {
        /** Tag disimpan lowercase tanpa spasi berlebih, mis. "  Tempat Ibadah " → "tempat ibadah". */
        fun normalizeTag(name: String): String =
            name.trim().replace(Regex("\\s+"), " ").lowercase(Locale.forLanguageTag("id"))
    }
}
