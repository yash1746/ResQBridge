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
    val englishLabel: String,
    val regionHint: String
) {
    ENGLISH("en", "English", "English", "All India / Nagaland / Arunachal"),
    HINDI("hi", "हिन्दी", "Hindi", "North & Central India"),
    BENGALI("bn", "বাংলা", "Bengali", "West Bengal, Tripura"),
    MARATHI("mr", "मराठी", "Marathi", "Maharashtra"),
    TELUGU("te", "తెలుగు", "Telugu", "Andhra Pradesh, Telangana"),
    TAMIL("ta", "தமிழ்", "Tamil", "Tamil Nadu, Puducherry"),
    GUJARATI("gu", "ગુજરાતી", "Gujarati", "Gujarat"),
    KANNADA("kn", "ಕನ್ನಡ", "Kannada", "Karnataka"),
    MALAYALAM("ml", "മലയാളം", "Malayalam", "Kerala"),
    PUNJABI("pa", "ਪੰਜਾਬੀ", "Punjabi", "Punjab"),
    ODIA("or", "ଓଡ଼ିଆ", "Odia", "Odisha"),
    ASSAMESE("as", "অসমীয়া", "Assamese", "Assam"),
    KONKANI("kok", "कोंकणी", "Konkani", "Goa"),
    NEPALI("ne", "नेपाली", "Nepali", "Sikkim"),
    MANIPURI("mni", "মৈতৈলোন্", "Manipuri", "Manipur"),
    MIZO("lus", "Mizo ṭawng", "Mizo", "Mizoram"),
    KHASI("kha", "Khasi", "Khasi", "Meghalaya"),
    URDU("ur", "اردو", "Urdu", "J&K, Telangana, UP, Bihar"),
    KASHMIRI("ks", "کٲشُر", "Kashmiri", "Jammu & Kashmir"),
    DOGRI("doi", "डोगरी", "Dogri", "Jammu & Kashmir"),
    MAITHILI("mai", "मैथिली", "Maithili", "Bihar"),
    SANTALI("sat", "संताली", "Santali", "Jharkhand"),
    BODO("brx", "बड़ो", "Bodo", "Assam"),
    SANSKRIT("sa", "संस्कृतम्", "Sanskrit", "Uttarakhand");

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
