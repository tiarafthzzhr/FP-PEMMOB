package com.snapmap.app.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.snapmap.app.domain.model.CaptionStyle
import com.snapmap.app.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Snapshot pengaturan pengguna. */
data class AppSettings(
    val onboardingDone: Boolean = false,
    val shakeToSnap: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val newPlaceReminder: Boolean = true,
    val cloudAiEnabled: Boolean = true,
    val captionStyle: CaptionStyle = CaptionStyle.SANTAI,
)

/**
 * Data penghitung langkah trip yang harus bertahan walau aplikasi ditutup / HP restart.
 * Langkah trip = (nilaiSensor - baseline) + accumulated. Lihat StepCounterSensor (Fase 5).
 */
data class StepState(
    val tripId: Long = NO_TRIP,
    /** Nilai TYPE_STEP_COUNTER saat trip dimulai (atau saat counter ter-reset setelah reboot). */
    val baseline: Float = NO_BASELINE,
    /** Langkah yang sudah terhitung sebelum counter ter-reset. */
    val accumulated: Int = 0,
) {
    companion object {
        const val NO_TRIP = -1L
        const val NO_BASELINE = -1f
    }
}

/** Pembungkus DataStore Preferences: flag onboarding, pengaturan, dan state step counter. */
@Singleton
class UserPreferences @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    private object Keys {
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val SHAKE_TO_SNAP = booleanPreferencesKey("shake_to_snap")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val NEW_PLACE_REMINDER = booleanPreferencesKey("new_place_reminder")
        val CLOUD_AI = booleanPreferencesKey("cloud_ai_enabled")
        val CAPTION_STYLE = stringPreferencesKey("caption_style")

        val STEP_TRIP_ID = longPreferencesKey("step_trip_id")
        val STEP_BASELINE = floatPreferencesKey("step_baseline")
        val STEP_ACCUMULATED = intPreferencesKey("step_accumulated")
    }

    val settings: Flow<AppSettings> = dataStore.data.map { p ->
        val defaults = AppSettings()
        AppSettings(
            onboardingDone = p[Keys.ONBOARDING_DONE] ?: defaults.onboardingDone,
            shakeToSnap = p[Keys.SHAKE_TO_SNAP] ?: defaults.shakeToSnap,
            themeMode = p[Keys.THEME_MODE].toEnumOr(defaults.themeMode),
            newPlaceReminder = p[Keys.NEW_PLACE_REMINDER] ?: defaults.newPlaceReminder,
            cloudAiEnabled = p[Keys.CLOUD_AI] ?: defaults.cloudAiEnabled,
            captionStyle = p[Keys.CAPTION_STYLE].toEnumOr(defaults.captionStyle),
        )
    }

    val stepState: Flow<StepState> = dataStore.data.map { p ->
        StepState(
            tripId = p[Keys.STEP_TRIP_ID] ?: StepState.NO_TRIP,
            baseline = p[Keys.STEP_BASELINE] ?: StepState.NO_BASELINE,
            accumulated = p[Keys.STEP_ACCUMULATED] ?: 0,
        )
    }

    suspend fun getStepState(): StepState = stepState.first()

    suspend fun setOnboardingDone(done: Boolean) = dataStore.edit { it[Keys.ONBOARDING_DONE] = done }
    suspend fun setShakeToSnap(enabled: Boolean) = dataStore.edit { it[Keys.SHAKE_TO_SNAP] = enabled }
    suspend fun setThemeMode(mode: ThemeMode) = dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    suspend fun setNewPlaceReminder(enabled: Boolean) = dataStore.edit { it[Keys.NEW_PLACE_REMINDER] = enabled }
    suspend fun setCloudAiEnabled(enabled: Boolean) = dataStore.edit { it[Keys.CLOUD_AI] = enabled }
    suspend fun setCaptionStyle(style: CaptionStyle) = dataStore.edit { it[Keys.CAPTION_STYLE] = style.name }

    suspend fun saveStepState(state: StepState) = dataStore.edit {
        it[Keys.STEP_TRIP_ID] = state.tripId
        it[Keys.STEP_BASELINE] = state.baseline
        it[Keys.STEP_ACCUMULATED] = state.accumulated
    }

    suspend fun clearStepState() = dataStore.edit {
        it.remove(Keys.STEP_TRIP_ID)
        it.remove(Keys.STEP_BASELINE)
        it.remove(Keys.STEP_ACCUMULATED)
    }

    /** Untuk "Hapus semua data": reset semuanya kecuali flag onboarding. */
    suspend fun resetAllExceptOnboarding() = dataStore.edit { prefs ->
        val onboarding = prefs[Keys.ONBOARDING_DONE]
        prefs.clear()
        if (onboarding != null) prefs[Keys.ONBOARDING_DONE] = onboarding
    }
}

private inline fun <reified T : Enum<T>> String?.toEnumOr(default: T): T =
    this?.let { name -> enumValues<T>().firstOrNull { it.name == name } } ?: default
