package com.example.domain.detection

import com.example.domain.model.DetectionEvaluation
import com.example.domain.model.DetectionThresholds
import com.example.domain.model.PreprocessedReading
import com.example.domain.model.SeverityEstimate

/**
 * Decoupled detection contract. Currently implemented exclusively by
 * [RuleBasedDetectionEngine] using deterministic thresholds and logic.
 * A future machine learning classifier can implement this interface
 * without changing UI, monitoring services, or persistence layers.
 */
interface AccidentDetector {
    fun evaluate(
        reading: PreprocessedReading,
        thresholds: DetectionThresholds
    ): DetectionEvaluation

    fun reset()
}

/**
 * Decoupled potential crash severity estimation contract.
 * Estimates potential crash severity from sensor evidence only —
 * never claims to determine medical occupant injuries.
 */
interface SeverityEstimator {
    fun estimate(
        reading: PreprocessedReading,
        evaluation: DetectionEvaluation,
        thresholds: DetectionThresholds
    ): SeverityEstimate
}
