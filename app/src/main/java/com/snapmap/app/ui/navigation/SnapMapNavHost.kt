package com.snapmap.app.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.navDeepLink
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.snapmap.app.ui.components.SnapMapBottomBar
import com.snapmap.app.ui.screens.camera.CameraScreen
import com.snapmap.app.ui.screens.entrydetail.EntryDetailScreen
import com.snapmap.app.ui.screens.entryeditor.EntryEditorScreen
import com.snapmap.app.ui.screens.locationpicker.LocationPickerScreen
import com.snapmap.app.ui.screens.map.MapScreen
import com.snapmap.app.ui.screens.onboarding.OnboardingScreen
import com.snapmap.app.ui.screens.passport.PassportScreen
import com.snapmap.app.ui.screens.share.ShareScreen
import com.snapmap.app.ui.screens.tripdetail.TripDetailScreen
import com.snapmap.app.ui.screens.settings.SettingsScreen
import com.snapmap.app.ui.screens.stats.StatsScreen
import com.snapmap.app.ui.screens.trips.TripsScreen

private const val TRANSITION_MS = 350

/** Indeks tab untuk menentukan arah geser (kiri/kanan) saat berpindah tab. -1 = bukan tab. */
private fun NavBackStackEntry.tabIndex(): Int =
    TopLevelDestination.entries.indexOfFirst { it.screen.route == destination.route }

private fun AnimatedContentTransitionScope<NavBackStackEntry>.isTabSwitch(): Boolean =
    initialState.tabIndex() >= 0 && targetState.tabIndex() >= 0

private fun AnimatedContentTransitionScope<NavBackStackEntry>.slideDirection(): SlideDirection =
    if (targetState.tabIndex() >= initialState.tabIndex()) SlideDirection.Start else SlideDirection.End

/**
 * Host navigasi utama. Bottom navigation hanya tampil di 4 layar top-level
 * (map, trips, stats, settings) sesuai Bagian 11.
 */
@Composable
fun SnapMapNavHost(
    startDestination: String,
    deepLinkIntents: Flow<Intent> = emptyFlow(),
    navController: NavHostController = rememberNavController(),
) {
    LaunchedEffect(navController) {
        deepLinkIntents.collect { navController.handleDeepLink(it) }
    }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = TopLevelDestination.entries.any { it.screen.route == currentRoute }

    Scaffold(
        // Inset diatur per layar agar header/peta bisa tampil di belakang status bar
        contentWindowInsets = WindowInsets(0),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBottomBar) {
                SnapMapBottomBar(
                    currentRoute = currentRoute,
                    onSelect = { destination ->
                        navController.navigate(destination.screen.route) {
                            // Pola standar bottom nav: tidak menumpuk back stack,
                            // state tiap tab disimpan & dipulihkan.
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.padding(innerPadding),
            // Antar tab: geser searah tab + fade. Layar detail (kamera/editor): zoom + fade.
            enterTransition = {
                if (isTabSwitch()) slideIntoContainer(slideDirection(), tween(TRANSITION_MS)) { it / 6 } + fadeIn(tween(TRANSITION_MS))
                else scaleIn(tween(TRANSITION_MS), initialScale = 0.92f) + fadeIn(tween(TRANSITION_MS))
            },
            exitTransition = {
                if (isTabSwitch()) slideOutOfContainer(slideDirection(), tween(TRANSITION_MS)) { it / 6 } + fadeOut(tween(TRANSITION_MS / 2))
                else fadeOut(tween(TRANSITION_MS / 2))
            },
            popEnterTransition = {
                if (isTabSwitch()) slideIntoContainer(slideDirection(), tween(TRANSITION_MS)) { it / 6 } + fadeIn(tween(TRANSITION_MS))
                else fadeIn(tween(TRANSITION_MS))
            },
            popExitTransition = {
                if (isTabSwitch()) slideOutOfContainer(slideDirection(), tween(TRANSITION_MS)) { it / 6 } + fadeOut(tween(TRANSITION_MS / 2))
                else scaleOut(tween(TRANSITION_MS), targetScale = 0.92f) + fadeOut(tween(TRANSITION_MS))
            },
        ) {
            composable(Screen.Onboarding.route) {
                OnboardingScreen(onFinished = {
                    navController.navigate(Screen.Map.route) {
                        popUpTo(Screen.Onboarding.route) { inclusive = true }
                    }
                })
            }

            composable(Screen.Map.route) { entry ->
                val savedHandle = entry.savedStateHandle
                MapScreen(
                    savedPlaceFlow = savedHandle.getStateFlow<String?>(Screen.RESULT_ENTRY_SAVED, null),
                    onSavedMessageShown = { savedHandle[Screen.RESULT_ENTRY_SAVED] = null },
                    focusEntryFlow = savedHandle.getStateFlow<Long?>(Screen.RESULT_FOCUS_ENTRY, null),
                    onFocusConsumed = { savedHandle[Screen.RESULT_FOCUS_ENTRY] = null },
                    onOpenCamera = { navController.navigate(Screen.Camera.open()) { launchSingleTop = true } },
                    onOpenEditor = { path -> navController.navigate(Screen.EntryEditor.newEntry(path)) },
                    onOpenDetail = { id -> navController.navigate(Screen.EntryDetail.of(id)) },
                    onOpenTrip = { id -> navController.navigate(Screen.TripDetail.of(id)) },
                )
            }
            composable(Screen.Trips.route) {
                TripsScreen(
                    onOpenTrip = { id -> navController.navigate(Screen.TripDetail.of(id)) },
                    onOpenPassport = { navController.navigate(Screen.Passport.route) },
                )
            }
            composable(
                route = Screen.TripDetail.route,
                arguments = listOf(navArgument(Screen.ARG_TRIP_ID) { type = NavType.LongType }),
                deepLinks = listOf(navDeepLink { uriPattern = "snapmap://trip/{${Screen.ARG_TRIP_ID}}" }),
            ) {
                TripDetailScreen(
                    onBack = { navController.popBackStack() },
                    onOpenEntry = { id -> navController.navigate(Screen.EntryDetail.of(id)) },
                    onShare = { id -> navController.navigate(Screen.Share.trip(id)) },
                    onOpenCamera = { id -> navController.navigate(Screen.Camera.open(id)) { launchSingleTop = true } },
                    onOpenEditor = { path, id -> navController.navigate(Screen.EntryEditor.newEntry(path, id)) },
                )
            }
            composable(
                route = Screen.Share.route,
                arguments = listOf(
                    navArgument(Screen.ARG_ENTRY_ID) { type = NavType.LongType; defaultValue = Screen.NO_ID },
                    navArgument(Screen.ARG_TRIP_ID) { type = NavType.LongType; defaultValue = Screen.NO_ID },
                ),
            ) {
                ShareScreen(
                    onBack = { navController.popBackStack() },
                    onOpenCamera = { id -> navController.navigate(Screen.Camera.open(id)) { launchSingleTop = true } },
                    onOpenEditor = { path, id -> navController.navigate(Screen.EntryEditor.newEntry(path, id)) },
                )
            }
            composable(Screen.Passport.route) {
                PassportScreen(onBack = { navController.popBackStack() })
            }
            composable(Screen.Stats.route) { StatsScreen(onOpenPassport = { navController.navigate(Screen.Passport.route) }) }
            composable(Screen.Settings.route) { SettingsScreen() }

            composable(
                Screen.Camera.route,
                arguments = listOf(
                    navArgument(Screen.ARG_TRIP_ID) { type = NavType.LongType; defaultValue = Screen.NO_ID },
                ),
                deepLinks = listOf(navDeepLink { uriPattern = "snapmap://camera" }),
            ) { camEntry ->
                val camTripId = camEntry.arguments?.getLong(Screen.ARG_TRIP_ID, Screen.NO_ID)
                    ?.takeIf { it != Screen.NO_ID }
                CameraScreen(
                    onClose = { navController.popBackStack() },
                    onPhotoReady = { path ->
                        // Kamera diganti editor agar tombol kembali dari editor langsung ke layar asal
                        navController.navigate(Screen.EntryEditor.newEntry(path, camTripId)) {
                            popUpTo(Screen.Camera.route) { inclusive = true }
                        }
                    },
                )
            }

            composable(
                route = Screen.EntryEditor.route,
                arguments = listOf(
                    navArgument(Screen.ARG_PHOTO_PATH) { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument(Screen.ARG_ENTRY_ID) { type = NavType.LongType; defaultValue = Screen.NO_ID },
                    navArgument(Screen.ARG_TRIP_ID) { type = NavType.LongType; defaultValue = Screen.NO_ID },
                ),
            ) { entry ->
                val handle = entry.savedStateHandle
                EntryEditorScreen(
                    pickedLocationFlow = handle.getStateFlow<DoubleArray?>(Screen.RESULT_PICKED_LOCATION, null),
                    onPickedLocationConsumed = { handle[Screen.RESULT_PICKED_LOCATION] = null },
                    onPickOnMap = { lat, lng -> navController.navigate(Screen.LocationPicker.of(lat, lng)) },
                    onSaved = { placeName ->
                        // Edit dari Detail → kembali ke Detail; entri baru → kembali ke Peta + snackbar
                        // Ditambahkan dari halaman Trip / Bagikan → kembali ke sana
                        val prevRoute = navController.previousBackStackEntry?.destination?.route
                        if (prevRoute == Screen.EntryDetail.route || prevRoute == Screen.TripDetail.route || prevRoute == Screen.Share.route) {
                            navController.popBackStack()
                        } else {
                            val returnedToMap = navController.popBackStack(Screen.Map.route, inclusive = false)
                            if (!returnedToMap) navController.navigate(Screen.Map.route)
                            navController.currentBackStackEntry?.savedStateHandle?.set(Screen.RESULT_ENTRY_SAVED, placeName ?: "")
                        }
                    },
                    onClose = { navController.popBackStack() },
                )
            }

            composable(
                route = Screen.EntryDetail.route,
                arguments = listOf(navArgument(Screen.ARG_ENTRY_ID) { type = NavType.LongType }),
            ) {
                EntryDetailScreen(
                    onBack = { navController.popBackStack() },
                    onEdit = { id -> navController.navigate(Screen.EntryEditor.edit(id)) },
                    onShare = { id -> navController.navigate(Screen.Share.entry(id)) },
                    onShowOnMap = { id ->
                        val returnedToMap = navController.popBackStack(Screen.Map.route, inclusive = false)
                        if (!returnedToMap) navController.navigate(Screen.Map.route)
                        navController.currentBackStackEntry?.savedStateHandle?.set(Screen.RESULT_FOCUS_ENTRY, id)
                    },
                )
            }

            composable(
                route = Screen.LocationPicker.route,
                arguments = listOf(
                    navArgument(Screen.ARG_LAT) { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument(Screen.ARG_LNG) { type = NavType.StringType; nullable = true; defaultValue = null },
                ),
            ) { entry ->
                val args = entry.arguments
                LocationPickerScreen(
                    initialLat = args?.getString(Screen.ARG_LAT)?.toDoubleOrNull(),
                    initialLng = args?.getString(Screen.ARG_LNG)?.toDoubleOrNull(),
                    onPicked = { lat, lng ->
                        navController.previousBackStackEntry?.savedStateHandle
                            ?.set(Screen.RESULT_PICKED_LOCATION, doubleArrayOf(lat, lng))
                        navController.popBackStack()
                    },
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }
}
