package com.snapmap.app.data.repository

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.snapmap.app.data.local.SnapMapDatabase
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

/** Menguji aturan bisnis "maksimal satu trip aktif". */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
// Mode LEGACY: hindari bug loader SQLite native Robolectric pada path Windows yang mengandung spasi.
@SQLiteMode(SQLiteMode.Mode.LEGACY)
class TripRepositoryTest {

    private lateinit var db: SnapMapDatabase
    private lateinit var repository: TripRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Application>(),
            SnapMapDatabase::class.java,
        ).build()
        repository = TripRepository(db, db.tripDao())
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun startTrip_whileAnotherActive_fails() = runTest {
        val first = repository.startTrip("Jelajah Kota Lama")
        assertTrue(first.isSuccess)

        val second = repository.startTrip("Trip Kedua")
        assertTrue(second.exceptionOrNull() is ActiveTripExistsException)
    }

    @Test
    fun startTrip_afterEndingPrevious_succeeds() = runTest {
        val firstId = repository.startTrip("Trip 1").getOrThrow()
        repository.endTrip(firstId)

        val second = repository.startTrip("  Trip 2  ", description = "   ")
        assertTrue(second.isSuccess)
        val trip = repository.getActive()!!
        assertEquals("Trip 2", trip.title)      // judul di-trim
        assertEquals(null, trip.description)    // deskripsi kosong → null
    }
}
