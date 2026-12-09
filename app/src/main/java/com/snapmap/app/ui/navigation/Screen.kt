package com.snapmap.app.ui.navigation

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Luggage
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Luggage
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import com.snapmap.app.R

/** Daftar route aplikasi (Bagian 11). Route lain ditambahkan di fase fiturnya. */
sealed class Screen(val route: String) {
    data object Onboarding : Screen("onboarding")
    data object Map : Screen("map")
    data object Trips : Screen("trips")
    data object Stats : Screen("stats")
    data object Settings : Screen("settings")
    /** Kamera. tripId opsional: foto langsung dimasukkan ke trip itu (dari halaman Trip). */
    data object Camera : Screen("camera?$ARG_TRIP_ID={$ARG_TRIP_ID}") {
        fun open(tripId: Long? = null) = if (tripId != null) "camera?$ARG_TRIP_ID=$tripId" else "camera"
    }

    /** Editor entri: entri baru (photoPath, tripId opsional) atau mode edit (entryId). */
    data object EntryEditor : Screen(
        "entry_editor?$ARG_PHOTO_PATH={$ARG_PHOTO_PATH}&$ARG_ENTRY_ID={$ARG_ENTRY_ID}&$ARG_TRIP_ID={$ARG_TRIP_ID}"
    ) {
        fun newEntry(photoPath: String, tripId: Long? = null) =
            "entry_editor?$ARG_PHOTO_PATH=${Uri.encode(photoPath)}" + (tripId?.let { "&$ARG_TRIP_ID=$it" } ?: "")
        fun edit(entryId: Long) = "entry_editor?$ARG_ENTRY_ID=$entryId"
    }

    /** Detail entri foto. */
    data object EntryDetail : Screen("entry_detail/{$ARG_ENTRY_ID}") {
        fun of(entryId: Long) = "entry_detail/$entryId"
    }

    /** Pilih lokasi manual di peta. lat/lng awal opsional (string agar bisa kosong). */
    data object LocationPicker : Screen("location_picker?$ARG_LAT={$ARG_LAT}&$ARG_LNG={$ARG_LNG}") {
        fun of(lat: Double?, lng: Double?) =
            if (lat != null && lng != null) "location_picker?$ARG_LAT=$lat&$ARG_LNG=$lng" else "location_picker"
    }

    data object TripDetail : Screen("trip_detail/{$ARG_TRIP_ID}") {
        fun of(tripId: Long) = "trip_detail/$tripId"
    }

    /** Bagikan jurnal: satu entri (entryId) atau satu trip (tripId). */
    data object Share : Screen("share?$ARG_ENTRY_ID={$ARG_ENTRY_ID}&$ARG_TRIP_ID={$ARG_TRIP_ID}") {
        fun entry(entryId: Long) = "share?$ARG_ENTRY_ID=$entryId"
        fun trip(tripId: Long) = "share?$ARG_TRIP_ID=$tripId"
    }

    /** Koleksi Stempel Paspor Surabaya. */
    data object Passport : Screen("passport")

    companion object {
        const val ARG_TRIP_ID = "tripId"
        const val ARG_LAT = "lat"
        const val ARG_LNG = "lng"
        /** Kunci savedStateHandle: hasil pemilih lokasi (DoubleArray [lat, lng]). */
        const val RESULT_PICKED_LOCATION = "picked_location"
        /** Kunci savedStateHandle: id entri yang harus difokuskan di Peta. */
        const val RESULT_FOCUS_ENTRY = "focus_entry"
        const val ARG_PHOTO_PATH = "photoPath"
        const val ARG_ENTRY_ID = "entryId"
        const val NO_ID = -1L

        /** Kunci savedStateHandle: pesan "entri tersimpan" untuk ditampilkan di Peta. */
        const val RESULT_ENTRY_SAVED = "entry_saved"
    }
}

/** Item bottom navigation: Peta · Trip · Statistik · Pengaturan. */
enum class TopLevelDestination(
    val screen: Screen,
    @param:StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    MAP(Screen.Map, R.string.nav_map, Icons.Filled.Map, Icons.Outlined.Map),
    TRIPS(Screen.Trips, R.string.nav_trips, Icons.Filled.Luggage, Icons.Outlined.Luggage),
    STATS(Screen.Stats, R.string.nav_stats, Icons.Filled.BarChart, Icons.Outlined.BarChart),
    SETTINGS(Screen.Settings, R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings),
}
