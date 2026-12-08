package com.snapmap.app.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.snapmap.app.BuildConfig
import com.snapmap.app.data.preferences.AppSettings
import com.snapmap.app.data.preferences.UserPreferences
import com.snapmap.app.data.repository.DataResetRepository
import com.snapmap.app.data.sample.SampleDataGenerator
import com.snapmap.app.domain.model.CaptionStyle
import com.snapmap.app.domain.model.ThemeMode
import com.snapmap.app.sensor.DeviceSensors
import com.snapmap.app.service.TripServiceController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Satu baris info sensor: nama (resource) + tersedia/tidak. */
data class SensorStatus(val nameRes: Int, val available: Boolean)

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val versionName: String = BuildConfig.VERSION_NAME,
    /** true jika GEMINI_API_KEY di local.properties terisi. */
    val isGeminiKeyConfigured: Boolean = BuildConfig.GEMINI_API_KEY.isNotBlank(),
    val sensors: List<SensorStatus> = emptyList(),
    val hasLightSensor: Boolean = false,
    val isDebug: Boolean = BuildConfig.DEBUG,
    val isBusy: Boolean = false,
)

sealed interface SettingsEvent {
    data object SampleCreated : SettingsEvent
    data object DataDeleted : SettingsEvent
    data object Failed : SettingsEvent
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferences: UserPreferences,
    private val sensors: DeviceSensors,
    private val sampleData: SampleDataGenerator,
    private val dataReset: DataResetRepository,
    private val serviceController: TripServiceController,
) : ViewModel() {

    private val busy = MutableStateFlow(false)
    private val _events = Channel<SettingsEvent>(Channel.BUFFERED)
    val events: Flow<SettingsEvent> = _events.receiveAsFlow()

    private val sensorList = listOf(
        SensorStatus(com.snapmap.app.R.string.sensor_compass, sensors.hasCompass),
        SensorStatus(com.snapmap.app.R.string.sensor_rotation, sensors.hasRotationVector),
        SensorStatus(com.snapmap.app.R.string.sensor_accelerometer, sensors.hasAccelerometer),
        SensorStatus(com.snapmap.app.R.string.sensor_gyroscope, sensors.hasGyroscope),
        SensorStatus(com.snapmap.app.R.string.sensor_light, sensors.hasLight),
        SensorStatus(com.snapmap.app.R.string.sensor_step_counter, sensors.hasStepCounter),
        SensorStatus(com.snapmap.app.R.string.sensor_step_detector, sensors.hasStepDetector),
    )

    val uiState: StateFlow<SettingsUiState> = combine(preferences.settings, busy) { s, b ->
        SettingsUiState(settings = s, sensors = sensorList, hasLightSensor = sensors.hasLight, isBusy = b)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState(sensors = sensorList))

    fun setShake(v: Boolean) = viewModelScope.launch { preferences.setShakeToSnap(v) }
    fun setReminder(v: Boolean) = viewModelScope.launch { preferences.setNewPlaceReminder(v) }
    fun setCloudAi(v: Boolean) = viewModelScope.launch { preferences.setCloudAiEnabled(v) }
    fun setTheme(mode: ThemeMode) = viewModelScope.launch { preferences.setThemeMode(mode) }
    fun setCaptionStyle(style: CaptionStyle) = viewModelScope.launch { preferences.setCaptionStyle(style) }

    fun createSampleData() = runBusy(SettingsEvent.SampleCreated) { sampleData.generate() }

    fun deleteAll() = runBusy(SettingsEvent.DataDeleted) {
        serviceController.stop()
        dataReset.deleteAll()
    }

    private fun runBusy(success: SettingsEvent, block: suspend () -> Unit) {
        if (busy.value) return
        viewModelScope.launch {
            busy.value = true
            val ok = runCatching { block() }.isSuccess
            busy.value = false
            _events.send(if (ok) success else SettingsEvent.Failed)
        }
    }
}
