package com.example.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ResQBridgeApp
import com.example.data.auth.GoogleAuthHelper
import com.example.data.auth.GoogleAuthResult
import com.example.data.local.EmergencyContactEntity
import com.example.data.local.IncidentEntity
import com.example.data.local.UserEntity
import com.example.data.local.UserPreferences
import com.example.data.local.VehicleEntity
import com.example.data.repository.AuthRepository
import com.example.data.repository.AuthResult
import com.example.data.repository.GoogleSignInOutcome
import com.example.data.repository.IncidentRepository
import com.example.data.sync.StatusFetchResult
import com.example.data.sync.SyncResult
import com.example.domain.model.AppLanguage
import com.example.domain.model.AppPreferencesState
import com.example.domain.model.ConfirmationStatus
import com.example.domain.model.DetectionThresholds
import com.example.domain.model.PendingAccidentAlert
import com.example.domain.model.SpeedUnit
import com.example.domain.model.SyncStatus
import com.example.domain.model.ThemeMode
import com.example.service.MonitoringRuntime
import com.example.service.MonitoringState
import com.example.service.NotificationHelper
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PendingGoogleOnboarding(
    val email: String,
    val suggestedName: String,
    val providerUid: String,
    val existingUserId: String? = null
)

data class AuthUiState(
    val isLoading: Boolean = false,
    val isGoogleLoading: Boolean = false,
    val errorMessage: String? = null,
    val pendingGoogleOnboarding: PendingGoogleOnboarding? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class ResQViewModel(
    private val appContext: Context,
    private val authRepository: AuthRepository,
    private val incidentRepository: IncidentRepository,
    private val preferences: UserPreferences,
    private val monitoringRuntime: MonitoringRuntime
) : ViewModel() {

    val activeUserId: StateFlow<String?> = authRepository.activeUserId
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val currentUser: StateFlow<UserEntity?> = activeUserId
        .flatMapLatest { id -> if (id != null) authRepository.observeUser(id) else flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val contacts: StateFlow<List<EmergencyContactEntity>> = activeUserId
        .flatMapLatest { id -> if (id != null) authRepository.observeContacts(id) else flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val vehicle: StateFlow<VehicleEntity?> = activeUserId
        .flatMapLatest { id -> if (id != null) authRepository.observeVehicle(id) else flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val incidents: StateFlow<List<IncidentEntity>> = activeUserId
        .flatMapLatest { id -> if (id != null) incidentRepository.observeForUser(id) else flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val latestIncident: StateFlow<IncidentEntity?> = activeUserId
        .flatMapLatest { id -> if (id != null) incidentRepository.observeLatestForUser(id) else flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val pendingSyncCount: StateFlow<Int> = activeUserId
        .flatMapLatest { id -> if (id != null) incidentRepository.observePendingSyncCount(id) else flowOf(0) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val futureFastApiUrl: StateFlow<String> = preferences.futureFastApiBaseUrl
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    val appPreferences: StateFlow<AppPreferencesState> = preferences.appPreferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppPreferencesState())

    val languageSelectedUserIds: StateFlow<Set<String>?> = preferences.languageSelectedUserIds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val monitoringState: StateFlow<MonitoringState> = monitoringRuntime.state
    val pendingAlert: StateFlow<PendingAccidentAlert?> = monitoringRuntime.pendingAlert

    private val _authUiState = MutableStateFlow(AuthUiState())
    val authUiState: StateFlow<AuthUiState> = _authUiState.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    init {
        viewModelScope.launch {
            val savedId = authRepository.activeUserId.firstOrNull()
            if (!savedId.isNullOrBlank()) {
                val valid = GoogleAuthHelper.verifyActiveSession(appContext)
                if (!valid) {
                    monitoringRuntime.stopMonitoring()
                    authRepository.logout()
                }
            }
        }
    }

    fun clearAuthError() {
        _authUiState.update { it.copy(errorMessage = null) }
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun postFeedback(message: String) {
        _feedbackMessage.value = message
    }

    fun login(email: String, password: String) {
        viewModelScope.launch {
            _authUiState.value = AuthUiState(isLoading = true)
            when (val result = authRepository.login(email, password)) {
                is AuthResult.Success -> {
                    _authUiState.value = AuthUiState(isLoading = false)
                }
                is AuthResult.Error -> {
                    _authUiState.value = AuthUiState(isLoading = false, errorMessage = result.message)
                }
            }
        }
    }

    fun register(
        fullName: String,
        ageText: String,
        phone: String,
        email: String,
        password: String,
        contactName: String,
        contactRelation: String,
        contactPhone: String,
        vehicleMakeModel: String,
        vehiclePlate: String,
        vehicleColor: String,
        vehicleType: String
    ) {
        viewModelScope.launch {
            val age = ageText.toIntOrNull()
            if (age == null) {
                _authUiState.value = AuthUiState(errorMessage = "Enter a valid numeric age.")
                return@launch
            }
            _authUiState.value = AuthUiState(isLoading = true)
            when (
                val result = authRepository.register(
                    fullName = fullName,
                    age = age,
                    phone = phone,
                    email = email,
                    password = password,
                    contactName = contactName,
                    contactRelation = contactRelation,
                    contactPhone = contactPhone,
                    vehicleMakeModel = vehicleMakeModel,
                    vehiclePlate = vehiclePlate,
                    vehicleColor = vehicleColor,
                    vehicleType = vehicleType
                )
            ) {
                is AuthResult.Success -> {
                    _authUiState.value = AuthUiState(isLoading = false)
                    _feedbackMessage.value = "Account created successfully."
                }
                is AuthResult.Error -> {
                    _authUiState.value = AuthUiState(isLoading = false, errorMessage = result.message)
                }
            }
        }
    }

    fun signInWithGoogle(activityContext: Context) {
        viewModelScope.launch {
            _authUiState.value = AuthUiState(isGoogleLoading = true)
            try {
                when (val googleResult = GoogleAuthHelper.signIn(activityContext)) {
                    is GoogleAuthResult.Success -> {
                        when (
                            val outcome = authRepository.evaluateGoogleUser(
                                email = googleResult.email,
                                fullName = googleResult.displayName,
                                providerUid = googleResult.uid,
                                isNewUser = googleResult.isNewUser
                            )
                        ) {
                            is GoogleSignInOutcome.ExistingUser -> {
                                _authUiState.value = AuthUiState()
                                _feedbackMessage.value = "Welcome back, ${outcome.user.fullName}!"
                            }
                            is GoogleSignInOutcome.NeedsProfileCompletion -> {
                                _authUiState.value = AuthUiState(
                                    pendingGoogleOnboarding = PendingGoogleOnboarding(
                                        email = outcome.email,
                                        suggestedName = outcome.suggestedName,
                                        providerUid = outcome.providerUid,
                                        existingUserId = outcome.existingUserId
                                    )
                                )
                            }
                            is GoogleSignInOutcome.Error -> {
                                _authUiState.value = AuthUiState(errorMessage = outcome.message)
                            }
                        }
                    }
                    GoogleAuthResult.Cancelled -> {
                        _authUiState.value = AuthUiState()
                    }
                    is GoogleAuthResult.NotConfigured -> {
                        _authUiState.value = AuthUiState(errorMessage = googleResult.message)
                    }
                    is GoogleAuthResult.Error -> {
                        _authUiState.value = AuthUiState(errorMessage = googleResult.message)
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                _authUiState.update { it.copy(isGoogleLoading = false) }
                throw e
            }
        }
    }

    fun completeGoogleProfile(
        fullName: String,
        ageText: String,
        phone: String,
        contactName: String,
        contactRelation: String,
        contactPhone: String,
        vehicleMakeModel: String,
        vehiclePlate: String,
        vehicleColor: String,
        vehicleType: String
    ) {
        val pending = _authUiState.value.pendingGoogleOnboarding ?: return
        val age = ageText.toIntOrNull()
        if (age == null) {
            _authUiState.update { it.copy(errorMessage = "Enter a valid numeric age.") }
            return
        }
        viewModelScope.launch {
            _authUiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (
                val result = authRepository.completeGoogleProfile(
                    email = pending.email,
                    providerUid = pending.providerUid,
                    existingUserId = pending.existingUserId,
                    fullName = fullName,
                    age = age,
                    phone = phone,
                    contactName = contactName,
                    contactRelation = contactRelation,
                    contactPhone = contactPhone,
                    vehicleMakeModel = vehicleMakeModel,
                    vehiclePlate = vehiclePlate,
                    vehicleColor = vehicleColor,
                    vehicleType = vehicleType
                )
            ) {
                is AuthResult.Success -> {
                    _authUiState.value = AuthUiState()
                    _feedbackMessage.value = "Profile saved. Welcome to ResQBridge!"
                }
                is AuthResult.Error -> {
                    _authUiState.update { it.copy(isLoading = false, errorMessage = result.message) }
                }
            }
        }
    }

    fun cancelGoogleOnboarding() {
        viewModelScope.launch {
            GoogleAuthHelper.signOut(appContext)
            _authUiState.value = AuthUiState()
        }
    }

    fun logout() {
        viewModelScope.launch {
            monitoringRuntime.setSimulatorMode(false)
            monitoringRuntime.stopMonitoring()
            GoogleAuthHelper.signOut(appContext)
            authRepository.logout()
        }
    }

    fun refreshHardwareStatus() {
        monitoringRuntime.refreshHardwareStatus()
    }

    fun toggleMonitoring(enable: Boolean, hasLocationPermission: Boolean) {
        if (enable) {
            monitoringRuntime.startMonitoring(useForegroundService = hasLocationPermission)
        } else {
            monitoringRuntime.stopMonitoring()
        }
    }

    fun saveThresholds(thresholds: DetectionThresholds) {
        viewModelScope.launch {
            preferences.saveThresholds(thresholds)
            _feedbackMessage.value = "Detection thresholds saved."
        }
    }

    fun resetThresholds() {
        viewModelScope.launch {
            preferences.resetThresholds()
            _feedbackMessage.value = "Thresholds reset to initial experimental defaults."
        }
    }

    fun resetSessionPeaks() {
        monitoringRuntime.resetSessionPeaks()
    }

    fun setSimulatorMode(enabled: Boolean) {
        monitoringRuntime.setSimulatorMode(enabled)
        _feedbackMessage.value = if (enabled) {
            "Simulator WebSocket listening — hardware sensors paused."
        } else {
            "Simulator mode stopped."
        }
    }

    fun deleteIncident(incidentId: String) {
        viewModelScope.launch {
            incidentRepository.deleteIncident(incidentId)
            _feedbackMessage.value = "Incident deleted."
        }
    }

    fun deleteAllIncidents() {
        viewModelScope.launch {
            incidentRepository.deleteAllIncidents()
            _feedbackMessage.value = "All incident history cleared."
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            preferences.setThemeMode(mode)
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            preferences.setLanguage(language)
        }
    }

    fun confirmFirstTimeLanguage(language: AppLanguage) {
        val userId = activeUserId.value ?: return
        viewModelScope.launch {
            preferences.markLanguageSelectedForUser(userId, language)
        }
    }

    fun setSpeedUnit(unit: SpeedUnit) {
        viewModelScope.launch {
            preferences.setSpeedUnit(unit)
        }
    }

    fun setAlertVibrationEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setAlertVibrationEnabled(enabled)
        }
    }

    fun setKeepScreenOnWhileMonitoring(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setKeepScreenOnWhileMonitoring(enabled)
        }
    }

    fun saveConfirmationTimeoutSeconds(seconds: Int) {
        viewModelScope.launch {
            preferences.saveConfirmationTimeoutSeconds(seconds)
        }
    }

    fun updateProfile(fullName: String, ageText: String, phone: String) {
        val user = currentUser.value ?: return
        val age = ageText.toIntOrNull() ?: user.age
        viewModelScope.launch {
            authRepository.updateProfile(user, fullName, age, phone)
            _feedbackMessage.value = "Profile updated."
        }
    }

    fun saveEmergencyContact(
        existingId: String?,
        name: String,
        relationship: String,
        phone: String,
        isPrimary: Boolean
    ) {
        val userId = activeUserId.value ?: return
        if (name.isBlank() || phone.isBlank()) {
            _feedbackMessage.value = "Contact name and phone number are required."
            return
        }
        viewModelScope.launch {
            authRepository.saveEmergencyContact(userId, existingId, name, relationship, phone, isPrimary)
            _feedbackMessage.value = "Emergency contact saved."
        }
    }

    fun deleteEmergencyContact(contact: EmergencyContactEntity) {
        viewModelScope.launch {
            authRepository.deleteEmergencyContact(contact)
            _feedbackMessage.value = "Emergency contact removed."
        }
    }

    fun saveVehicle(
        makeModel: String,
        plateNumber: String,
        color: String,
        vehicleType: String
    ) {
        val userId = activeUserId.value ?: return
        viewModelScope.launch {
            authRepository.saveVehicle(
                userId = userId,
                existingId = vehicle.value?.vehicleId,
                makeModel = makeModel,
                plateNumber = plateNumber,
                color = color,
                vehicleType = vehicleType
            )
            _feedbackMessage.value = "Vehicle information saved."
        }
    }

    fun saveFutureFastApiUrl(url: String) {
        viewModelScope.launch {
            preferences.setFutureFastApiBaseUrl(url)
            _feedbackMessage.value = "Future FastAPI base URL saved (local-only mode remains active)."
        }
    }

    fun triggerManualSos(
        userNotes: String,
        hazardInfo: String,
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            val snapshot = monitoringRuntime.readBestAvailableSnapshot()
            val saved = incidentRepository.triggerManualSos(
                reading = snapshot,
                userNotes = userNotes,
                hazardInfo = hazardInfo
            )
            if (saved != null) {
                val synced = saved.syncStatus == SyncStatus.SYNCED_BACKEND_ACK.name
                val title = if (synced) {
                    "Manual SOS Sent to Portal"
                } else {
                    "Manual SOS Queued Locally"
                }
                val message = if (synced) {
                    "Incident ${saved.incidentId} uploaded to Supabase responder database."
                } else {
                    "Incident ${saved.incidentId} saved on device — pending Supabase sync."
                }
                NotificationHelper.showIncidentSavedNotification(
                    context = appContext,
                    incidentId = saved.incidentId,
                    title = title,
                    message = message
                )
                _feedbackMessage.value = if (synced) {
                    "Manual SOS sent to Supabase responder portal (${saved.incidentId})."
                } else {
                    "Manual SOS stored locally — pending Supabase sync (${saved.incidentId})."
                }
                onCreated(saved.incidentId)
            }
        }
    }

    fun resolveConfirmationAlert(
        alert: PendingAccidentAlert,
        status: ConfirmationStatus,
        userNotes: String,
        hazardInfo: String,
        onSaved: (String) -> Unit
    ) {
        viewModelScope.launch {
            monitoringRuntime.clearPendingAlert()
            val saved = incidentRepository.recordAutoDetectedIncident(
                eventId = alert.eventId,
                detectedAtMs = alert.detectedAtMs,
                reading = alert.reading,
                evaluation = alert.evaluation,
                severity = alert.severity,
                confirmationStatus = status,
                userNotes = userNotes,
                hazardInfo = hazardInfo,
                isTestEvent = alert.isTestEvent
            )
            if (saved != null) {
                val synced = saved.syncStatus == SyncStatus.SYNCED_BACKEND_ACK.name
                val title = when {
                    status == ConfirmationStatus.SAFE -> "Marked Safe — Recorded Locally"
                    synced -> "Incident Sent to Portal (${saved.incidentId})"
                    else -> "Incident Queued Locally (${saved.incidentId})"
                }
                val msg = when {
                    status == ConfirmationStatus.SAFE -> "Event ${saved.incidentId} dismissed safe and logged in history."
                    synced -> "Uploaded to Supabase responder database."
                    else -> "Stored locally — pending Supabase sync."
                }
                NotificationHelper.showIncidentSavedNotification(appContext, saved.incidentId, title, msg)
                if (status != ConfirmationStatus.SAFE) {
                    _feedbackMessage.value = if (synced) {
                        "Incident ${saved.incidentId} sent to Supabase responder portal."
                    } else {
                        "Incident ${saved.incidentId} saved locally — pending Supabase sync."
                    }
                }
                onSaved(saved.incidentId)
            }
        }
    }

    fun retrySyncIncident(incidentId: String) {
        viewModelScope.launch {
            when (val result = incidentRepository.retrySyncIncident(incidentId)) {
                is SyncResult.Acknowledged -> {
                    _feedbackMessage.value = "Synced $incidentId to Supabase responder portal."
                }
                is SyncResult.QueuedLocally -> {
                    _feedbackMessage.value = result.message
                }
                is SyncResult.Failed -> {
                    _feedbackMessage.value = result.reason
                }
            }
        }
    }

    fun syncAllPendingIncidents() {
        viewModelScope.launch {
            val (synced, failed, firstError) = incidentRepository.syncAllPendingIncidents()
            _feedbackMessage.value = when {
                synced == 0 && failed == 0 -> "No pending incidents to sync."
                failed == 0 -> "Synced $synced incident(s) to Supabase responder portal."
                synced == 0 -> firstError ?: "Failed to sync $failed incident(s). Check network or Supabase RLS policies."
                else -> "Synced $synced incident(s); $failed failed: ${firstError ?: "unknown error"}"
            }
        }
    }

    fun refreshIncidentStatus(incidentId: String, silent: Boolean = false) {
        viewModelScope.launch {
            when (val result = incidentRepository.refreshIncidentStatusFromPortal(incidentId)) {
                is StatusFetchResult.Success -> {
                    if (!silent) {
                        val remote = result.statuses.firstOrNull { it.incidentId == incidentId }
                        _feedbackMessage.value = if (remote != null) {
                            "Portal status: ${remote.overallStatus} (severity: ${remote.estimatedSeverity})."
                        } else {
                            "Not returned by Supabase (check SELECT RLS policy on incidents)."
                        }
                    }
                }
                is StatusFetchResult.Skipped -> {
                    if (!silent) _feedbackMessage.value = result.reason
                }
                is StatusFetchResult.Failed -> {
                    if (!silent) _feedbackMessage.value = result.reason
                }
            }
        }
    }

    fun refreshAllIncidentStatuses(silent: Boolean = false) {
        viewModelScope.launch {
            when (val result = incidentRepository.refreshAllSyncedIncidents()) {
                is StatusFetchResult.Success -> {
                    if (!silent) {
                        _feedbackMessage.value = "Checked ${result.statuses.size} incident(s) on Supabase portal."
                    }
                }
                is StatusFetchResult.Skipped -> {
                    if (!silent) _feedbackMessage.value = result.reason
                }
                is StatusFetchResult.Failed -> {
                    if (!silent) _feedbackMessage.value = result.reason
                }
            }
        }
    }

    fun observeIncidentById(incidentId: String) = incidentRepository.observeById(incidentId)

    class Factory(private val app: ResQBridgeApp) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ResQViewModel(
                appContext = app.applicationContext,
                authRepository = app.authRepository,
                incidentRepository = app.incidentRepository,
                preferences = app.preferences,
                monitoringRuntime = app.monitoringRuntime
            ) as T
        }
    }
}
