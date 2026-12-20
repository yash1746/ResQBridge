package com.example

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.ThemeMode
import com.example.service.NotificationHelper
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.i18n.LocalScreenStrings
import com.example.ui.i18n.screenStringsFor
import com.example.ui.i18n.stringsFor
import com.example.ui.navigation.ResQAppShell
import com.example.ui.theme.ResQBridgeTheme
import com.example.viewmodel.ResQViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: ResQViewModel by viewModels {
        ResQViewModel.Factory(application as ResQBridgeApp)
    }

    private var launchIncidentId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIntent(intent)
        enableEdgeToEdge()
        setContent {
            val appPrefs by viewModel.appPreferences.collectAsStateWithLifecycle()
            val monitoringState by viewModel.monitoringState.collectAsStateWithLifecycle()

            val systemDark = isSystemInDarkTheme()
            val useDarkTheme = when (appPrefs.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            val shouldKeepScreenOn =
                appPrefs.keepScreenOnWhileMonitoring && monitoringState.isMonitoringActive

            DisposableEffect(shouldKeepScreenOn) {
                if (shouldKeepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                onDispose {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            CompositionLocalProvider(
                LocalAppStrings provides stringsFor(appPrefs.language),
                LocalScreenStrings provides screenStringsFor(appPrefs.language)
            ) {
                ResQBridgeTheme(darkTheme = useDarkTheme) {
                    ResQAppShell(
                        viewModel = viewModel,
                        initialIncidentId = launchIncidentId
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        launchIncidentId = intent?.getStringExtra(NotificationHelper.EXTRA_OPEN_INCIDENT_ID)
    }
}
