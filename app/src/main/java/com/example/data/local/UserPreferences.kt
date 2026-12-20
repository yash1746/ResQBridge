package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AppLanguage
import com.example.domain.model.AppPreferencesState
import com.example.domain.model.DetectionThresholds
import com.example.domain.model.SpeedUnit
import com.example.domain.model.ThemeMode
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
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val SPEED_UNIT = stringPreferencesKey("speed_unit")
        val ALERT_VIBRATION = booleanPreferencesKey("alert_vibration")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val LANGUAGE_SELECTED_USERS = stringSetPreferencesKey("language_selected_users")
    }

    val activeUserId: Flow<String?> = context.resQDataStore.data.map { prefs ->
        prefs[Keys.ACTIVE_USER_ID]?.takeIf { it.isNotBlank() }
    }

    val futureFastApiBaseUrl: Flow<String> = context.resQDataStore.data.map { prefs ->
        prefs[Keys.FASTAPI_BASE_URL].orEmpty()
    }

    val appPreferences: Flow<AppPreferencesState> = context.resQDataStore.data.map { prefs ->
        AppPreferencesState(
            themeMode = ThemeMode.fromKey(prefs[Keys.THEME_MODE]),
            language = AppLanguage.fromCode(prefs[Keys.APP_LANGUAGE]),
            speedUnit = SpeedUnit.fromKey(prefs[Keys.SPEED_UNIT]),
            alertVibrationEnabled = prefs[Keys.ALERT_VIBRATION] ?: true,
            keepScreenOnWhileMonitoring = prefs[Keys.KEEP_SCREEN_ON] ?: false
        )
    }

    val languageSelectedUserIds: Flow<Set<String>> = context.resQDataStore.data.map { prefs ->
        prefs[Keys.LANGUAGE_SELECTED_USERS].orEmpty()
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

    suspend fun setThemeMode(mode: ThemeMode) {
        context.resQDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.storageKey
        }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.resQDataStore.edit { prefs ->
            prefs[Keys.APP_LANGUAGE] = language.code
        }
    }

    suspend fun markLanguageSelectedForUser(userId: String, language: AppLanguage) {
        context.resQDataStore.edit { prefs ->
            prefs[Keys.APP_LANGUAGE] = language.code
            val updated = prefs[Keys.LANGUAGE_SELECTED_USERS].orEmpty() + userId
            prefs[Keys.LANGUAGE_SELECTED_USERS] = updated
        }
    }

    suspend fun setSpeedUnit(unit: SpeedUnit) {
        context.resQDataStore.edit { prefs ->
            prefs[Keys.SPEED_UNIT] = unit.storageKey
        }
    }

    suspend fun setAlertVibrationEnabled(enabled: Boolean) {
        context.resQDataStore.edit { prefs ->
            prefs[Keys.ALERT_VIBRATION] = enabled
        }
    }

    suspend fun setKeepScreenOnWhileMonitoring(enabled: Boolean) {
        context.resQDataStore.edit { prefs ->
            prefs[Keys.KEEP_SCREEN_ON] = enabled
        }
    }

    suspend fun saveConfirmationTimeoutSeconds(seconds: Int) {
        context.resQDataStore.edit { prefs ->
            prefs[Keys.CONFIRM_TIMEOUT_SEC] = seconds.coerceIn(10, 120)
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
