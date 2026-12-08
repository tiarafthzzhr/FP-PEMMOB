package com.snapmap.app.data.repository

import com.snapmap.app.data.remote.OsrmApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** Titik sederhana (lat, lng) agar logika rute mudah diuji tanpa osmdroid. */
data class LatLng(val lat: Double, val lng: Double)

/**
 * Rute yang mengikuti jalan (seperti Google Maps) lewat OSRM.
 * Jika offline / server gagal, hasilnya null dan pemanggil memakai garis lurus antar-titik.
 */
@Singleton
class RouteRepository @Inject constructor(private val api: OsrmApi) {

    suspend fun roadRoute(stops: List<LatLng>): List<LatLng>? = withContext(Dispatchers.IO) {
        if (stops.size < 2) return@withContext null
        runCatching {
            val res = api.route(PROFILE, RouteMath.toOsrmCoordinates(RouteMath.sampleWaypoints(stops, MAX_WAYPOINTS)))
            val coords = res.routes.firstOrNull()?.geometry?.coordinates.orEmpty()
            if (res.code != "Ok" || coords.size < 2) null
            else coords.mapNotNull { c -> if (c.size >= 2) LatLng(c[1], c[0]) else null }
        }.getOrNull()
    }

    companion object {
        private const val PROFILE = "foot"
        /** Server demo OSRM membatasi jumlah titik; trip panjang disampel merata. */
        const val MAX_WAYPOINTS = 25
    }
}

/** Perhitungan rute murni (diuji di unit test). */
object RouteMath {
    /** Ambil maksimal [max] titik secara merata, titik awal dan akhir selalu dipertahankan. */
    fun sampleWaypoints(points: List<LatLng>, max: Int): List<LatLng> {
        if (points.size <= max || max < 2) return points
        val step = (points.size - 1).toDouble() / (max - 1)
        return (0 until max).map { i -> points[Math.round(i * step).toInt()] }
    }

    fun toOsrmCoordinates(points: List<LatLng>): String =
        points.joinToString(";") { String.format(Locale.US, "%.6f,%.6f", it.lng, it.lat) }
}
