package com.example.domain.model

import java.util.Locale

enum class ThemeMode(val storageKey: String, val label: String) {
    SYSTEM("system", "System"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark");

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.storageKey == key } ?: SYSTEM
    }
}

enum class AppLanguage(
    val code: String,
    val nativeLabel: String,
    val englishLabel: String
) {
    ENGLISH("en", "English", "English"),
    HINDI("hi", "हिन्दी", "Hindi"),
    BENGALI("bn", "বাংলা", "Bengali"),
    MARATHI("mr", "मराठी", "Marathi"),
    TELUGU("te", "తెలుగు", "Telugu"),
    TAMIL("ta", "தமிழ்", "Tamil"),
    GUJARATI("gu", "ગુજરાતી", "Gujarati"),
    KANNADA("kn", "ಕನ್ನಡ", "Kannada"),
    MALAYALAM("ml", "മലയാളം", "Malayalam"),
    PUNJABI("pa", "ਪੰਜਾਬੀ", "Punjabi");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code == code } ?: ENGLISH
    }
}

enum class SpeedUnit(val storageKey: String, val unitLabel: String) {
    KMH("kmh", "km/h"),
    MPH("mph", "mph");

    fun convertFromKmh(kmh: Double): Double = when (this) {
        KMH -> kmh
        MPH -> kmh * 0.621371
    }

    fun formatSpeed(kmh: Double, decimals: Int = 1): String {
        val value = convertFromKmh(kmh)
        return String.format(Locale.US, "%.${decimals}f %s", value, unitLabel)
    }

    companion object {
        fun fromKey(key: String?): SpeedUnit =
            entries.firstOrNull { it.storageKey == key } ?: KMH
    }
}

data class AppPreferencesState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val speedUnit: SpeedUnit = SpeedUnit.KMH,
    val alertVibrationEnabled: Boolean = true,
    val keepScreenOnWhileMonitoring: Boolean = false
)
