package com.example.domain.detection

import com.example.domain.model.ActivityClassification
import com.example.domain.model.DetectionEvaluation
import com.example.domain.model.DetectionThresholds
import com.example.domain.model.PreprocessedReading
import com.example.domain.model.TriggeredCondition
import java.util.Locale
import java.util.UUID

/**
 * Deterministic rule-based accident detection engine.
 * Zero ML/AI models. Uses configurable thresholds, multi-condition verification,
 * sustained debounce timing, cooldown gating, and event deduplication.
 */
class RuleBasedDetectionEngine : AccidentDetector {

    companion object {
        /** Window during which accel, gyro, and speed-drop triggers correlate as one impact event. */
        private const val IMPULSE_CORRELATION_WINDOW_MS = 650L
        /** Multiplier above accelThresholdG treated as an extreme single-sensor impact (e.g. 4.5 g at 3.0 g default). */
        private const val EXTREME_IMPACT_MULTIPLIER = 1.5
        /** Multiplier above accelThresholdG treated as an unambiguous severe shock (e.g. 6.6 g at 3.0 g default). */
        private const val INSTANT_SHOCK_MULTIPLIER = 2.2
    }

    private var candidateStartMs: Long? = null
    private var lastConfirmedEventMs: Long = Long.MIN_VALUE / 2
    private var lastEmittedSignature: String? = null

    private var lastHighAccelMs: Long? = null
    private var lastHighAccelG: Double = 0.0
    private var lastAbnormalGyroMs: Long? = null
    private var lastAbnormalGyroDeg: Double = 0.0
    private var lastSpeedDropMs: Long? = null
    private var lastSpeedDropKmh: Double = 0.0

    override fun evaluate(
        reading: PreprocessedReading,
        thresholds: DetectionThresholds
    ): DetectionEvaluation {
        val now = reading.timestampMs
        val cooldownMs = thresholds.cooldownSeconds.coerceAtLeast(1) * 1000L
        val elapsedSinceLastEvent = now - lastConfirmedEventMs
        val inCooldown = lastConfirmedEventMs > 0L && elapsedSinceLastEvent < cooldownMs
        val cooldownRemaining = if (inCooldown) {
            ((cooldownMs - elapsedSinceLastEvent) / 1000L).toInt().coerceAtLeast(1)
        } else {
            0
        }

        if (reading.reliableStreamCount == 0) {
            clearImpulseWindow()
            return DetectionEvaluation(
                classification = ActivityClassification.NORMAL,
                triggeredConditions = emptyList(),
                ruleEvidenceRatio = 0.0,
                inCooldown = inCooldown,
                cooldownRemainingSeconds = cooldownRemaining,
                explanation = "No reliable sensor streams available. Missing readings do not prove safety."
            )
        }

        // Expire stale impulse markers outside the correlation window
        if (lastHighAccelMs != null && now - (lastHighAccelMs ?: 0L) > IMPULSE_CORRELATION_WINDOW_MS) {
            lastHighAccelMs = null
            lastHighAccelG = 0.0
        }
        if (lastAbnormalGyroMs != null && now - (lastAbnormalGyroMs ?: 0L) > IMPULSE_CORRELATION_WINDOW_MS) {
            lastAbnormalGyroMs = null
            lastAbnormalGyroDeg = 0.0
        }
        if (lastSpeedDropMs != null && now - (lastSpeedDropMs ?: 0L) > IMPULSE_CORRELATION_WINDOW_MS) {
            lastSpeedDropMs = null
            lastSpeedDropKmh = 0.0
        }

        // Evaluate raw impulse peaks so EMA display smoothing never masks real short-duration impacts
        val effectiveAccelG = maxOf(reading.accelMagnitudeG, reading.peakAccelG)
        val effectiveGyroDeg = maxOf(reading.gyroMagnitudeDegSec, reading.peakGyroDegSec)

        if (reading.accelAvailable && effectiveAccelG >= thresholds.accelThresholdG) {
            lastHighAccelG = if (lastHighAccelMs != null) maxOf(lastHighAccelG, effectiveAccelG) else effectiveAccelG
            lastHighAccelMs = now
        }

        if (reading.gyroAvailable && effectiveGyroDeg >= thresholds.gyroThresholdDegPerSec) {
            lastAbnormalGyroDeg = if (lastAbnormalGyroMs != null) maxOf(lastAbnormalGyroDeg, effectiveGyroDeg) else effectiveGyroDeg
            lastAbnormalGyroMs = now
        }

        val speedDropValue = reading.speedDropKmhInWindow
        if (speedDropValue != null && speedDropValue >= thresholds.speedDropKmh) {
            lastSpeedDropKmh = if (lastSpeedDropMs != null) maxOf(lastSpeedDropKmh, speedDropValue) else speedDropValue
            lastSpeedDropMs = now
        }

        val triggered = mutableListOf<TriggeredCondition>()

        if (lastHighAccelMs != null) {
            triggered.add(
                TriggeredCondition(
                    code = "HIGH_ACCEL_IMPACT",
                    label = "High Acceleration / Impact",
                    observedValue = String.format(Locale.US, "%.2f g", lastHighAccelG),
                    thresholdValue = String.format(Locale.US, "≥ %.2f g", thresholds.accelThresholdG)
                )
            )
        }

        if (lastAbnormalGyroMs != null) {
            triggered.add(
                TriggeredCondition(
                    code = "ABNORMAL_ROTATION",
                    label = "Abnormal Rotational Movement",
                    observedValue = String.format(Locale.US, "%.1f °/s", lastAbnormalGyroDeg),
                    thresholdValue = String.format(Locale.US, "≥ %.1f °/s", thresholds.gyroThresholdDegPerSec)
                )
            )
        }

        if (lastSpeedDropMs != null) {
            triggered.add(
                TriggeredCondition(
                    code = "SUDDEN_SPEED_DROP",
                    label = "Sudden Speed Reduction (${thresholds.speedWindowSeconds}s)",
                    observedValue = String.format(Locale.US, "%.1f km/h drop", lastSpeedDropKmh),
                    thresholdValue = String.format(Locale.US, "≥ %.1f km/h", thresholds.speedDropKmh)
                )
            )
        }

        val extremeImpactThreshold = thresholds.accelThresholdG * EXTREME_IMPACT_MULTIPLIER
        val instantShockThreshold = thresholds.accelThresholdG * INSTANT_SHOCK_MULTIPLIER
        val extremeImpact = lastHighAccelMs != null && lastHighAccelG >= extremeImpactThreshold
        val instantSevereShock = reading.accelAvailable && effectiveAccelG >= instantShockThreshold

        val totalConditionsAvailable = reading.reliableStreamCount.coerceAtLeast(1)
        val evidenceRatio = (triggered.size.toDouble() / 3.0).coerceIn(0.0, 1.0)

        // Require either 2+ distinct abnormal conditions correlated within the impulse window
        // OR an extreme impact peak (>= 1.5x threshold).
        val meetsAccidentCriteria = triggered.size >= 2 || extremeImpact

        if (meetsAccidentCriteria) {
            if (candidateStartMs == null) {
                candidateStartMs = now
            }
            val sustainedMs = now - (candidateStartMs ?: now)
            val signature = triggered.joinToString("|") { it.code } +
                "@${now / (cooldownMs.coerceAtLeast(1000L))}"

            if (inCooldown || signature == lastEmittedSignature) {
                return DetectionEvaluation(
                    classification = ActivityClassification.SUSPICIOUS,
                    triggeredConditions = triggered,
                    ruleEvidenceRatio = evidenceRatio,
                    inCooldown = inCooldown,
                    cooldownRemainingSeconds = cooldownRemaining,
                    explanation = "Elevated multi-sensor event suppressed during cooldown (${cooldownRemaining}s) to prevent duplicate alerts."
                )
            }

            if (instantSevereShock || sustainedMs >= thresholds.sustainWindowMillis) {
                val eventId = "INC-${UUID.randomUUID().toString().take(8).uppercase(Locale.US)}"
                lastConfirmedEventMs = now
                lastEmittedSignature = signature
                clearImpulseWindow()
                return DetectionEvaluation(
                    classification = ActivityClassification.POSSIBLE_ACCIDENT,
                    triggeredConditions = triggered,
                    ruleEvidenceRatio = evidenceRatio,
                    inCooldown = false,
                    cooldownRemainingSeconds = 0,
                    eventId = eventId,
                    explanation = when {
                        instantSevereShock ->
                            "Severe impact shock (${String.format(Locale.US, "%.2f g", effectiveAccelG)} ≥ ${String.format(Locale.US, "%.2f g", instantShockThreshold)}) detected immediately."
                        triggered.size >= 2 ->
                            "Multi-condition rule match (${triggered.size} of $totalConditionsAvailable active streams) confirmed within impulse window."
                        else ->
                            "Extreme impact peak (${String.format(Locale.US, "%.2f g", triggered.firstOrNull()?.let { lastHighAccelG } ?: effectiveAccelG)} ≥ ${String.format(Locale.US, "%.2f g", extremeImpactThreshold)}) confirmed."
                    }
                )
            }

            return DetectionEvaluation(
                classification = ActivityClassification.SUSPICIOUS,
                triggeredConditions = triggered,
                ruleEvidenceRatio = evidenceRatio,
                inCooldown = false,
                cooldownRemainingSeconds = 0,
                explanation = "Verifying impact impulse window (${sustainedMs}/${thresholds.sustainWindowMillis}ms) to filter brief noise."
            )
        }

        candidateStartMs = null

        if (triggered.size == 1) {
            return DetectionEvaluation(
                classification = ActivityClassification.SUSPICIOUS,
                triggeredConditions = triggered,
                ruleEvidenceRatio = evidenceRatio,
                inCooldown = inCooldown,
                cooldownRemainingSeconds = cooldownRemaining,
                explanation = "Single condition triggered (${triggered.first().label}). Classified as suspicious movement rather than an accident to reduce false positives."
            )
        }

        return DetectionEvaluation(
            classification = ActivityClassification.NORMAL,
            triggeredConditions = emptyList(),
            ruleEvidenceRatio = 0.0,
            inCooldown = inCooldown,
            cooldownRemainingSeconds = cooldownRemaining,
            explanation = "All active sensor streams are within configured normal thresholds."
        )
    }

    private fun clearImpulseWindow() {
        candidateStartMs = null
        lastHighAccelMs = null
        lastHighAccelG = 0.0
        lastAbnormalGyroMs = null
        lastAbnormalGyroDeg = 0.0
        lastSpeedDropMs = null
        lastSpeedDropKmh = 0.0
    }

    override fun reset() {
        clearImpulseWindow()
        lastConfirmedEventMs = Long.MIN_VALUE / 2
        lastEmittedSignature = null
    }
}
