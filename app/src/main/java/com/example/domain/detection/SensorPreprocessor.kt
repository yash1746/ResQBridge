package com.example.domain.detection

import com.example.domain.model.GpsReading
import com.example.domain.model.PreprocessedReading
import com.example.domain.model.RawAccelSample
import com.example.domain.model.RawGyroSample
import com.example.domain.model.SensorAvailability
import kotlin.math.sqrt

/**
 * Pure Kotlin preprocessor providing exponential moving average (EMA) noise
 * smoothing, magnitude computation, unit conversion, and sliding speed-drop
 * calculation across a configurable time window.
 */
class SensorPreprocessor {
    companion object {
        const val STANDARD_GRAVITY = 9.80665
        private const val RAD_TO_DEG = 57.29577951308232
        private const val MAX_SPEED_HISTORY = 120
    }

    private var smoothedAx: Float? = null
    private var smoothedAy: Float? = null
    private var smoothedAz: Float? = null

    private var smoothedGx: Float? = null
    private var smoothedGy: Float? = null
    private var smoothedGz: Float? = null

    private val speedHistory = ArrayDeque<Pair<Long, Double>>()

    fun process(
        accel: RawAccelSample?,
        accelAvailability: SensorAvailability,
        gyro: RawGyroSample?,
        gyroAvailability: SensorAvailability,
        gps: GpsReading,
        alpha: Double,
        speedWindowSeconds: Int,
        nowMs: Long,
        updateAccel: Boolean = true,
        updateGyro: Boolean = true
    ): PreprocessedReading {
        val clampedAlpha = alpha.coerceIn(0.05, 0.95).toFloat()

        val accelValid = accel != null && accelAvailability == SensorAvailability.AVAILABLE
        val ax: Float
        val ay: Float
        val az: Float
        val accelMagMs2: Float
        val accelMagG: Double
        val rawPeakAccelG: Double

        if (accelValid && accel != null) {
            if (updateAccel) {
                ax = ema(smoothedAx, accel.xMs2, clampedAlpha).also { smoothedAx = it }
                ay = ema(smoothedAy, accel.yMs2, clampedAlpha).also { smoothedAy = it }
                az = ema(smoothedAz, accel.zMs2, clampedAlpha).also { smoothedAz = it }
                val rawMagMs2 = sqrt(
                    (accel.xMs2 * accel.xMs2 + accel.yMs2 * accel.yMs2 + accel.zMs2 * accel.zMs2).toDouble()
                )
                rawPeakAccelG = rawMagMs2 / STANDARD_GRAVITY
            } else {
                ax = smoothedAx ?: accel.xMs2
                ay = smoothedAy ?: accel.yMs2
                az = smoothedAz ?: accel.zMs2
                rawPeakAccelG = sqrt((ax * ax + ay * ay + az * az).toDouble()) / STANDARD_GRAVITY
            }
            accelMagMs2 = sqrt((ax * ax + ay * ay + az * az).toDouble()).toFloat()
            accelMagG = accelMagMs2 / STANDARD_GRAVITY
        } else {
            ax = 0f
            ay = 0f
            az = 0f
            accelMagMs2 = 0f
            accelMagG = 0.0
            rawPeakAccelG = 0.0
        }

        val gyroValid = gyro != null && gyroAvailability == SensorAvailability.AVAILABLE
        val gx: Float
        val gy: Float
        val gz: Float
        val gyroMagDegSec: Double
        val rawPeakGyroDegSec: Double

        if (gyroValid && gyro != null) {
            if (updateGyro) {
                gx = ema(smoothedGx, gyro.xRadSec, clampedAlpha).also { smoothedGx = it }
                gy = ema(smoothedGy, gyro.yRadSec, clampedAlpha).also { smoothedGy = it }
                gz = ema(smoothedGz, gyro.zRadSec, clampedAlpha).also { smoothedGz = it }
                val rawMagRad = sqrt(
                    (gyro.xRadSec * gyro.xRadSec + gyro.yRadSec * gyro.yRadSec + gyro.zRadSec * gyro.zRadSec).toDouble()
                )
                rawPeakGyroDegSec = rawMagRad * RAD_TO_DEG
            } else {
                gx = smoothedGx ?: gyro.xRadSec
                gy = smoothedGy ?: gyro.yRadSec
                gz = smoothedGz ?: gyro.zRadSec
                rawPeakGyroDegSec = sqrt((gx * gx + gy * gy + gz * gz).toDouble()) * RAD_TO_DEG
            }
            val gyroMagRad = sqrt((gx * gx + gy * gy + gz * gz).toDouble())
            gyroMagDegSec = gyroMagRad * RAD_TO_DEG
        } else {
            gx = 0f
            gy = 0f
            gz = 0f
            gyroMagDegSec = 0.0
            rawPeakGyroDegSec = 0.0
        }

        val speedDrop = computeSpeedDrop(gps, speedWindowSeconds, nowMs)

        var reliableStreams = 0
        if (accelValid) reliableStreams++
        if (gyroValid) reliableStreams++
        if (gps.isReliable) reliableStreams++

        return PreprocessedReading(
            timestampMs = nowMs,
            accelAvailable = accelValid,
            accelXMs2 = ax,
            accelYMs2 = ay,
            accelZMs2 = az,
            accelMagnitudeMs2 = accelMagMs2,
            accelMagnitudeG = accelMagG,
            gyroAvailable = gyroValid,
            gyroXRadSec = gx,
            gyroYRadSec = gy,
            gyroZRadSec = gz,
            gyroMagnitudeDegSec = gyroMagDegSec,
            gps = gps,
            speedDropKmhInWindow = speedDrop,
            reliableStreamCount = reliableStreams,
            peakAccelG = maxOf(accelMagG, rawPeakAccelG),
            peakGyroDegSec = maxOf(gyroMagDegSec, rawPeakGyroDegSec)
        )
    }

    private fun computeSpeedDrop(
        gps: GpsReading,
        speedWindowSeconds: Int,
        nowMs: Long
    ): Double? {
        val currentSpeed = gps.speedKmh
        if (gps.isReliable && currentSpeed != null && currentSpeed >= 0.0) {
            speedHistory.addLast(nowMs to currentSpeed)
            while (speedHistory.size > MAX_SPEED_HISTORY) {
                speedHistory.removeFirst()
            }
        }
        val windowMs = speedWindowSeconds.coerceAtLeast(1) * 1000L
        while (speedHistory.isNotEmpty() && nowMs - speedHistory.first().first > windowMs) {
            speedHistory.removeFirst()
        }
        if (currentSpeed == null || speedHistory.size < 2 || !gps.isReliable) {
            return null
        }
        val peakSpeed = speedHistory.maxOf { it.second }
        return (peakSpeed - currentSpeed).coerceAtLeast(0.0)
    }

    private fun ema(previous: Float?, current: Float, alpha: Float): Float {
        return if (previous == null) current else previous + alpha * (current - previous)
    }

    fun reset() {
        smoothedAx = null
        smoothedAy = null
        smoothedAz = null
        smoothedGx = null
        smoothedGy = null
        smoothedGz = null
        speedHistory.clear()
    }
}
