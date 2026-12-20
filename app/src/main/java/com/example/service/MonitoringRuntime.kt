package com.example.service

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.example.data.local.UserPreferences
import com.example.data.sensors.DeviceSensorCollector
import com.example.domain.detection.AccidentDetector
import com.example.domain.detection.RuleBasedDetectionEngine
import com.example.domain.detection.RuleBasedSeverityEstimator
import com.example.domain.detection.SensorPreprocessor
import com.example.domain.detection.SeverityEstimator
import com.example.domain.model.ActivityClassification
import com.example.domain.model.DebugLogEntry
import com.example.domain.model.DetectionEvaluation
import com.example.domain.model.DetectionThresholds
import com.example.domain.model.GpsReading
import com.example.domain.model.PendingAccidentAlert
import com.example.domain.model.PreprocessedReading
import com.example.domain.model.RawAccelSample
import com.example.domain.model.RawGyroSample
import com.example.domain.model.SensorAvailability
import com.example.domain.model.SensorHardwareStatus
import com.example.domain.model.SeverityEstimate
import com.example.domain.model.SeverityLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MonitoringState(
    val isMonitoringActive: Boolean = false,
    val isForegroundServiceRunning: Boolean = false,
    val hardwareStatus: SensorHardwareStatus = SensorHardwareStatus(),
    val latestReading: PreprocessedReading = PreprocessedReading.EMPTY,
    val latestEvaluation: DetectionEvaluation = DetectionEvaluation(
        classification = ActivityClassification.INACTIVE,
        triggeredConditions = emptyList(),
        ruleEvidenceRatio = 0.0,
        inCooldown = false,
        cooldownRemainingSeconds = 0,
        explanation = "Enable monitoring to start reading sensors and evaluating rules."
    ),
    val latestSeverity: SeverityEstimate = SeverityEstimate(
        level = SeverityLevel.UNKNOWN,
        rationale = "Monitoring inactive.",
        contributingConditions = emptyList(),
        reliableDataSufficient = false
    ),
    val thresholds: DetectionThresholds = DetectionThresholds.DEFAULT,
    val debugHistory: List<DebugLogEntry> = emptyList(),
    val statusMessage: String? = null
)

class MonitoringRuntime(
    private val context: Context,
    private val preferences: UserPreferences,
    private val detector: AccidentDetector = RuleBasedDetectionEngine(),
    private val severityEstimator: SeverityEstimator = RuleBasedSeverityEstimator()
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val preprocessor = SensorPreprocessor()

    private val _state = MutableStateFlow(MonitoringState())
    val state: StateFlow<MonitoringState> = _state.asStateFlow()

    private val _pendingAlert = MutableStateFlow<PendingAccidentAlert?>(null)
    val pendingAlert: StateFlow<PendingAccidentAlert?> = _pendingAlert.asStateFlow()

    private var alertVibrationEnabled: Boolean = true
    private var lastDebugAppendMs = 0L

    private val collector = DeviceSensorCollector(context) { accel, gyro, gps, status ->
        handleSensorTick(accel, gyro, gps, status)
    }

    init {
        scope.launch {
            preferences.thresholds.collect { updated ->
                _state.update { it.copy(thresholds = updated) }
            }
        }
        scope.launch {
            preferences.appPreferences.collect { updated ->
                alertVibrationEnabled = updated.alertVibrationEnabled
            }
        }
        refreshHardwareStatus()
    }

    fun refreshHardwareStatus() {
        _state.update { it.copy(hardwareStatus = collector.checkHardwareStatus()) }
    }

    fun startMonitoring(useForegroundService: Boolean) {
        if (_state.value.isMonitoringActive) return
        preprocessor.reset()
        detector.reset()

        val canUseLocationFgs = useForegroundService && collector.hasLocationPermission()
        if (canUseLocationFgs) {
            runCatching {
                val intent = Intent(context, AccidentMonitoringService::class.java).apply {
                    action = AccidentMonitoringService.ACTION_START
                }
                ContextCompat.startForegroundService(context, intent)
            }.onFailure {
                // Fallback to direct in-process collection if OS restricts FGS launch
                collector.start()
            }
        } else {
            collector.start()
        }

        _state.update {
            it.copy(
                isMonitoringActive = true,
                isForegroundServiceRunning = canUseLocationFgs,
                hardwareStatus = collector.checkHardwareStatus(),
                statusMessage = if (canUseLocationFgs) {
                    "Continuous foreground monitoring active."
                } else {
                    "Monitoring active in-app (location permission needed for GPS & background service)."
                },
                latestEvaluation = it.latestEvaluation.copy(
                    classification = ActivityClassification.NORMAL,
                    explanation = "Monitoring started. Collecting and smoothing sensor streams."
                )
            )
        }
    }

    fun stopMonitoring() {
        collector.stop()
        runCatching {
            val intent = Intent(context, AccidentMonitoringService::class.java).apply {
                action = AccidentMonitoringService.ACTION_STOP
            }
            context.startService(intent)
        }
        preprocessor.reset()
        detector.reset()
        _state.update {
            it.copy(
                isMonitoringActive = false,
                isForegroundServiceRunning = false,
                statusMessage = "Monitoring paused.",
                latestEvaluation = DetectionEvaluation(
                    classification = ActivityClassification.INACTIVE,
                    triggeredConditions = emptyList(),
                    ruleEvidenceRatio = 0.0,
                    inCooldown = false,
                    cooldownRemainingSeconds = 0,
                    explanation = "Monitoring is inactive."
                )
            )
        }
    }

    internal fun attachServiceCollector() {
        collector.start()
        _state.update { it.copy(isForegroundServiceRunning = true) }
    }

    internal fun detachServiceCollector() {
        collector.stop()
        _state.update { it.copy(isForegroundServiceRunning = false) }
    }

    fun clearPendingAlert() {
        _pendingAlert.value = null
        NotificationHelper.cancelAccidentConfirmation(context)
    }

    fun readBestAvailableSnapshot(): PreprocessedReading {
        val current = _state.value.latestReading
        if (_state.value.isMonitoringActive && current.timestampMs > 0L) {
            return current
        }
        val oneShotGps = collector.readOneShotLocation()
        return current.copy(
            timestampMs = System.currentTimeMillis(),
            gps = if (oneShotGps.availability != SensorAvailability.UNAVAILABLE) oneShotGps else current.gps
        )
    }

    private fun handleSensorTick(
        accel: RawAccelSample?,
        gyro: RawGyroSample?,
        gps: GpsReading,
        status: SensorHardwareStatus
    ) {
        val now = System.currentTimeMillis()
        val thresholds = _state.value.thresholds

        val preprocessed = preprocessor.process(
            accel = accel,
            accelAvailability = status.accelerometer,
            gyro = gyro,
            gyroAvailability = status.gyroscope,
            gps = gps,
            alpha = thresholds.smoothingAlpha,
            speedWindowSeconds = thresholds.speedWindowSeconds,
            nowMs = now
        )

        val evaluation = detector.evaluate(preprocessed, thresholds)
        val severity = severityEstimator.estimate(preprocessed, evaluation, thresholds)

        val shouldLog = evaluation.classification != ActivityClassification.NORMAL ||
            (now - lastDebugAppendMs >= 750L)

        val updatedHistory = if (shouldLog) {
            lastDebugAppendMs = now
            val entry = DebugLogEntry(
                timestampMs = now,
                accelG = if (preprocessed.accelAvailable) preprocessed.accelMagnitudeG else null,
                gyroDegSec = if (preprocessed.gyroAvailable) preprocessed.gyroMagnitudeDegSec else null,
                speedKmh = preprocessed.gps.speedKmh,
                classification = evaluation.classification,
                note = evaluation.triggeredConditions.firstOrNull()?.label ?: evaluation.classification.label
            )
            (listOf(entry) + _state.value.debugHistory).take(60)
        } else {
            _state.value.debugHistory
        }

        _state.update {
            it.copy(
                hardwareStatus = status,
                latestReading = preprocessed,
                latestEvaluation = evaluation,
                latestSeverity = severity,
                debugHistory = updatedHistory
            )
        }

        if (evaluation.classification == ActivityClassification.POSSIBLE_ACCIDENT &&
            evaluation.eventId != null &&
            _pendingAlert.value == null
        ) {
            val alert = PendingAccidentAlert(
                eventId = evaluation.eventId,
                detectedAtMs = now,
                reading = preprocessed,
                evaluation = evaluation,
                severity = severity,
                timeoutSeconds = thresholds.confirmationTimeoutSeconds
            )
            _pendingAlert.value = alert
            NotificationHelper.showPossibleAccidentAlert(
                context = context,
                eventId = alert.eventId,
                severityLabel = severity.level.label,
                vibrate = alertVibrationEnabled
            )
        }
    }
}
