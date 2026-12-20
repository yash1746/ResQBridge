package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.service.NotificationHelper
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
            ResQBridgeTheme {
                ResQAppShell(
                    viewModel = viewModel,
                    initialIncidentId = launchIncidentId
                )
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
