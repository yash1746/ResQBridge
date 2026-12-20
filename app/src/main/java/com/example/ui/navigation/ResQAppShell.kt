package com.example.ui.navigation

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.service.NotificationHelper
import com.example.ui.screens.AccidentConfirmationScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DetectionScreen
import com.example.ui.screens.GoogleProfileCompletionScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.IncidentDetailScreen
import com.example.ui.screens.IncidentsScreen
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.screens.LanguageOnboardingScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SettingsScreen
import com.example.viewmodel.ResQViewModel

private data class TopDestination(
    val route: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private const val ROUTE_HOME = "home"
private const val ROUTE_DETECTION = "detection"
private const val ROUTE_INCIDENTS = "incidents"
private const val ROUTE_PROFILE = "profile"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_INCIDENT_DETAIL = "incident_detail/{incidentId}"

private val topDestinations = listOf(
    TopDestination(ROUTE_HOME, Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
    TopDestination(ROUTE_DETECTION, Icons.Filled.Sensors, Icons.Outlined.Sensors, "nav_detection"),
    TopDestination(ROUTE_INCIDENTS, Icons.Filled.History, Icons.Outlined.History, "nav_incidents"),
    TopDestination(ROUTE_PROFILE, Icons.Filled.Person, Icons.Outlined.Person, "nav_profile")
)

@Composable
fun ResQAppShell(
    viewModel: ResQViewModel,
    initialIncidentId: String? = null
) {
    val context = LocalContext.current
    val activeUserId by viewModel.activeUserId.collectAsStateWithLifecycle()
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val contacts by viewModel.contacts.collectAsStateWithLifecycle()
    val vehicle by viewModel.vehicle.collectAsStateWithLifecycle()
    val incidents by viewModel.incidents.collectAsStateWithLifecycle()
    val latestIncident by viewModel.latestIncident.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val futureFastApiUrl by viewModel.futureFastApiUrl.collectAsStateWithLifecycle()
    val appPreferences by viewModel.appPreferences.collectAsStateWithLifecycle()
    val languageSelectedUserIds by viewModel.languageSelectedUserIds.collectAsStateWithLifecycle()
    val monitoringState by viewModel.monitoringState.collectAsStateWithLifecycle()
    val pendingAlert by viewModel.pendingAlert.collectAsStateWithLifecycle()
    val authUiState by viewModel.authUiState.collectAsStateWithLifecycle()
    val feedbackMessage by viewModel.feedbackMessage.collectAsStateWithLifecycle()
    val strings = LocalAppStrings.current

    val snackbarHostState = remember { SnackbarHostState() }

    var pendingMonitoringStart by remember { mutableStateOf(false) }
    var notificationsEnabled by remember {
        mutableStateOf(NotificationHelper.hasNotificationPermission(context))
    }

    val hasLocationPermission = {
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        notificationsEnabled = NotificationHelper.hasNotificationPermission(context)
        viewModel.refreshHardwareStatus()
        if (pendingMonitoringStart) {
            pendingMonitoringStart = false
            viewModel.toggleMonitoring(enable = true, hasLocationPermission = hasLocationPermission())
        }
    }

    val notificationOnlyLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationsEnabled = granted || NotificationHelper.hasNotificationPermission(context)
    }

    val requestToggleMonitoring: (Boolean) -> Unit = { enable ->
        if (enable) {
            val needed = buildList {
                if (!hasLocationPermission()) {
                    add(Manifest.permission.ACCESS_COARSE_LOCATION)
                    add(Manifest.permission.ACCESS_FINE_LOCATION)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !NotificationHelper.hasNotificationPermission(context)
                ) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            if (needed.isNotEmpty()) {
                pendingMonitoringStart = true
                permissionLauncher.launch(needed.toTypedArray())
            } else {
                viewModel.toggleMonitoring(enable = true, hasLocationPermission = true)
            }
        } else {
            viewModel.toggleMonitoring(enable = false, hasLocationPermission = hasLocationPermission())
        }
    }

    LaunchedEffect(feedbackMessage) {
        feedbackMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearFeedback()
        }
    }

    if (activeUserId == null) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                val pendingGoogle = authUiState.pendingGoogleOnboarding
                if (pendingGoogle != null) {
                    GoogleProfileCompletionScreen(
                        pending = pendingGoogle,
                        isLoading = authUiState.isLoading,
                        errorMessage = authUiState.errorMessage,
                        onComplete = viewModel::completeGoogleProfile,
                        onCancel = viewModel::cancelGoogleOnboarding
                    )
                } else {
                    AuthScreen(
                        uiState = authUiState,
                        onGoogleSignIn = viewModel::signInWithGoogle,
                        onClearError = viewModel::clearAuthError
                    )
                }
            }
        }
        return
    }

    // Wait briefly until DataStore emits so returning users never see a language-picker flash
    val promptedUsers = languageSelectedUserIds
    if (promptedUsers == null) {
        Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            )
        }
        return
    }

    val signedInUserId = activeUserId ?: return
    if (signedInUserId !in promptedUsers) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                LanguageOnboardingScreen(
                    currentLanguage = appPreferences.language,
                    userName = currentUser?.fullName,
                    onPreviewLanguage = viewModel::setLanguage,
                    onContinue = viewModel::confirmFirstTimeLanguage
                )
            }
        }
        return
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val isSecondaryScreen = currentDestination?.route == ROUTE_INCIDENT_DETAIL ||
        currentDestination?.route == ROUTE_SETTINGS

    LaunchedEffect(initialIncidentId) {
        if (!initialIncidentId.isNullOrBlank()) {
            navController.navigate("incident_detail/$initialIncidentId")
        }
    }

    // Full-screen accident confirmation overlay takes precedence when triggered
    val activeAlert = pendingAlert
    if (activeAlert != null) {
        AccidentConfirmationScreen(
            alert = activeAlert,
            onRespond = { status, notes, hazard ->
                viewModel.resolveConfirmationAlert(activeAlert, status, notes, hazard) { incidentId ->
                    navController.navigate("incident_detail/$incidentId") {
                        launchSingleTop = true
                    }
                }
            }
        )
        return
    }

    val navigateToTop: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail && !isSecondaryScreen) {
                    NavigationBar(
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        topDestinations.forEach { dest ->
                            val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                            val label = when (dest.route) {
                                ROUTE_HOME -> strings.navHome
                                ROUTE_DETECTION -> strings.navDetection
                                ROUTE_INCIDENTS -> strings.navIncidents
                                else -> strings.navProfile
                            }
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTop(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail && !isSecondaryScreen) {
                    NavigationRail {
                        topDestinations.forEach { dest ->
                            val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                            val label = when (dest.route) {
                                ROUTE_HOME -> strings.navHome
                                ROUTE_DETECTION -> strings.navDetection
                                ROUTE_INCIDENTS -> strings.navIncidents
                                else -> strings.navProfile
                            }
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTop(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ROUTE_HOME,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(ROUTE_HOME) {
                        HomeScreen(
                            user = currentUser,
                            primaryContact = contacts.firstOrNull { it.isPrimary } ?: contacts.firstOrNull(),
                            monitoringState = monitoringState,
                            latestIncident = latestIncident,
                            pendingSyncCount = pendingSyncCount,
                            onToggleMonitoring = requestToggleMonitoring,
                            onOpenDetection = { navigateToTop(ROUTE_DETECTION) },
                            onOpenIncident = { id -> navController.navigate("incident_detail/$id") },
                            onManualSos = { notes, hazard ->
                                viewModel.triggerManualSos(notes, hazard) { createdId ->
                                    navController.navigate("incident_detail/$createdId")
                                }
                            }
                        )
                    }

                    composable(ROUTE_DETECTION) {
                        DetectionScreen(
                            monitoringState = monitoringState,
                            speedUnit = appPreferences.speedUnit,
                            onToggleMonitoring = requestToggleMonitoring,
                            onSaveThresholds = viewModel::saveThresholds,
                            onResetThresholds = viewModel::resetThresholds,
                            onResetPeaks = viewModel::resetSessionPeaks,
                            onToggleSimulatorMode = viewModel::setSimulatorMode,
                            onFeedback = viewModel::postFeedback
                        )
                    }

                    composable(ROUTE_INCIDENTS) {
                        IncidentsScreen(
                            incidents = incidents,
                            onOpenIncident = { id -> navController.navigate("incident_detail/$id") },
                            onDeleteIncident = viewModel::deleteIncident,
                            onDeleteAllIncidents = viewModel::deleteAllIncidents,
                            onSyncAllPending = viewModel::syncAllPendingIncidents,
                            onRefreshStatuses = viewModel::refreshAllIncidentStatuses
                        )
                    }

                    composable(ROUTE_PROFILE) {
                        ProfileScreen(
                            user = currentUser,
                            contacts = contacts,
                            vehicle = vehicle,
                            appPreferences = appPreferences,
                            onUpdateProfile = viewModel::updateProfile,
                            onSaveContact = viewModel::saveEmergencyContact,
                            onDeleteContact = viewModel::deleteEmergencyContact,
                            onSaveVehicle = viewModel::saveVehicle,
                            onOpenSettings = { navController.navigate(ROUTE_SETTINGS) },
                            onLogout = viewModel::logout
                        )
                    }

                    composable(ROUTE_SETTINGS) {
                        SettingsScreen(
                            appPreferences = appPreferences,
                            confirmationTimeoutSeconds = monitoringState.thresholds.confirmationTimeoutSeconds,
                            futureFastApiUrl = futureFastApiUrl,
                            notificationsEnabled = notificationsEnabled,
                            onSelectThemeMode = viewModel::setThemeMode,
                            onSelectLanguage = viewModel::setLanguage,
                            onSelectSpeedUnit = viewModel::setSpeedUnit,
                            onToggleAlertVibration = viewModel::setAlertVibrationEnabled,
                            onSelectConfirmationTimeout = viewModel::saveConfirmationTimeoutSeconds,
                            onToggleKeepScreenOn = viewModel::setKeepScreenOnWhileMonitoring,
                            onRequestNotificationPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationOnlyLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            onOpenDetection = {
                                navController.popBackStack()
                                navigateToTop(ROUTE_DETECTION)
                            },
                            onSaveFutureApiUrl = viewModel::saveFutureFastApiUrl,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(
                        route = ROUTE_INCIDENT_DETAIL,
                        arguments = listOf(navArgument("incidentId") { type = NavType.StringType })
                    ) { entry ->
                        val id = entry.arguments?.getString("incidentId").orEmpty()
                        val incident by remember(id) {
                            viewModel.observeIncidentById(id)
                        }.collectAsStateWithLifecycle(initialValue = null)
                        IncidentDetailScreen(
                            incident = incident,
                            onBack = { navController.popBackStack() },
                            onDeleteIncident = viewModel::deleteIncident,
                            onRetrySync = viewModel::retrySyncIncident,
                            onRefreshStatus = viewModel::refreshIncidentStatus
                        )
                    }
                }
            }
        }
    }
}
