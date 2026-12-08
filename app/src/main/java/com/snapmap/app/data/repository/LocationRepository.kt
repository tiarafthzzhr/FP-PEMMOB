package com.snapmap.app.data.repository

import android.annotation.SuppressLint
import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.os.Build
import android.os.Looper
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.snapmap.app.util.PermissionUtil
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/** Hasil satu fix GPS yang dipakai aplikasi. */
data class LocationFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float?,
    val timeMillis: Long,
) {
    val ageMillis: Long get() = System.currentTimeMillis() - timeMillis
}

/**
 * Sumber lokasi aplikasi (Bagian 7.1): FusedLocationProviderClient + Geocoder.
 * Semua fungsi mengecek permission dulu dan mengembalikan null (bukan crash) bila gagal.
 */
@Singleton
class LocationRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val client: FusedLocationProviderClient,
) {
    fun hasPermission(): Boolean = PermissionUtil.hasLocation(context)

    /**
     * Lokasi "segar": pakai lokasi terakhir jika umurnya ≤ 30 detik,
     * kalau tidak minta lokasi baru (timeout 10 detik). Null bila gagal.
     */
    @SuppressLint("MissingPermission") // permission dicek di hasPermission()
    suspend fun getFreshLocation(highAccuracy: Boolean = true): LocationFix? {
        if (!hasPermission()) return null
        return runCatching {
            val last = client.lastLocation.await()?.toFix()
            if (last != null && last.ageMillis <= FRESH_MAX_AGE_MS) return last

            val request = CurrentLocationRequest.Builder()
                .setPriority(if (highAccuracy) Priority.PRIORITY_HIGH_ACCURACY else Priority.PRIORITY_BALANCED_POWER_ACCURACY)
                .setMaxUpdateAgeMillis(FRESH_MAX_AGE_MS)
                .build()
            val cancel = CancellationTokenSource()
            try {
                withTimeoutOrNull(CURRENT_TIMEOUT_MS) {
                    client.getCurrentLocation(request, cancel.token).await()?.toFix()
                } ?: last // jika timeout, lokasi lama masih lebih baik daripada tidak ada
            } finally {
                cancel.cancel()
            }
        }.getOrNull()
    }

    /**
     * Update lokasi berkala selama Flow dikoleksi (mis. selama layar kamera terbuka).
     * Listener otomatis dilepas saat koleksi berhenti → hemat baterai.
     */
    @SuppressLint("MissingPermission")
    fun locationUpdates(intervalMillis: Long, highAccuracy: Boolean): Flow<LocationFix> {
        if (!hasPermission()) return emptyFlow()
        return callbackFlow {
            val request = LocationRequest.Builder(
                if (highAccuracy) Priority.PRIORITY_HIGH_ACCURACY else Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                intervalMillis,
            ).setMinUpdateIntervalMillis(intervalMillis / 2).build()

            val callback = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    result.lastLocation?.let { trySend(it.toFix()) }
                }
            }
            runCatching { client.requestLocationUpdates(request, callback, Looper.getMainLooper()) }
                .onFailure { close(it) }
            awaitClose { client.removeLocationUpdates(callback) }
        }
    }

    /**
     * Reverse geocoding → "Nama jalan/tempat, Kecamatan, Kota". Null jika tidak ditemukan / offline.
     * API 33+ memakai versi asinkron; versi lama memakai API sinkron di Dispatchers.IO.
     */
    suspend fun reverseGeocode(latitude: Double, longitude: Double): String? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(context, Locale.forLanguageTag("id-ID"))
        val address: Address? = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                withTimeoutOrNull(GEOCODE_TIMEOUT_MS) {
                    suspendCancellableCoroutine { cont ->
                        geocoder.getFromLocation(latitude, longitude, 1, object : Geocoder.GeocodeListener {
                            override fun onGeocode(addresses: MutableList<Address>) {
                                if (cont.isActive) cont.resume(addresses.firstOrNull())
                            }

                            override fun onError(errorMessage: String?) {
                                if (cont.isActive) cont.resume(null)
                            }
                        })
                    }
                }
            } else {
                withContext(Dispatchers.IO) {
                    @Suppress("DEPRECATION")
                    geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
                }
            }
        }.getOrNull()
        return address?.let(::formatAddress)
    }

    private fun Location.toFix() = LocationFix(
        latitude = latitude,
        longitude = longitude,
        accuracyMeters = if (hasAccuracy()) accuracy else null,
        timeMillis = time,
    )

    companion object {
        const val FRESH_MAX_AGE_MS = 30_000L
        const val CURRENT_TIMEOUT_MS = 10_000L
        const val GEOCODE_TIMEOUT_MS = 8_000L

        /** Plus Code Google (mis. "PQCV+GXH"), dikembalikan Geocoder bila tempat itu tak punya nama. */
        private val PLUS_CODE = Regex("^[23456789CFGHJMPQRVWX]{2,8}\\+[23456789CFGHJMPQRVWX]{0,3}\\b\\s*,?\\s*", RegexOption.IGNORE_CASE)

        /** Ambil nama tempat/jalan, kecamatan, dan kota; buang yang kosong/duplikat/Plus Code. */
        fun formatAddress(address: Address): String? {
            val place = address.featureName?.trim()
                ?.takeUnless { it.isBlank() || it.all { c -> c.isDigit() } || PLUS_CODE.containsMatchIn(it) }
                ?.takeUnless { it == address.subThoroughfare }
            val street = address.thoroughfare
            val first = when {
                place != null && street != null && !place.contains(street) -> "$place, $street"
                else -> place ?: street
            }
            val district = address.subLocality ?: address.locality
            val city = address.subAdminArea ?: address.locality
            val parts = listOfNotNull(first, district, city).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            return parts.joinToString(", ").ifBlank {
                address.getAddressLine(0)?.replace(PLUS_CODE, "")?.trim()?.ifBlank { null }
            }
        }
    }
}
