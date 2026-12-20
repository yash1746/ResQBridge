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

    private var candidateStartMs: Long? = null
    private var lastConfirmedEventMs: Long = Long.MIN_VALUE / 2
    private var lastEmittedSignature: String? = null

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
            candidateStartMs = null
            return DetectionEvaluation(
                classification = ActivityClassification.NORMAL,
                triggeredConditions = emptyList(),
                ruleEvidenceRatio = 0.0,
                inCooldown = inCooldown,
                cooldownRemainingSeconds = cooldownRemaining,
                explanation = "No reliable sensor streams available. Missing readings do not prove safety."
            )
        }

        val triggered = mutableListOf<TriggeredCondition>()

        val highImpact = reading.accelAvailable &&
            reading.accelMagnitudeG >= thresholds.accelThresholdG
        if (highImpact) {
            triggered.add(
                TriggeredCondition(
                    code = "HIGH_ACCEL_IMPACT",
                    label = "High Acceleration / Impact",
                    observedValue = String.format(Locale.US, "%.2f g", reading.accelMagnitudeG),
                    thresholdValue = String.format(Locale.US, "≥ %.2f g", thresholds.accelThresholdG)
                )
            )
        }

        val abnormalRotation = reading.gyroAvailable &&
            reading.gyroMagnitudeDegSec >= thresholds.gyroThresholdDegPerSec
        if (abnormalRotation) {
            triggered.add(
                TriggeredCondition(
                    code = "ABNORMAL_ROTATION",
                    label = "Abnormal Rotational Movement",
                    observedValue = String.format(Locale.US, "%.1f °/s", reading.gyroMagnitudeDegSec),
                    thresholdValue = String.format(Locale.US, "≥ %.1f °/s", thresholds.gyroThresholdDegPerSec)
                )
            )
        }

        val speedDropValue = reading.speedDropKmhInWindow
        val suddenSpeedDrop = speedDropValue != null && speedDropValue >= thresholds.speedDropKmh
        if (suddenSpeedDrop && speedDropValue != null) {
            triggered.add(
                TriggeredCondition(
                    code = "SUDDEN_SPEED_DROP",
                    label = "Sudden Speed Reduction (${thresholds.speedWindowSeconds}s)",
                    observedValue = String.format(Locale.US, "%.1f km/h drop", speedDropValue),
                    thresholdValue = String.format(Locale.US, "≥ %.1f km/h", thresholds.speedDropKmh)
                )
            )
        }

        val extremeImpactThreshold = thresholds.accelThresholdG * 1.8
        val extremeImpact = reading.accelAvailable && reading.accelMagnitudeG >= extremeImpactThreshold

        val totalConditionsAvailable = reading.reliableStreamCount.coerceAtLeast(1)
        val evidenceRatio = (triggered.size.toDouble() / 3.0).coerceIn(0.0, 1.0)

        // Never declare an accident from a single noisy reading:
        // Require either 2+ distinct abnormal conditions OR a sustained extreme impact (>= 1.8x threshold).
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

            if (sustainedMs >= thresholds.sustainWindowMillis) {
                val eventId = "INC-${UUID.randomUUID().toString().take(8).uppercase(Locale.US)}"
                lastConfirmedEventMs = now
                lastEmittedSignature = signature
                candidateStartMs = null
                return DetectionEvaluation(
                    classification = ActivityClassification.POSSIBLE_ACCIDENT,
                    triggeredConditions = triggered,
                    ruleEvidenceRatio = evidenceRatio,
                    inCooldown = false,
                    cooldownRemainingSeconds = 0,
                    eventId = eventId,
                    explanation = if (triggered.size >= 2) {
                        "Multi-condition rule match (${triggered.size} of $totalConditionsAvailable active streams) sustained for ${sustainedMs}ms."
                    } else {
                        "Sustained extreme impact spike (≥ ${String.format(Locale.US, "%.2f g", extremeImpactThreshold)}) detected for ${sustainedMs}ms."
                    }
                )
            }

            return DetectionEvaluation(
                classification = ActivityClassification.SUSPICIOUS,
                triggeredConditions = triggered,
                ruleEvidenceRatio = evidenceRatio,
                inCooldown = false,
                cooldownRemainingSeconds = 0,
                explanation = "Verifying sustained event window (${sustainedMs}/${thresholds.sustainWindowMillis}ms) to filter transient spikes."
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

    override fun reset() {
        candidateStartMs = null
        lastConfirmedEventMs = Long.MIN_VALUE / 2
        lastEmittedSignature = null
    }
}
