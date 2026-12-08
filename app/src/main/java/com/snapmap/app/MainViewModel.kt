package com.snapmap.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.snapmap.app.data.preferences.UserPreferences
import com.snapmap.app.data.repository.TripRepository
import com.snapmap.app.domain.model.ThemeMode
import com.snapmap.app.sensor.AutoThemeLogic
import com.snapmap.app.sensor.DeviceSensors
import com.snapmap.app.service.TripServiceController
import com.snapmap.app.ui.navigation.Screen
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Layar awal, tema (termasuk tema otomatis dari sensor cahaya), dan memulihkan service trip. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MainViewModel @Inject constructor(
    preferences: UserPreferences,
    sensors: DeviceSensors,
    tripRepository: TripRepository,
    serviceController: TripServiceController,
) : ViewModel() {
    /** null = masih membaca DataStore. Hanya dibaca sekali agar NavHost tidak dibuat ulang. */
    val startRoute: StateFlow<String?> = flow {
        val done = preferences.settings.first().onboardingDone
        emit(if (done) Screen.Map.route else Screen.Onboarding.route)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /**
     * Paksaan tema: true = gelap, false = terang, null = ikuti sistem.
     * Mode AUTO memakai sensor cahaya (histeresis 10/30 lux); tanpa sensor cahaya → ikuti sistem.
     */
    val darkThemeOverride: StateFlow<Boolean?> = preferences.settings
        .map { it.themeMode }
        .distinctUntilChanged()
        .flatMapLatest { mode ->
            when (mode) {
                ThemeMode.LIGHT -> flowOf(false)
                ThemeMode.DARK -> flowOf(true)
                ThemeMode.SYSTEM -> flowOf(null)
                ThemeMode.AUTO -> if (!sensors.hasLight) flowOf(null) else sensors.light()
                    .runningFold<Float, Boolean?>(null) { dark, lux -> AutoThemeLogic.isDark(lux, dark ?: false) }
                    .distinctUntilChanged()
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        // Trip masih aktif saat aplikasi dibuka (mis. setelah HP restart) → nyalakan lagi service-nya
        viewModelScope.launch {
            if (tripRepository.getActive() != null) serviceController.start()
        }
    }
}
