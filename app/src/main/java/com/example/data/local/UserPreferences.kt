package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.DetectionThresholds
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.resQDataStore: DataStore<Preferences> by preferencesDataStore(name = "resqbridge_prefs")

class UserPreferences(private val context: Context) {

    private object Keys {
        val ACTIVE_USER_ID = stringPreferencesKey("active_user_id")
        val FASTAPI_BASE_URL = stringPreferencesKey("fastapi_base_url")
        val ACCEL_THRESHOLD_G = doublePreferencesKey("accel_threshold_g")
        val GYRO_THRESHOLD_DEG = doublePreferencesKey("gyro_threshold_deg")
        val SPEED_DROP_KMH = doublePreferencesKey("speed_drop_kmh")
        val SPEED_WINDOW_SEC = intPreferencesKey("speed_window_sec")
        val CONFIRM_TIMEOUT_SEC = intPreferencesKey("confirm_timeout_sec")
        val COOLDOWN_SEC = intPreferencesKey("cooldown_sec")
        val SMOOTHING_ALPHA = doublePreferencesKey("smoothing_alpha")
    }

    val activeUserId: Flow<String?> = context.resQDataStore.data.map { prefs ->
        prefs[Keys.ACTIVE_USER_ID]?.takeIf { it.isNotBlank() }
    }

    val futureFastApiBaseUrl: Flow<String> = context.resQDataStore.data.map { prefs ->
        prefs[Keys.FASTAPI_BASE_URL].orEmpty()
    }

    val thresholds: Flow<DetectionThresholds> = context.resQDataStore.data.map { prefs ->
        DetectionThresholds(
            accelThresholdG = prefs[Keys.ACCEL_THRESHOLD_G] ?: DetectionThresholds.DEFAULT.accelThresholdG,
            gyroThresholdDegPerSec = prefs[Keys.GYRO_THRESHOLD_DEG] ?: DetectionThresholds.DEFAULT.gyroThresholdDegPerSec,
            speedDropKmh = prefs[Keys.SPEED_DROP_KMH] ?: DetectionThresholds.DEFAULT.speedDropKmh,
            speedWindowSeconds = prefs[Keys.SPEED_WINDOW_SEC] ?: DetectionThresholds.DEFAULT.speedWindowSeconds,
            confirmationTimeoutSeconds = prefs[Keys.CONFIRM_TIMEOUT_SEC] ?: DetectionThresholds.DEFAULT.confirmationTimeoutSeconds,
            cooldownSeconds = prefs[Keys.COOLDOWN_SEC] ?: DetectionThresholds.DEFAULT.cooldownSeconds,
            smoothingAlpha = prefs[Keys.SMOOTHING_ALPHA] ?: DetectionThresholds.DEFAULT.smoothingAlpha
        )
    }

    suspend fun setActiveUserId(userId: String?) {
        context.resQDataStore.edit { prefs ->
            if (userId.isNullOrBlank()) {
                prefs.remove(Keys.ACTIVE_USER_ID)
            } else {
                prefs[Keys.ACTIVE_USER_ID] = userId
            }
        }
    }

    suspend fun setFutureFastApiBaseUrl(url: String) {
        context.resQDataStore.edit { prefs ->
            prefs[Keys.FASTAPI_BASE_URL] = url.trim()
        }
    }

    suspend fun saveThresholds(thresholds: DetectionThresholds) {
        context.resQDataStore.edit { prefs ->
            prefs[Keys.ACCEL_THRESHOLD_G] = thresholds.accelThresholdG.coerceIn(1.5, 10.0)
            prefs[Keys.GYRO_THRESHOLD_DEG] = thresholds.gyroThresholdDegPerSec.coerceIn(60.0, 600.0)
            prefs[Keys.SPEED_DROP_KMH] = thresholds.speedDropKmh.coerceIn(10.0, 100.0)
            prefs[Keys.SPEED_WINDOW_SEC] = thresholds.speedWindowSeconds.coerceIn(1, 10)
            prefs[Keys.CONFIRM_TIMEOUT_SEC] = thresholds.confirmationTimeoutSeconds.coerceIn(10, 120)
            prefs[Keys.COOLDOWN_SEC] = thresholds.cooldownSeconds.coerceIn(5, 120)
            prefs[Keys.SMOOTHING_ALPHA] = thresholds.smoothingAlpha.coerceIn(0.05, 0.9)
        }
    }

    suspend fun resetThresholds() {
        saveThresholds(DetectionThresholds.DEFAULT)
    }
}
