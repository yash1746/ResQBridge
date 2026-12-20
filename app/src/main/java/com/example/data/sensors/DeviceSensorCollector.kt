package com.example.data.sensors

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat
import com.example.domain.model.GpsReading
import com.example.domain.model.RawAccelSample
import com.example.domain.model.RawGyroSample
import com.example.domain.model.SensorAvailability
import com.example.domain.model.SensorHardwareStatus

enum class SensorEventSource {
    ACCEL,
    GYRO,
    GPS,
    STATUS
}

/**
 * Collects live accelerometer, gyroscope, and GPS readings using native Android APIs only.
 * Gracefully reports missing hardware sensors or denied runtime permissions.
 */
class DeviceSensorCollector(
    private val context: Context,
    private val onDataTick: (
        accel: RawAccelSample?,
        gyro: RawGyroSample?,
        gps: GpsReading,
        status: SensorHardwareStatus,
        source: SensorEventSource
    ) -> Unit
) {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    private val accelerometer: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val gyroscope: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

    private var latestAccel: RawAccelSample? = null
    private var latestGyro: RawGyroSample? = null
    private var latestGps: GpsReading = GpsReading.unavailable()
    private var isCollecting = false

    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val now = System.currentTimeMillis()
            when (event.sensor.type) {
                Sensor.TYPE_ACCELEROMETER -> {
                    latestAccel = RawAccelSample(
                        xMs2 = event.values[0],
                        yMs2 = event.values[1],
                        zMs2 = event.values[2],
                        timestampMs = now
                    )
                    emitSnapshot(SensorEventSource.ACCEL)
                }
                Sensor.TYPE_GYROSCOPE -> {
                    latestGyro = RawGyroSample(
                        xRadSec = event.values[0],
                        yRadSec = event.values[1],
                        zRadSec = event.values[2],
                        timestampMs = now
                    )
                    emitSnapshot(SensorEventSource.GYRO)
                }
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            latestGps = GpsReading(
                latitude = location.latitude,
                longitude = location.longitude,
                speedKmh = if (location.hasSpeed()) location.speed.toDouble() * 3.6 else null,
                accuracyMeters = if (location.hasAccuracy()) location.accuracy else null,
                timestampMs = if (location.time > 0) location.time else System.currentTimeMillis(),
                availability = SensorAvailability.AVAILABLE
            )
            emitSnapshot(SensorEventSource.GPS)
        }

        override fun onProviderEnabled(provider: String) {
            emitSnapshot(SensorEventSource.STATUS)
        }

        override fun onProviderDisabled(provider: String) {
            latestGps = GpsReading.unavailable(SensorAvailability.UNAVAILABLE)
            emitSnapshot(SensorEventSource.STATUS)
        }

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    }

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun checkHardwareStatus(): SensorHardwareStatus {
        val accelStatus = if (accelerometer != null) {
            SensorAvailability.AVAILABLE
        } else {
            SensorAvailability.UNAVAILABLE
        }
        val gyroStatus = if (gyroscope != null) {
            SensorAvailability.AVAILABLE
        } else {
            SensorAvailability.UNAVAILABLE
        }
        val gpsStatus = when {
            !hasLocationPermission() -> SensorAvailability.PERMISSION_DENIED
            locationManager == null -> SensorAvailability.UNAVAILABLE
            !isAnyLocationProviderEnabled() -> SensorAvailability.UNAVAILABLE
            latestGps.availability == SensorAvailability.AVAILABLE -> SensorAvailability.AVAILABLE
            else -> SensorAvailability.WAITING_FIX
        }
        return SensorHardwareStatus(
            accelerometer = accelStatus,
            gyroscope = gyroStatus,
            gps = gpsStatus
        )
    }

    private fun isAnyLocationProviderEnabled(): Boolean {
        val lm = locationManager ?: return false
        return runCatching {
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    fun start() {
        if (isCollecting) return
        isCollecting = true

        accelerometer?.let {
            sensorManager?.registerListener(sensorListener, it, SensorManager.SENSOR_DELAY_GAME)
        }
        gyroscope?.let {
            sensorManager?.registerListener(sensorListener, it, SensorManager.SENSOR_DELAY_GAME)
        }

        val lm = locationManager
        if (hasLocationPermission() && lm != null) {
            latestGps = GpsReading.unavailable(
                if (isAnyLocationProviderEnabled()) SensorAvailability.WAITING_FIX
                else SensorAvailability.UNAVAILABLE
            )
            runCatching {
                val lastKnown = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                    ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                if (lastKnown != null) {
                    locationListener.onLocationChanged(lastKnown)
                }
                if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                    lm.requestLocationUpdates(
                        LocationManager.GPS_PROVIDER,
                        1000L,
                        1f,
                        locationListener,
                        Looper.getMainLooper()
                    )
                } else if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                    lm.requestLocationUpdates(
                        LocationManager.NETWORK_PROVIDER,
                        2000L,
                        5f,
                        locationListener,
                        Looper.getMainLooper()
                    )
                }
            }
        } else {
            latestGps = GpsReading.unavailable(SensorAvailability.PERMISSION_DENIED)
        }

        emitSnapshot(SensorEventSource.STATUS)
    }

    fun stop() {
        if (!isCollecting) return
        isCollecting = false
        runCatching { sensorManager?.unregisterListener(sensorListener) }
        runCatching { locationManager?.removeUpdates(locationListener) }
        latestAccel = null
        latestGyro = null
    }

    @SuppressLint("MissingPermission")
    fun readOneShotLocation(): GpsReading {
        val lm = locationManager
        if (!hasLocationPermission() || lm == null) {
            return GpsReading.unavailable(SensorAvailability.PERMISSION_DENIED)
        }
        if (latestGps.availability == SensorAvailability.AVAILABLE) {
            return latestGps
        }
        return runCatching {
            val loc = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            if (loc != null) {
                GpsReading(
                    latitude = loc.latitude,
                    longitude = loc.longitude,
                    speedKmh = if (loc.hasSpeed()) loc.speed.toDouble() * 3.6 else null,
                    accuracyMeters = if (loc.hasAccuracy()) loc.accuracy else null,
                    timestampMs = if (loc.time > 0) loc.time else System.currentTimeMillis(),
                    availability = SensorAvailability.AVAILABLE
                )
            } else {
                GpsReading.unavailable(SensorAvailability.WAITING_FIX)
            }
        }.getOrDefault(GpsReading.unavailable(SensorAvailability.UNAVAILABLE))
    }

    private fun emitSnapshot(source: SensorEventSource) {
        onDataTick(latestAccel, latestGyro, latestGps, checkHardwareStatus(), source)
    }
}
