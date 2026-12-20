package com.momentum.app

import android.content.Intent
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import com.momentum.app.data.activity.ActivitySyncCoordinator
import com.momentum.app.data.sync.SyncScheduler
import com.momentum.app.data.vault.VaultSession
import com.momentum.app.data.vault.sync.VaultSyncScheduler
import javax.inject.Inject
import com.momentum.app.core.designsystem.theme.MomentumTheme
import com.momentum.app.domain.model.ThemeMode
import com.momentum.app.feature.profile.PreferencesViewModel

@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    @Inject lateinit var activitySyncCoordinator: ActivitySyncCoordinator
    @Inject lateinit var syncScheduler: SyncScheduler
    @Inject lateinit var vaultSession: VaultSession
    @Inject lateinit var vaultSyncScheduler: VaultSyncScheduler
    private var preferencesLoaded = false
    private val showAlarmsRequests = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        splashScreen.setKeepOnScreenCondition { !preferencesLoaded }
        if (savedInstanceState == null) handleIntent(intent)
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
                MomentumApp(preferencesViewModel, showAlarmsRequests = showAlarmsRequests.intValue)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.action == ACTION_SHOW_ALARMS) showAlarmsRequests.intValue++
    }

    override fun onStart() {
        super.onStart()
        activitySyncCoordinator.onForeground()
        syncScheduler.enqueueNow()
        vaultSyncScheduler.enqueueNow()
    }

    override fun onStop() {
        activitySyncCoordinator.onBackground()
        // Passwords lock as soon as the app leaves the screen, unless a face or PIN check is showing.
        if (!isChangingConfigurations && !vaultPromptShowing()) vaultSession.lock()
        super.onStop()
    }

    private fun vaultPromptShowing(): Boolean =
        supportFragmentManager.fragments.any { it.javaClass.name.startsWith("androidx.biometric") }

    companion object {
        /** Opens the scheduled alarms list, e.g. from the status-bar alarm icon or a reminder. */
        const val ACTION_SHOW_ALARMS = "com.momentum.app.action.SHOW_ALARMS"
    }
}
