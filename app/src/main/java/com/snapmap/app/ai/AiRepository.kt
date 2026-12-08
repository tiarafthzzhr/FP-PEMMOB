package com.snapmap.app.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Base64
import com.snapmap.app.BuildConfig
import com.snapmap.app.data.preferences.UserPreferences
import com.snapmap.app.data.remote.Content
import com.snapmap.app.data.remote.GeminiApi
import com.snapmap.app.data.remote.GenerateContentRequest
import com.snapmap.app.data.remote.GenerationConfig
import com.snapmap.app.data.remote.InlineData
import com.snapmap.app.data.remote.Part
import com.snapmap.app.data.remote.text
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import retrofit2.HttpException
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.SocketTimeoutException
import javax.inject.Inject
import javax.inject.Singleton

/** Jenis kegagalan AI — dipetakan ke pesan Bahasa Indonesia di UI. */
enum class AiError { NO_KEY, DISABLED, OFFLINE, INVALID_KEY, RATE_LIMIT, BAD_RESPONSE, TIMEOUT, UNKNOWN }

sealed interface AiResult<out T> {
    data class Success<T>(val value: T) : AiResult<T>
    data class Failure(val error: AiError) : AiResult<Nothing>
}

data class AiCaption(val title: String, val note: String)

/**
 * Akses Gemini (cloud). Semua pemanggilan dicek dulu: ada API key? fitur AI cloud aktif? ada internet?
 * Error HTTP dipetakan ke [AiError] agar UI bisa menampilkan pesan yang jelas.
 */
@Singleton
class AiRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val api: GeminiApi,
    private val preferences: UserPreferences,
) {
    val hasApiKey: Boolean get() = BuildConfig.GEMINI_API_KEY.isNotBlank()

    suspend fun generateCaption(photoPath: String, ctx: CaptionContext): AiResult<AiCaption> = call {
        val style = preferences.settings.first().captionStyle
        val image = encodeImage(photoPath) ?: return@call AiResult.Failure(AiError.BAD_RESPONSE)
        val request = GenerateContentRequest(
            contents = listOf(
                Content(role = "user", parts = listOf(
                    Part(inlineData = InlineData("image/jpeg", image)),
                    Part(text = PromptBuilder.caption(ctx, style)),
                ))
            ),
            generationConfig = GenerationConfig(temperature = 0.8f, responseMimeType = "application/json"),
        )
        val text = api.generateContent(GEMINI_MODEL, request).text ?: return@call AiResult.Failure(AiError.BAD_RESPONSE)
        parseCaption(text)?.let { AiResult.Success(it) } ?: AiResult.Failure(AiError.BAD_RESPONSE)
    }

    suspend fun summarizeTrip(title: String, dateRange: String, steps: Int, entries: List<TripEntryContext>): AiResult<String> = call {
        val style = preferences.settings.first().captionStyle
        val request = GenerateContentRequest(
            contents = listOf(Content(role = "user", parts = listOf(Part(text = PromptBuilder.tripSummary(title, dateRange, steps, entries, style))))),
            generationConfig = GenerationConfig(temperature = 0.7f, responseMimeType = "application/json"),
        )
        val text = api.generateContent(GEMINI_MODEL, request).text ?: return@call AiResult.Failure(AiError.BAD_RESPONSE)
        parseField(text, "summary")?.let { AiResult.Success(it) } ?: AiResult.Failure(AiError.BAD_RESPONSE)
    }

    /** Pengecekan awal + pemetaan exception → AiError. */
    private suspend fun <T> call(block: suspend () -> AiResult<T>): AiResult<T> {
        if (!hasApiKey) return AiResult.Failure(AiError.NO_KEY)
        if (!preferences.settings.first().cloudAiEnabled) return AiResult.Failure(AiError.DISABLED)
        if (!isOnline()) return AiResult.Failure(AiError.OFFLINE)
        return try {
            withContext(Dispatchers.IO) { block() }
        } catch (e: HttpException) {
            AiResult.Failure(mapHttp(e.code()))
        } catch (e: SocketTimeoutException) {
            AiResult.Failure(AiError.TIMEOUT)
        } catch (e: IOException) {
            AiResult.Failure(AiError.OFFLINE)
        } catch (e: kotlinx.serialization.SerializationException) {
            AiResult.Failure(AiError.BAD_RESPONSE)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            AiResult.Failure(AiError.UNKNOWN)
        }
    }

    private fun isOnline(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /** Foto diperkecil ke sisi terpanjang 768 px (cukup untuk AI, hemat kuota & waktu upload). */
    private fun encodeImage(path: String): String? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= IMAGE_MAX_SIDE) sample *= 2
        val decoded = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val scale = IMAGE_MAX_SIDE.toFloat() / maxOf(decoded.width, decoded.height)
        val bitmap = if (scale < 1f) Bitmap.createScaledBitmap(decoded, (decoded.width * scale).toInt(), (decoded.height * scale).toInt(), true) else decoded
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
        if (bitmap !== decoded) bitmap.recycle()
        decoded.recycle()
        Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }.getOrNull()

    companion object {
        const val GEMINI_MODEL = "gemini-2.5-flash"
        const val IMAGE_MAX_SIDE = 768

        private val lenientJson = Json { ignoreUnknownKeys = true; isLenient = true }

        fun mapHttp(code: Int): AiError = when (code) {
            400, 401, 403 -> AiError.INVALID_KEY
            429 -> AiError.RATE_LIMIT
            408, 504 -> AiError.TIMEOUT
            else -> AiError.UNKNOWN
        }

        /** Buang pagar ```json ... ``` dan ambil objek JSON pertama { ... } dari teks model. */
        fun extractJson(raw: String): String? {
            val cleaned = raw.replace(Regex("```(?:json)?", RegexOption.IGNORE_CASE), "").trim()
            val start = cleaned.indexOf('{')
            val end = cleaned.lastIndexOf('}')
            return if (start >= 0 && end > start) cleaned.substring(start, end + 1) else null
        }

        private fun parseObject(raw: String): JsonObject? =
            extractJson(raw)?.let { runCatching { lenientJson.parseToJsonElement(it).jsonObject }.getOrNull() }

        fun parseField(raw: String, field: String): String? =
            parseObject(raw)?.get(field)?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
                // Model kadang membalas teks biasa: pakai apa adanya bila bukan JSON
                ?: raw.takeIf { extractJson(it) == null }?.trim()?.takeIf { it.isNotEmpty() }

        fun parseCaption(raw: String): AiCaption? {
            val obj = parseObject(raw)
            if (obj == null) {
                val text = raw.trim().takeIf { it.isNotEmpty() } ?: return null
                return AiCaption(title = "", note = text)
            }
            val title = obj["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val note = obj["note"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            return if (title.isEmpty() && note.isEmpty()) null else AiCaption(title, note)
        }
    }
}
