package com.snapmap.app.data.repository

import android.content.Context
import com.snapmap.app.util.GeoUtil
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/** Landmark Surabaya dari assets/landmarks.json (koordinat perkiraan). */
@Serializable
data class Landmark(
    val id: String,
    val name: String,
    val lat: Double,
    val lng: Double,
    val story: String,
)

data class NearbyLandmark(val landmark: Landmark, val distanceMeters: Double)

/**
 * Data landmark Surabaya (Paket A). Dipakai untuk Stempel Paspor, caption Gemini yang paham konteks,
 * dan halaman koleksi paspor.
 */
@Singleton
class LandmarkRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val mutex = Mutex()
    private var cache: List<Landmark>? = null

    suspend fun all(): List<Landmark> = mutex.withLock {
        cache ?: withContext(Dispatchers.IO) {
            runCatching {
                val text = context.assets.open(ASSET).bufferedReader().use { it.readText() }
                json.decodeFromString<List<Landmark>>(text)
            }.getOrDefault(emptyList())
        }.also { cache = it }
    }

    /** Landmark dalam radius tertentu, diurutkan dari yang terdekat. */
    suspend fun nearby(lat: Double, lng: Double, radiusMeters: Double): List<NearbyLandmark> =
        nearbyIn(all(), lat, lng, radiusMeters)

    companion object {
        const val ASSET = "landmarks.json"
        /** Radius untuk mendapat stempel paspor. */
        const val STAMP_RADIUS_M = 150.0
        /** Radius landmark yang disebut ke Gemini sebagai konteks. */
        const val CONTEXT_RADIUS_M = 400.0

        private val json = Json { ignoreUnknownKeys = true }

        fun nearbyIn(list: List<Landmark>, lat: Double, lng: Double, radiusMeters: Double): List<NearbyLandmark> =
            list.map { NearbyLandmark(it, GeoUtil.distanceMeters(lat, lng, it.lat, it.lng)) }
                .filter { it.distanceMeters <= radiusMeters }
                .sortedBy { it.distanceMeters }
    }
}
