package com.snapmap.app.di

import com.snapmap.app.BuildConfig
import com.snapmap.app.data.remote.GeminiApi
import com.snapmap.app.data.remote.OsrmApi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    private const val GEMINI_BASE_URL = "https://generativelanguage.googleapis.com/"
    private const val OSRM_BASE_URL = "https://router.project-osrm.org/"

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false // field null tidak dikirim ke API
    }

    @Provides
    @Singleton
    fun provideOkHttp(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            // API key dibaca dari BuildConfig (asalnya local.properties), tidak pernah ditulis di kode sumber
            chain.proceed(chain.request().newBuilder().header("x-goog-api-key", BuildConfig.GEMINI_API_KEY).build())
        }
        .apply {
            // Log hanya di build debug, dan header API key disamarkan
            if (BuildConfig.DEBUG) {
                addInterceptor(HttpLoggingInterceptor().apply {
                    level = HttpLoggingInterceptor.Level.BASIC
                    redactHeader("x-goog-api-key")
                })
            }
        }
        .build()

    /**
     * Klien terpisah untuk OSRM: TIDAK memakai interceptor API key Gemini,
     * supaya key tidak pernah terkirim ke server pihak ketiga.
     */
    @Provides
    @Singleton
    fun provideOsrmApi(json: Json): OsrmApi = Retrofit.Builder()
        .baseUrl(OSRM_BASE_URL)
        .client(
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .build()
        )
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(OsrmApi::class.java)

    @Provides
    @Singleton
    fun provideGeminiApi(client: OkHttpClient, json: Json): GeminiApi = Retrofit.Builder()
        .baseUrl(GEMINI_BASE_URL)
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(GeminiApi::class.java)
}
