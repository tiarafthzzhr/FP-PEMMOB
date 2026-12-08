package com.snapmap.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.snapmap.app.ui.navigation.SnapMapNavHost
import com.snapmap.app.ui.theme.SnapMapTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableSharedFlow

/** Satu-satunya Activity; seluruh layar adalah Composable yang diatur oleh NavHost. */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    /** Deep link yang datang saat Activity sudah terbuka (launchMode singleTop → onNewIntent). */
    private val newIntents = MutableSharedFlow<Intent>(extraBufferCapacity = 1)

    override fun onCreate(savedInstanceState: Bundle?) {
        // Ikon status bar selalu terang karena bagian atas layar berupa header gradien / peta ber-scrim.
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        setContent {
            val override by viewModel.darkThemeOverride.collectAsStateWithLifecycle()
            SnapMapTheme(darkTheme = override ?: isSystemInDarkTheme()) {
                val startRoute by viewModel.startRoute.collectAsStateWithLifecycle()
                val route = startRoute
                if (route == null) {
                    // Sangat singkat: menunggu flag onboarding dari DataStore
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
                } else {
                    // Deep link saat cold start ditangani otomatis oleh NavHost dari intent Activity
                    SnapMapNavHost(startDestination = route, deepLinkIntents = newIntents)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        newIntents.tryEmit(intent)
    }
}
