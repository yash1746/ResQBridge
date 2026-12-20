package com.example

import com.example.domain.detection.RuleBasedDetectionEngine
import com.example.domain.detection.RuleBasedSeverityEstimator
import com.example.domain.detection.SensorPreprocessor
import com.example.domain.model.ActivityClassification
import com.example.domain.model.DetectionThresholds
import com.example.domain.model.GpsReading
import com.example.domain.model.PreprocessedReading
import com.example.domain.model.RawAccelSample
import com.example.domain.model.RawGyroSample
import com.example.domain.model.SensorAvailability
import com.example.domain.model.SeverityLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleBasedDetectionTest {

    private val defaultThresholds = DetectionThresholds.DEFAULT

    private fun sampleReading(
        timestampMs: Long,
        accelG: Double = 1.0,
        gyroDegSec: Double = 10.0,
        speedDropKmh: Double? = 0.0,
        accelAvailable: Boolean = true,
        gyroAvailable: Boolean = true,
        gpsAvailable: Boolean = true
    ): PreprocessedReading {
        val reliableCount = listOf(accelAvailable, gyroAvailable, gpsAvailable).count { it }
        return PreprocessedReading(
            timestampMs = timestampMs,
            accelAvailable = accelAvailable,
            accelXMs2 = 0f,
            accelYMs2 = 0f,
            accelZMs2 = (accelG * 9.80665).toFloat(),
            accelMagnitudeMs2 = (accelG * 9.80665).toFloat(),
            accelMagnitudeG = accelG,
            gyroAvailable = gyroAvailable,
            gyroXRadSec = 0f,
            gyroYRadSec = 0f,
            gyroZRadSec = 0f,
            gyroMagnitudeDegSec = gyroDegSec,
            gps = if (gpsAvailable) {
                GpsReading(37.42, -122.08, 40.0, 5f, timestampMs, SensorAvailability.AVAILABLE)
            } else {
                GpsReading.unavailable()
            },
            speedDropKmhInWindow = if (gpsAvailable) speedDropKmh else null,
            reliableStreamCount = reliableCount
        )
    }

    @Test
    fun singleConditionSpikeIsSuspiciousNotAccident() {
        val engine = RuleBasedDetectionEngine()
        val eval = engine.evaluate(
            sampleReading(timestampMs = 1_000L, accelG = 3.5, gyroDegSec = 25.0, speedDropKmh = 5.0),
            defaultThresholds
        )
        assertEquals(ActivityClassification.SUSPICIOUS, eval.classification)
        assertEquals(1, eval.triggeredConditions.size)
    }

    @Test
    fun multiConditionSustainedEventTriggersPossibleAccidentAndCooldown() {
        val engine = RuleBasedDetectionEngine()
        val first = engine.evaluate(
            sampleReading(timestampMs = 10_000L, accelG = 4.2, gyroDegSec = 260.0, speedDropKmh = 35.0),
            defaultThresholds
        )
        assertEquals(ActivityClassification.SUSPICIOUS, first.classification)

        val sustained = engine.evaluate(
            sampleReading(timestampMs = 10_350L, accelG = 4.2, gyroDegSec = 260.0, speedDropKmh = 35.0),
            defaultThresholds
        )
        assertEquals(ActivityClassification.POSSIBLE_ACCIDENT, sustained.classification)
        assertNotNull(sustained.eventId)

        // Immediate repeat inside cooldown window must be suppressed
        val duplicate = engine.evaluate(
            sampleReading(timestampMs = 12_000L, accelG = 4.5, gyroDegSec = 270.0, speedDropKmh = 40.0),
            defaultThresholds
        )
        assertEquals(ActivityClassification.SUSPICIOUS, duplicate.classification)
        assertTrue(duplicate.inCooldown)
    }

    @Test
    fun unavailableSensorsProduceUnknownSeverityNotLow() {
        val engine = RuleBasedDetectionEngine()
        val estimator = RuleBasedSeverityEstimator()
        val reading = sampleReading(
            timestampMs = 5_000L,
            accelAvailable = false,
            gyroAvailable = false,
            gpsAvailable = false
        )
        val eval = engine.evaluate(reading, defaultThresholds)
        val severity = estimator.estimate(reading, eval, defaultThresholds)
        assertEquals(SeverityLevel.UNKNOWN, severity.level)
        assertFalse(severity.reliableDataSufficient)
    }

    @Test
    fun severeMultiSensorImpactReturnsCriticalSeverity() {
        val engine = RuleBasedDetectionEngine()
        val estimator = RuleBasedSeverityEstimator()
        val r = sampleReading(timestampMs = 20_000L, accelG = 6.5, gyroDegSec = 380.0, speedDropKmh = 55.0)
        engine.evaluate(r, defaultThresholds)
        val eval = engine.evaluate(r.copy(timestampMs = 20_400L), defaultThresholds)
        val severity = estimator.estimate(r, eval, defaultThresholds)
        assertEquals(SeverityLevel.CRITICAL, severity.level)
        assertTrue(severity.contributingConditions.isNotEmpty())
    }

    @Test
    fun preprocessorSmoothsNoiseAndComputesSpeedDrop() {
        val preprocessor = SensorPreprocessor()
        val t0 = 1_000L
        val first = preprocessor.process(
            accel = RawAccelSample(0f, 0f, 9.80665f, t0),
            accelAvailability = SensorAvailability.AVAILABLE,
            gyro = RawGyroSample(0f, 0f, 0f, t0),
            gyroAvailability = SensorAvailability.AVAILABLE,
            gps = GpsReading(37.0, -122.0, 60.0, 5f, t0, SensorAvailability.AVAILABLE),
            alpha = 0.25,
            speedWindowSeconds = 2,
            nowMs = t0
        )
        assertTrue(first.accelMagnitudeG in 0.99..1.01)

        val second = preprocessor.process(
            accel = RawAccelSample(0f, 0f, 40f, t0 + 1_000L),
            accelAvailability = SensorAvailability.AVAILABLE,
            gyro = RawGyroSample(0f, 0f, 0f, t0 + 1_000L),
            gyroAvailability = SensorAvailability.AVAILABLE,
            gps = GpsReading(37.0, -122.0, 20.0, 5f, t0 + 1_000L, SensorAvailability.AVAILABLE),
            alpha = 0.25,
            speedWindowSeconds = 2,
            nowMs = t0 + 1_000L
        )
        // EMA smoothing prevents single noisy spike from jumping straight to ~4.08g
        assertTrue(second.accelMagnitudeG < 2.5)
        // Raw peak preserves the actual shock magnitude for rule evaluation
        assertTrue(second.peakAccelG > 4.0)
        assertEquals(40.0, second.speedDropKmhInWindow ?: -1.0, 0.01)
    }

    @Test
    fun shortImpactSpikeReboundWithRotationTriggersPossibleAccident() {
        val engine = RuleBasedDetectionEngine()
        // Initial sharp impact spike (indoors, no GPS)
        val spike = engine.evaluate(
            sampleReading(timestampMs = 5_000L, accelG = 1.6, gyroDegSec = 25.0, gpsAvailable = false)
                .copy(peakAccelG = 3.8),
            defaultThresholds
        )
        assertEquals(ActivityClassification.SUSPICIOUS, spike.classification)

        // Next sample rebounds below threshold while gyroscope peaks within 650ms impulse window
        val rotation = engine.evaluate(
            sampleReading(timestampMs = 5_100L, accelG = 1.1, gyroDegSec = 60.0, gpsAvailable = false)
                .copy(peakGyroDegSec = 250.0),
            defaultThresholds
        )
        assertEquals(ActivityClassification.SUSPICIOUS, rotation.classification)
        assertEquals(2, rotation.triggeredConditions.size)

        // Still within impulse correlation window after sustainWindowMillis (250ms)
        val confirmed = engine.evaluate(
            sampleReading(timestampMs = 5_380L, accelG = 1.0, gyroDegSec = 10.0, gpsAvailable = false),
            defaultThresholds
        )
        assertEquals(ActivityClassification.POSSIBLE_ACCIDENT, confirmed.classification)
        assertNotNull(confirmed.eventId)
    }

    @Test
    fun severeSingleSensorShockTriggersImmediatelyIndoors() {
        val engine = RuleBasedDetectionEngine()
        val eval = engine.evaluate(
            sampleReading(timestampMs = 8_000L, accelG = 1.8, gyroDegSec = 15.0, gpsAvailable = false)
                .copy(peakAccelG = 7.0),
            defaultThresholds
        )
        assertEquals(ActivityClassification.POSSIBLE_ACCIDENT, eval.classification)
        assertNotNull(eval.eventId)
    }
}
