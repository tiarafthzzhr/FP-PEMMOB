package com.snapmap.app.ui.screens.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.snapmap.app.data.preferences.UserPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val preferences: UserPreferences,
) : ViewModel() {
    /** Tandai onboarding selesai (tidak tampil lagi), lalu jalankan [onDone]. */
    fun finish(onDone: () -> Unit) {
        viewModelScope.launch {
            preferences.setOnboardingDone(true)
            onDone()
        }
    }
}
