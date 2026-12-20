package com.example.domain.detection

import com.example.domain.model.DetectionEvaluation
import com.example.domain.model.DetectionThresholds
import com.example.domain.model.PreprocessedReading
import com.example.domain.model.SeverityEstimate
import com.example.domain.model.SeverityLevel
import java.util.Locale

/**
 * Deterministic rule-based estimator for potential crash severity.
 * IMPORTANT: Never estimates medical occupant injuries.
 * Returns [SeverityLevel.UNKNOWN] whenever sensor reliability is insufficient
 * rather than defaulting to LOW.
 */
class RuleBasedSeverityEstimator : SeverityEstimator {

    override fun estimate(
        reading: PreprocessedReading,
        evaluation: DetectionEvaluation,
        thresholds: DetectionThresholds
    ): SeverityEstimate {
        val contributing = mutableListOf<String>()

        if (!reading.accelAvailable || reading.reliableStreamCount == 0) {
            return SeverityEstimate(
                level = SeverityLevel.UNKNOWN,
                rationale = "Insufficient reliable sensor data (accelerometer unavailable or offline). Severity is marked Unknown rather than assumed Low.",
                contributingConditions = listOf("Primary accelerometer stream unavailable"),
                reliableDataSufficient = false
            )
        }

        if (reading.reliableStreamCount < 2 && evaluation.triggeredConditions.isEmpty()) {
            return SeverityEstimate(
                level = SeverityLevel.UNKNOWN,
                rationale = "Only one reliable sensor stream active with no multi-sensor confirmation. Cannot reliably estimate potential crash severity.",
                contributingConditions = listOf("Limited active sensor streams (${reading.reliableStreamCount}/3)"),
                reliableDataSufficient = false
            )
        }

        var score = 0
        val accelG = maxOf(reading.accelMagnitudeG, reading.peakAccelG)
        val gyroDeg = maxOf(reading.gyroMagnitudeDegSec, reading.peakGyroDegSec)
        val speedDrop = reading.speedDropKmhInWindow

        when {
            accelG >= thresholds.accelThresholdG * 2.0 -> {
                score += 4
                contributing.add("Severe impact magnitude (${String.format(Locale.US, "%.2f g", accelG)})")
            }
            accelG >= thresholds.accelThresholdG * 1.4 -> {
                score += 3
                contributing.add("High impact magnitude (${String.format(Locale.US, "%.2f g", accelG)})")
            }
            accelG >= thresholds.accelThresholdG -> {
                score += 2
                contributing.add("Elevated impact magnitude (${String.format(Locale.US, "%.2f g", accelG)})")
            }
        }

        if (reading.gyroAvailable) {
            when {
                gyroDeg >= thresholds.gyroThresholdDegPerSec * 1.75 -> {
                    score += 3
                    contributing.add("Extreme rotational velocity (${String.format(Locale.US, "%.1f °/s", gyroDeg)})")
                }
                gyroDeg >= thresholds.gyroThresholdDegPerSec -> {
                    score += 2
                    contributing.add("Abnormal rotational velocity (${String.format(Locale.US, "%.1f °/s", gyroDeg)})")
                }
            }
        } else {
            contributing.add("Gyroscope unavailable — rotational factor Unknown")
        }

        if (speedDrop != null) {
            when {
                speedDrop >= thresholds.speedDropKmh * 1.6 -> {
                    score += 3
                    contributing.add("Major speed reduction (${String.format(Locale.US, "%.1f km/h", speedDrop)})")
                }
                speedDrop >= thresholds.speedDropKmh -> {
                    score += 2
                    contributing.add("Sudden speed reduction (${String.format(Locale.US, "%.1f km/h", speedDrop)})")
                }
            }
        } else {
            contributing.add("GPS speed history unavailable — deceleration factor Unknown")
        }

        if (evaluation.triggeredConditions.size >= 3) {
            score += 2
            contributing.add("All three rule categories triggered simultaneously")
        } else if (evaluation.triggeredConditions.size == 2) {
            score += 1
            contributing.add("Multiple rule categories triggered simultaneously")
        }

        if (reading.reliableStreamCount < 2 && score < 4) {
            return SeverityEstimate(
                level = SeverityLevel.UNKNOWN,
                rationale = "Only ${reading.reliableStreamCount} reliable sensor stream available; additional sensor corroboration missing.",
                contributingConditions = contributing,
                reliableDataSufficient = false
            )
        }

        val level = when {
            score >= 8 -> SeverityLevel.CRITICAL
            score >= 5 -> SeverityLevel.HIGH
            score >= 3 -> SeverityLevel.MODERATE
            else -> SeverityLevel.LOW
        }

        val rationale = "Rule-based potential crash severity score: $score/12 using ${reading.reliableStreamCount}/3 reliable streams. Estimates potential crash severity only, not occupant injuries."

        return SeverityEstimate(
            level = level,
            rationale = rationale,
            contributingConditions = if (contributing.isEmpty()) listOf("Readings below major severity thresholds") else contributing,
            reliableDataSufficient = true
        )
    }
}
