package com.snapmap.app.data.sample

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import com.snapmap.app.data.local.dao.TripDao
import com.snapmap.app.data.local.entity.PhotoEntryEntity
import com.snapmap.app.data.local.entity.TripEntity
import com.snapmap.app.data.repository.PhotoRepository
import com.snapmap.app.data.repository.StampRepository
import com.snapmap.app.data.repository.TagInput
import com.snapmap.app.data.storage.PhotoFileManager
import com.snapmap.app.domain.model.Mood
import com.snapmap.app.domain.model.PhotoSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Data contoh untuk demo/presentasi (hanya tombol di build debug):
 * trip "Jelajah Kota Lama Surabaya" dengan 8 tempat, foto placeholder bergradien, ±12.000 langkah.
 */
@Singleton
class SampleDataGenerator @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val tripDao: TripDao,
    private val photoRepository: PhotoRepository,
    private val fileManager: PhotoFileManager,
    private val stampRepository: StampRepository,
) {
    private data class Place(
        val title: String, val placeName: String, val lat: Double, val lng: Double,
        val azimuth: Float, val mood: Mood, val note: String, val tags: List<String>, val colors: Pair<Int, Int>,
    )

    private val places = listOf(
        Place("Pagi di Tugu Pahlawan", "Tugu Pahlawan, Alun-alun Contong, Bubutan", -7.2458, 112.7378, 20f, Mood.TAKJUB,
            "Mulai jelajah dari monumen kebanggaan Surabaya. Udara pagi masih sejuk.", listOf("monumen", "langit", "sejarah"),
            Color.parseColor("#0EA5E9") to Color.parseColor("#F97316")),
        Place("Museum 10 November", "Museum 10 November, Bubutan", -7.2462, 112.7371, 250f, Mood.SANTAI,
            "Diorama pertempuran 1945 bikin merinding.", listOf("museum", "sejarah"),
            Color.parseColor("#334155") to Color.parseColor("#0F766E")),
        Place("Gedung Internatio", "Jl. Heroes, Krembangan Selatan", -7.2376, 112.7386, 90f, Mood.TAKJUB,
            "Gedung kolonial yang megah, saksi peristiwa 1945.", listOf("bangunan", "sejarah"),
            Color.parseColor("#B45309") to Color.parseColor("#FDE68A")),
        Place("Jembatan Merah", "Jembatan Merah, Krembangan", -7.2367, 112.7376, 0f, Mood.SENANG,
            "Jembatan legendaris di atas Kali Mas.", listOf("jembatan", "sungai"),
            Color.parseColor("#DC2626") to Color.parseColor("#FCA5A5")),
        Place("Jalan Rajawali", "Jl. Rajawali, Kota Lama", -7.2340, 112.7375, 340f, Mood.SANTAI,
            "Deretan gedung tua bercat putih, cocok buat foto.", listOf("jalan", "bangunan"),
            Color.parseColor("#64748B") to Color.parseColor("#E2E8F0")),
        Place("House of Sampoerna", "House of Sampoerna, Krembangan Utara", -7.2310, 112.7340, 300f, Mood.TAKJUB,
            "Museum kretek dengan bangunan 1862. Ada kafe juga!", listOf("museum", "bangunan", "kopi"),
            Color.parseColor("#7C2D12") to Color.parseColor("#F59E0B")),
        Place("Kya-Kya Kembang Jepun", "Jl. Kembang Jepun, Pabean Cantian", -7.2386, 112.7405, 100f, Mood.SENANG,
            "Gapura merah khas pecinan, jajan lumpia dulu.", listOf("kuliner", "jalan"),
            Color.parseColor("#B91C1C") to Color.parseColor("#FACC15")),
        Place("Senja di Masjid Ampel", "Masjid Sunan Ampel, Ampel", -7.2297, 112.7430, 290f, Mood.LELAH,
            "Menutup hari di kawasan religi Ampel. Kaki pegal tapi puas.", listOf("masjid", "matahari terbenam"),
            Color.parseColor("#4C1D95") to Color.parseColor("#FB923C")),
    )

    suspend fun generate() = withContext(Dispatchers.IO) {
        // Trip kemarin, 08.00–16.30
        val day = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -1); set(Calendar.HOUR_OF_DAY, 8); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
        }.timeInMillis
        val tripId = tripDao.insert(
            TripEntity(
                title = "Jelajah Kota Lama Surabaya",
                description = "Jalan kaki menyusuri jejak sejarah di Surabaya Utara.",
                startTime = day,
                endTime = day + (8 * 60 + 30) * 60_000L,
                totalSteps = 12_000,
                createdAt = day,
            )
        )
        places.forEachIndexed { index, place ->
            val takenAt = day + index * 65 * 60_000L
            val saved = fileManager.savePhoto(Uri.fromFile(placeholder(place, index)))
            val id = photoRepository.addEntry(
                PhotoEntryEntity(
                    tripId = tripId,
                    filePath = saved.filePath,
                    thumbnailPath = saved.thumbnailPath,
                    latitude = place.lat,
                    longitude = place.lng,
                    accuracyMeters = 8f,
                    placeName = place.placeName,
                    azimuthDegrees = place.azimuth,
                    lightLux = if (index == places.lastIndex) 40f else 8_000f,
                    takenAt = takenAt,
                    source = PhotoSource.CAMERA.name,
                    title = place.title,
                    note = place.note,
                    mood = place.mood.name,
                    createdAt = takenAt,
                    updatedAt = takenAt,
                ),
                place.tags.mapIndexed { i, t -> TagInput(t, isAiGenerated = i == 0, confidence = if (i == 0) 0.9f else null) },
            )
            stampRepository.collectNear(place.lat, place.lng, id, takenAt)
        }
    }

    /** Foto placeholder 1200×900: gradien + judul tempat. */
    private fun placeholder(place: Place, index: Int): File {
        val w = 1200
        val h = 900
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply {
            shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), place.colors.first, place.colors.second, Shader.TileMode.CLAMP)
        })
        val circle = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(40, 255, 255, 255) }
        canvas.drawCircle(w * 0.8f, h * 0.2f, 260f, circle)
        canvas.drawCircle(w * 0.15f, h * 0.9f, 180f, circle)
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 72f; typeface = Typeface.DEFAULT_BOLD
            setShadowLayer(8f, 0f, 3f, Color.argb(120, 0, 0, 0))
        }
        canvas.drawText(place.title, 60f, h - 140f, text)
        text.textSize = 40f; text.typeface = Typeface.DEFAULT
        canvas.drawText("SnapMap • contoh #${index + 1}", 60f, h - 80f, text)
        val file = File(context.cacheDir, "sample_$index.jpg")
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        bmp.recycle()
        return file
    }
}
