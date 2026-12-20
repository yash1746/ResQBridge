package com.example.service

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.example.data.local.UserPreferences
import com.example.data.sensors.DeviceSensorCollector
import com.example.data.sensors.SensorEventSource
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
import com.example.domain.model.SensorGraphPoint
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
    val accelHistory: List<SensorGraphPoint> = emptyList(),
    val gyroHistory: List<SensorGraphPoint> = emptyList(),
    val speedHistory: List<Pair<Long, Float>> = emptyList(),
    val sessionPeakAccelG: Double = 0.0,
    val sessionPeakGyroDegSec: Double = 0.0,
    val debugHistory: List<DebugLogEntry> = emptyList(),
    val statusMessage: String? = null
)

class MonitoringRuntime(
    private val context: Context,
    private val preferences: UserPreferences,
    private val detector: AccidentDetector = RuleBasedDetectionEngine(),
    private val severityEstimator: SeverityEstimator = RuleBasedSeverityEstimator()
) {
    companion object {
        private const val MAX_GRAPH_POINTS = 60
        private const val UI_UPDATE_INTERVAL_MS = 60L
        private const val DEBUG_NORMAL_INTERVAL_MS = 750L
        private const val DEBUG_ELEVATED_INTERVAL_MS = 400L
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val preprocessor = SensorPreprocessor()
    private val stateLock = Any()

    private val _state = MutableStateFlow(MonitoringState())
    val state: StateFlow<MonitoringState> = _state.asStateFlow()

    private val _pendingAlert = MutableStateFlow<PendingAccidentAlert?>(null)
    val pendingAlert: StateFlow<PendingAccidentAlert?> = _pendingAlert.asStateFlow()

    private var alertVibrationEnabled: Boolean = true
    private var lastDebugAppendMs = 0L
    private var lastUiEmitMs = 0L
    private var lastClassification: ActivityClassification = ActivityClassification.INACTIVE

    private val accelBuffer = ArrayDeque<SensorGraphPoint>(MAX_GRAPH_POINTS)
    private val gyroBuffer = ArrayDeque<SensorGraphPoint>(MAX_GRAPH_POINTS)
    private val speedBuffer = ArrayDeque<Pair<Long, Float>>(MAX_GRAPH_POINTS)
    private var peakAccelG = 0.0
    private var peakGyroDegSec = 0.0
    private var windowMaxAccelG = 0.0
    private var windowMaxGyroDegSec = 0.0
    private var cachedDebugHistory: List<DebugLogEntry> = emptyList()

    private val collector = DeviceSensorCollector(context) { accel, gyro, gps, status, source ->
        handleSensorTick(accel, gyro, gps, status, source)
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

    fun resetSessionPeaks() {
        synchronized(stateLock) {
            peakAccelG = 0.0
            peakGyroDegSec = 0.0
            windowMaxAccelG = 0.0
            windowMaxGyroDegSec = 0.0
        }
        _state.update {
            it.copy(
                sessionPeakAccelG = 0.0,
                sessionPeakGyroDegSec = 0.0
            )
        }
    }

    fun startMonitoring(useForegroundService: Boolean) {
        if (_state.value.isMonitoringActive) return
        synchronized(stateLock) {
            preprocessor.reset()
            detector.reset()
            accelBuffer.clear()
            gyroBuffer.clear()
            speedBuffer.clear()
            peakAccelG = 0.0
            peakGyroDegSec = 0.0
            windowMaxAccelG = 0.0
            windowMaxGyroDegSec = 0.0
            lastUiEmitMs = 0L
            lastDebugAppendMs = 0L
            lastClassification = ActivityClassification.NORMAL
        }

        // Start collector immediately so sensors stream with zero delay regardless of FGS timing.
        collector.start()

        val canUseLocationFgs = useForegroundService && collector.hasLocationPermission()
        if (canUseLocationFgs) {
            runCatching {
                val intent = Intent(context, AccidentMonitoringService::class.java).apply {
                    action = AccidentMonitoringService.ACTION_START
                }
                ContextCompat.startForegroundService(context, intent)
            }
        }

        _state.update {
            it.copy(
                isMonitoringActive = true,
                isForegroundServiceRunning = canUseLocationFgs,
                hardwareStatus = collector.checkHardwareStatus(),
                accelHistory = emptyList(),
                gyroHistory = emptyList(),
                speedHistory = emptyList(),
                sessionPeakAccelG = 0.0,
                sessionPeakGyroDegSec = 0.0,
                statusMessage = if (canUseLocationFgs) {
                    "Continuous foreground monitoring active."
                } else {
                    "Monitoring active in-app (location permission needed for GPS & background service)."
                },
                latestEvaluation = it.latestEvaluation.copy(
                    classification = ActivityClassification.NORMAL,
                    triggeredConditions = emptyList(),
                    explanation = "Monitoring started. Collecting and evaluating live sensor streams."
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
        synchronized(stateLock) {
            preprocessor.reset()
            detector.reset()
            lastClassification = ActivityClassification.INACTIVE
            windowMaxAccelG = 0.0
            windowMaxGyroDegSec = 0.0
        }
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
        status: SensorHardwareStatus,
        source: SensorEventSource
    ) {
        val now = System.currentTimeMillis()
        val thresholds = _state.value.thresholds

        val preprocessed: PreprocessedReading
        val evaluation: DetectionEvaluation
        val severity: SeverityEstimate
        val shouldEmitUi: Boolean
        var accelSnapshot: List<SensorGraphPoint>? = null
        var gyroSnapshot: List<SensorGraphPoint>? = null
        var speedSnapshot: List<Pair<Long, Float>>? = null
        var peakAccelSnapshot = 0.0
        var peakGyroSnapshot = 0.0
        var debugSnapshot: List<DebugLogEntry>? = null

        synchronized(stateLock) {
            preprocessed = preprocessor.process(
                accel = accel,
                accelAvailability = status.accelerometer,
                gyro = gyro,
                gyroAvailability = status.gyroscope,
                gps = gps,
                alpha = thresholds.smoothingAlpha,
                speedWindowSeconds = thresholds.speedWindowSeconds,
                nowMs = now,
                updateAccel = source == SensorEventSource.ACCEL,
                updateGyro = source == SensorEventSource.GYRO
            )

            // Always evaluate the rule engine at full hardware sensor rate so zero impacts are missed.
            evaluation = detector.evaluate(preprocessed, thresholds)
            severity = severityEstimator.estimate(preprocessed, evaluation, thresholds)

            if (source == SensorEventSource.ACCEL && preprocessed.accelAvailable) {
                val samplePeak = preprocessed.peakAccelG
                if (samplePeak > peakAccelG) peakAccelG = samplePeak
                if (samplePeak > windowMaxAccelG) windowMaxAccelG = samplePeak
            }
            if (source == SensorEventSource.GYRO && preprocessed.gyroAvailable) {
                val samplePeak = preprocessed.peakGyroDegSec
                if (samplePeak > peakGyroDegSec) peakGyroDegSec = samplePeak
                if (samplePeak > windowMaxGyroDegSec) windowMaxGyroDegSec = samplePeak
            }

            val classificationChanged = evaluation.classification != lastClassification
            val isAccident = evaluation.classification == ActivityClassification.POSSIBLE_ACCIDENT
            val uiIntervalElapsed = now - lastUiEmitMs >= UI_UPDATE_INTERVAL_MS

            shouldEmitUi = isAccident || classificationChanged ||
                source == SensorEventSource.STATUS || source == SensorEventSource.GPS || uiIntervalElapsed

            if (shouldEmitUi) {
                lastUiEmitMs = now
                lastClassification = evaluation.classification

                if (preprocessed.accelAvailable) {
                    val graphMag = maxOf(preprocessed.accelMagnitudeG, windowMaxAccelG).toFloat()
                    appendPoint(
                        accelBuffer,
                        SensorGraphPoint(
                            timestampMs = now,
                            x = preprocessed.accelXMs2,
                            y = preprocessed.accelYMs2,
                            z = preprocessed.accelZMs2,
                            magnitude = graphMag
                        )
                    )
                    windowMaxAccelG = 0.0
                }

                if (preprocessed.gyroAvailable) {
                    val graphMag = maxOf(preprocessed.gyroMagnitudeDegSec, windowMaxGyroDegSec).toFloat()
                    appendPoint(
                        gyroBuffer,
                        SensorGraphPoint(
                            timestampMs = now,
                            x = preprocessed.gyroXRadSec,
                            y = preprocessed.gyroYRadSec,
                            z = preprocessed.gyroZRadSec,
                            magnitude = graphMag
                        )
                    )
                    windowMaxGyroDegSec = 0.0
                }

                if (source == SensorEventSource.GPS && gps.speedKmh != null) {
                    speedBuffer.addLast(now to gps.speedKmh.toFloat())
                    while (speedBuffer.size > MAX_GRAPH_POINTS) speedBuffer.removeFirst()
                }

                val debugMinInterval = if (evaluation.classification == ActivityClassification.NORMAL) {
                    DEBUG_NORMAL_INTERVAL_MS
                } else {
                    DEBUG_ELEVATED_INTERVAL_MS
                }
                val shouldLog = isAccident || classificationChanged || (now - lastDebugAppendMs >= debugMinInterval)
                if (shouldLog) {
                    lastDebugAppendMs = now
                    val entry = DebugLogEntry(
                        timestampMs = now,
                        accelG = if (preprocessed.accelAvailable) maxOf(preprocessed.accelMagnitudeG, preprocessed.peakAccelG) else null,
                        gyroDegSec = if (preprocessed.gyroAvailable) maxOf(preprocessed.gyroMagnitudeDegSec, preprocessed.peakGyroDegSec) else null,
                        speedKmh = preprocessed.gps.speedKmh,
                        classification = evaluation.classification,
                        note = evaluation.triggeredConditions.firstOrNull()?.label ?: evaluation.classification.label
                    )
                    cachedDebugHistory = (listOf(entry) + cachedDebugHistory).take(60)
                }

                accelSnapshot = accelBuffer.toList()
                gyroSnapshot = gyroBuffer.toList()
                speedSnapshot = speedBuffer.toList()
                peakAccelSnapshot = peakAccelG
                peakGyroSnapshot = peakGyroDegSec
                debugSnapshot = cachedDebugHistory
            }
        }

        if (shouldEmitUi) {
            _state.update {
                it.copy(
                    hardwareStatus = status,
                    latestReading = preprocessed,
                    latestEvaluation = evaluation,
                    latestSeverity = severity,
                    accelHistory = accelSnapshot ?: it.accelHistory,
                    gyroHistory = gyroSnapshot ?: it.gyroHistory,
                    speedHistory = speedSnapshot ?: it.speedHistory,
                    sessionPeakAccelG = peakAccelSnapshot,
                    sessionPeakGyroDegSec = peakGyroSnapshot,
                    debugHistory = debugSnapshot ?: it.debugHistory
                )
            }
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

    private fun appendPoint(buffer: ArrayDeque<SensorGraphPoint>, point: SensorGraphPoint) {
        buffer.addLast(point)
        while (buffer.size > MAX_GRAPH_POINTS) {
            buffer.removeFirst()
        }
    }
}
