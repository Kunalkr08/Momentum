package com.momentum.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import com.momentum.app.data.activity.ActivitySyncCoordinator
import com.momentum.app.data.sync.SyncScheduler
import javax.inject.Inject
import com.momentum.app.core.designsystem.theme.MomentumTheme
import com.momentum.app.domain.model.ThemeMode
import com.momentum.app.feature.profile.PreferencesViewModel

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var activitySyncCoordinator: ActivitySyncCoordinator
    @Inject lateinit var syncScheduler: SyncScheduler
    private var preferencesLoaded = false

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        splashScreen.setKeepOnScreenCondition { !preferencesLoaded }
        enableEdgeToEdge()
        setContent {
            val preferencesViewModel: PreferencesViewModel = hiltViewModel()
            val state by preferencesViewModel.state.collectAsStateWithLifecycle()
            val darkTheme = when (state.preferences.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            SideEffect {
                preferencesLoaded = !state.isLoading
                WindowCompat.getInsetsController(window, window.decorView)
                    .isAppearanceLightStatusBars = !darkTheme
            }
            MomentumTheme(darkTheme = darkTheme) {
                MomentumApp(preferencesViewModel)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        activitySyncCoordinator.onForeground()
        syncScheduler.enqueueNow()
    }

    override fun onStop() {
        activitySyncCoordinator.onBackground()
        super.onStop()
    }
}
