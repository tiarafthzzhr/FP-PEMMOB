package com.snapmap.app.data.remote

import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * OSRM (Open Source Routing Machine), server demo publik project-osrm.org.
 * Dipakai untuk menggambar rute yang mengikuti jalan di poster rute trip. Tanpa API key.
 */
interface OsrmApi {
    /** [coordinates] format OSRM: "lng,lat;lng,lat;..." */
    @GET("route/v1/{profile}/{coordinates}")
    suspend fun route(
        @Path("profile") profile: String,
        @Path("coordinates", encoded = true) coordinates: String,
        @Query("overview") overview: String = "full",
        @Query("geometries") geometries: String = "geojson",
    ): OsrmResponse
}

@Serializable
data class OsrmResponse(val code: String, val routes: List<OsrmRoute> = emptyList())

@Serializable
data class OsrmRoute(val geometry: OsrmGeometry, val distance: Double = 0.0)

/** GeoJSON LineString: setiap titik [lng, lat]. */
@Serializable
data class OsrmGeometry(val coordinates: List<List<Double>> = emptyList())
