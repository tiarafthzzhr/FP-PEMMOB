package com.snapmap.app.data.local

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.snapmap.app.data.local.entity.PhotoEntryEntity
import com.snapmap.app.data.local.entity.PhotoTagCrossRef
import com.snapmap.app.data.local.entity.StampEntity
import com.snapmap.app.data.local.entity.TagEntity
import com.snapmap.app.data.local.entity.TripEntity
import com.snapmap.app.data.local.relation.photosByTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

/**
 * Tes DAO Room memakai database in-memory. Berjalan di JVM lewat Robolectric (tanpa emulator):
 * `./gradlew testDebugUnitTest`
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
// Mode LEGACY: hindari bug loader SQLite native Robolectric pada path Windows yang mengandung spasi.
@SQLiteMode(SQLiteMode.Mode.LEGACY)
class DaoTest {

    private lateinit var db: SnapMapDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Application>(),
            SnapMapDatabase::class.java,
        ).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() = db.close()

    private fun photo(
        tripId: Long?,
        takenAt: Long,
        lat: Double? = -7.2458,
        lng: Double? = 112.7378,
    ) = PhotoEntryEntity(
        tripId = tripId,
        filePath = "/photos/$takenAt.jpg",
        thumbnailPath = "/thumbs/$takenAt.jpg",
        latitude = lat,
        longitude = lng,
        azimuthDegrees = 45f,
        takenAt = takenAt,
        source = "CAMERA",
    )

    // ---------------------------- TripDao ----------------------------

    @Test
    fun insertTrip_andObserveAll() = runTest {
        val dao = db.tripDao()
        dao.insert(TripEntity(title = "Trip A", startTime = 1_000, endTime = 2_000))
        dao.insert(TripEntity(title = "Trip B", startTime = 3_000))

        val all = dao.observeAll().first()
        assertEquals(2, all.size)
        assertEquals("Trip B", all.first().title) // urut startTime DESC
    }

    @Test
    fun observeActive_returnsOnlyTripWithoutEndTime() = runTest {
        val dao = db.tripDao()
        dao.insert(TripEntity(title = "Selesai", startTime = 1_000, endTime = 2_000))
        assertNull(dao.observeActive().first())

        val activeId = dao.insert(TripEntity(title = "Kota Lama", startTime = 3_000))
        assertEquals(activeId, dao.observeActive().first()?.id)

        dao.endTrip(activeId, 4_000)
        assertNull(dao.observeActive().first())
    }

    @Test
    fun tripWithPhotos_sortedByTakenAt() = runTest {
        val tripId = db.tripDao().insert(TripEntity(title = "Kota Lama", startTime = 0))
        val photoDao = db.photoEntryDao()
        photoDao.insert(photo(tripId, takenAt = 300))
        photoDao.insert(photo(tripId, takenAt = 100))
        photoDao.insert(photo(tripId, takenAt = 200))
        photoDao.insert(photo(null, takenAt = 50)) // bukan milik trip ini

        val result = db.tripDao().observeTripWithPhotos(tripId).first()
        assertNotNull(result)
        assertEquals(listOf(100L, 200L, 300L), result!!.photosByTime.map { it.takenAt })
    }

    @Test
    fun deleteTrip_keepsPhotos_withNullTripId() = runTest {
        val tripDao = db.tripDao()
        val tripId = tripDao.insert(TripEntity(title = "Hapus aku", startTime = 0))
        val photoId = db.photoEntryDao().insert(photo(tripId, takenAt = 100))

        tripDao.delete(tripDao.getById(tripId)!!)

        val photo = db.photoEntryDao().getById(photoId)
        assertNotNull(photo)          // foto tidak ikut terhapus
        assertNull(photo!!.tripId)    // FK ON DELETE SET NULL
    }

    // -------------------------- PhotoEntryDao --------------------------

    @Test
    fun observeWithLocation_excludesPhotosWithoutCoordinates() = runTest {
        val dao = db.photoEntryDao()
        dao.insert(photo(null, takenAt = 100))
        dao.insert(photo(null, takenAt = 200, lat = null, lng = null))

        val located = dao.observeWithLocation().first()
        assertEquals(1, located.size)
        assertEquals(100L, located.first().photo.takenAt)
    }

    @Test
    fun observeByTag_returnsMatchingPhotos() = runTest {
        val photoDao = db.photoEntryDao()
        val tagDao = db.tagDao()
        val p1 = photoDao.insert(photo(null, takenAt = 100))
        val p2 = photoDao.insert(photo(null, takenAt = 200))
        val makanan = tagDao.insertOrIgnore(TagEntity(name = "makanan", isAiGenerated = true))
        val langit = tagDao.insertOrIgnore(TagEntity(name = "langit", isAiGenerated = true))
        tagDao.insertCrossRef(PhotoTagCrossRef(p1, makanan, 0.92f))
        tagDao.insertCrossRef(PhotoTagCrossRef(p2, langit, 0.81f))

        val result = photoDao.observeByTag("makanan").first()
        assertEquals(listOf(p1), result.map { it.photo.id })
        assertEquals(listOf("makanan"), result.first().tags.map { it.name })
    }

    // ------------------------------ TagDao ------------------------------

    @Test
    fun insertOrIgnore_duplicateName_returnsMinusOne() = runTest {
        val dao = db.tagDao()
        val first = dao.insertOrIgnore(TagEntity(name = "pantai", isAiGenerated = true))
        val second = dao.insertOrIgnore(TagEntity(name = "pantai", isAiGenerated = false))

        assertTrue(first > 0)
        assertEquals(-1L, second)
        assertEquals(first, dao.getByName("pantai")?.id)
    }

    @Test
    fun observeAllWithCount_ordersByMostUsed() = runTest {
        val photoDao = db.photoEntryDao()
        val tagDao = db.tagDao()
        val photos = (1..3).map { photoDao.insert(photo(null, takenAt = it * 100L)) }
        val bangunan = tagDao.insertOrIgnore(TagEntity(name = "bangunan", isAiGenerated = true))
        val jalan = tagDao.insertOrIgnore(TagEntity(name = "jalan", isAiGenerated = true))
        photos.forEach { tagDao.insertCrossRef(PhotoTagCrossRef(it, bangunan)) }
        tagDao.insertCrossRef(PhotoTagCrossRef(photos.first(), jalan))

        val counts = tagDao.observeAllWithCount().first()
        assertEquals(listOf("bangunan" to 3, "jalan" to 1), counts.map { it.name to it.photoCount })
    }

    // ----------------------------- StampDao -----------------------------

    @Test
    fun stamp_isCollectedOnlyOnce() = runTest {
        val dao = db.stampDao()
        dao.insertOrIgnore(StampEntity(landmarkId = "tugu_pahlawan", collectedAt = 1_000))
        dao.insertOrIgnore(StampEntity(landmarkId = "tugu_pahlawan", collectedAt = 2_000))

        val stamps = dao.observeAll().first()
        assertEquals(1, stamps.size)
        assertEquals(1_000L, stamps.first().collectedAt) // tanggal pertama dipertahankan
    }
}
