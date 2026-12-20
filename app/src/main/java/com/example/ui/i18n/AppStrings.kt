package com.example.ui.i18n

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import com.example.domain.model.AppLanguage
import com.example.domain.model.ThemeMode

@Immutable
data class AppStrings(
    val navHome: String,
    val navDetection: String,
    val navIncidents: String,
    val navProfile: String,
    val profileTitle: String,
    val personalInfoTitle: String,
    val emergencyContactsTitle: String,
    val emergencyContactsSubtitle: String,
    val vehicleInfoTitle: String,
    val settingsTitle: String,
    val settingsSubtitle: String,
    val fullNameLabel: String,
    val ageLabel: String,
    val phoneLabel: String,
    val saveProfile: String,
    val addContact: String,
    val noContactsYet: String,
    val makeModelLabel: String,
    val plateLabel: String,
    val colorLabel: String,
    val typeLabel: String,
    val saveVehicle: String,
    val notAddedYet: String,
    val googleAccount: String,
    val localAccount: String,
    val logOut: String,
    val logoutConfirmTitle: String,
    val logoutConfirmMessage: String,
    val cancel: String,
    val save: String,
    val appearanceSection: String,
    val themeModeLabel: String,
    val themeSystem: String,
    val themeLight: String,
    val themeDark: String,
    val languageLabel: String,
    val unitsLabel: String,
    val metricLabel: String,
    val imperialLabel: String,
    val safetyAlertsSection: String,
    val notificationsLabel: String,
    val notificationsEnabled: String,
    val notificationsDisabled: String,
    val enable: String,
    val alertVibrationLabel: String,
    val alertVibrationDesc: String,
    val countdownLabel: String,
    val countdownDesc: String,
    val keepScreenOnLabel: String,
    val keepScreenOnDesc: String,
    val detectionSyncSection: String,
    val openDetectionThresholds: String,
    val openDetectionThresholdsDesc: String,
    val futureApiTitle: String,
    val futureApiDesc: String,
    val futureApiUrlLabel: String,
    val saveEndpoint: String,
    val aboutSection: String,
    val versionLabel: String,
    val detectionModeLabel: String,
    val detectionModeValue: String,
    val privacyNote: String,
    val contactsCountFormat: (Int) -> String,
    val primaryPrefix: String
) {
    fun themeLabel(mode: ThemeMode): String = when (mode) {
        ThemeMode.SYSTEM -> themeSystem
        ThemeMode.LIGHT -> themeLight
        ThemeMode.DARK -> themeDark
    }
}

private val EnglishStrings = AppStrings(
    navHome = "Home",
    navDetection = "Detection",
    navIncidents = "Incidents",
    navProfile = "Profile",
    profileTitle = "Profile",
    personalInfoTitle = "Personal Information",
    emergencyContactsTitle = "Emergency Contacts",
    emergencyContactsSubtitle = "Included in generated incident packets",
    vehicleInfoTitle = "Vehicle Information",
    settingsTitle = "Settings",
    settingsSubtitle = "Theme, language, alerts, units & sync",
    fullNameLabel = "Full Name",
    ageLabel = "Age",
    phoneLabel = "Phone Number",
    saveProfile = "Save Profile",
    addContact = "Add Contact",
    noContactsYet = "No emergency contacts saved yet.",
    makeModelLabel = "Make & Model",
    plateLabel = "Plate",
    colorLabel = "Color",
    typeLabel = "Type",
    saveVehicle = "Save Vehicle",
    notAddedYet = "Not added yet",
    googleAccount = "Google Account",
    localAccount = "Local Account",
    logOut = "Log Out",
    logoutConfirmTitle = "Log out of ResQBridge?",
    logoutConfirmMessage = "Active accident monitoring will stop until you sign back in.",
    cancel = "Cancel",
    save = "Save",
    appearanceSection = "Appearance & Language",
    themeModeLabel = "Theme Mode",
    themeSystem = "System",
    themeLight = "Light",
    themeDark = "Dark",
    languageLabel = "Language",
    unitsLabel = "Speed Units",
    metricLabel = "km/h",
    imperialLabel = "mph",
    safetyAlertsSection = "Safety & Alerts",
    notificationsLabel = "Emergency Notifications",
    notificationsEnabled = "Enabled",
    notificationsDisabled = "Permission required for alert banners",
    enable = "Enable",
    alertVibrationLabel = "Alert Vibration",
    alertVibrationDesc = "Vibrate when a possible accident is detected",
    countdownLabel = "Confirmation Countdown",
    countdownDesc = "Seconds before escalating an unanswered alert",
    keepScreenOnLabel = "Keep Screen On",
    keepScreenOnDesc = "Prevent sleep while monitoring is active",
    detectionSyncSection = "Detection & Sync",
    openDetectionThresholds = "Sensor Thresholds",
    openDetectionThresholdsDesc = "Configure rule-based impact, rotation & speed limits",
    futureApiTitle = "Backend Sync Endpoint",
    futureApiDesc = "Store a future FastAPI base URL here. Remote transmission remains disabled until an API adapter is connected.",
    futureApiUrlLabel = "Future FastAPI Base URL",
    saveEndpoint = "Save Future Endpoint",
    aboutSection = "About",
    versionLabel = "Version",
    detectionModeLabel = "Detection Engine",
    detectionModeValue = "Rule-based (no ML/AI)",
    privacyNote = "Your profile, vehicle details, and incident history stay on your device unless you configure a future server.",
    contactsCountFormat = { count -> if (count == 1) "1 contact saved" else "$count contacts saved" },
    primaryPrefix = "Primary"
)

private val HindiStrings = AppStrings(
    navHome = "होम",
    navDetection = "डिटेक्शन",
    navIncidents = "घटनाएं",
    navProfile = "प्रोफ़ाइल",
    profileTitle = "प्रोफ़ाइल",
    personalInfoTitle = "व्यक्तिगत जानकारी",
    emergencyContactsTitle = "आपातकालीन संपर्क",
    emergencyContactsSubtitle = "घटना पैकेट में शामिल किया जाएगा",
    vehicleInfoTitle = "वाहन की जानकारी",
    settingsTitle = "सेटिंग्स",
    settingsSubtitle = "थीम, भाषा, अलर्ट, यूनिट्स और सिंक",
    fullNameLabel = "पूरा नाम",
    ageLabel = "आयु",
    phoneLabel = "फ़ोन नंबर",
    saveProfile = "प्रोफ़ाइल सहेजें",
    addContact = "संपर्क जोड़ें",
    noContactsYet = "अभी तक कोई आपातकालीन संपर्क नहीं जुड़ा है।",
    makeModelLabel = "मेक और मॉडल",
    plateLabel = "नंबर प्लेट",
    colorLabel = "रंग",
    typeLabel = "प्रकार",
    saveVehicle = "वाहन सहेजें",
    notAddedYet = "अभी जोड़ा नहीं गया",
    googleAccount = "Google खाता",
    localAccount = "लोकल खाता",
    logOut = "लॉग आउट",
    logoutConfirmTitle = "क्या ResQBridge से लॉग आउट करें?",
    logoutConfirmMessage = "दोबारा साइन इन करने तक दुर्घटना निगरानी बंद रहेगी।",
    cancel = "रद्द करें",
    save = "सहेजें",
    appearanceSection = "दिखावट और भाषा",
    themeModeLabel = "थीम मोड",
    themeSystem = "सिस्टम",
    themeLight = "लाइट",
    themeDark = "डार्क",
    languageLabel = "भाषा",
    unitsLabel = "गति की इकाई",
    metricLabel = "km/h",
    imperialLabel = "mph",
    safetyAlertsSection = "सुरक्षा और अलर्ट",
    notificationsLabel = "आपातकालीन सूचनाएं",
    notificationsEnabled = "सक्रिय",
    notificationsDisabled = "अलर्ट बैनर के लिए अनुमति आवश्यक है",
    enable = "सक्रिय करें",
    alertVibrationLabel = "अलर्ट कंपन",
    alertVibrationDesc = "संभावित दुर्घटना होने पर फ़ोन कंपन करे",
    countdownLabel = "पुष्टि काउंटडाउन",
    countdownDesc = "उत्तर न मिलने पर अलर्ट बढ़ाने का समय (सेकंड)",
    keepScreenOnLabel = "स्क्रीन चालू रखें",
    keepScreenOnDesc = "निगरानी सक्रिय होने पर स्क्रीन बंद न हो",
    detectionSyncSection = "डिटेक्शन और सिंक",
    openDetectionThresholds = "सेंसर सीमाएं",
    openDetectionThresholdsDesc = "नियम-आधारित प्रभाव और गति सीमाएं बदलें",
    futureApiTitle = "बैकएंड सिंक एंडपॉइंट",
    futureApiDesc = "भविष्य के FastAPI सर्वर का URL यहां सहेजें। सर्वर जुड़ने तक रिमोट ट्रांसमिशन बंद रहेगा।",
    futureApiUrlLabel = "FastAPI बेस URL",
    saveEndpoint = "एंडपॉइंट सहेजें",
    aboutSection = "ऐप के बारे में",
    versionLabel = "संस्करण",
    detectionModeLabel = "डिटेक्शन इंजन",
    detectionModeValue = "नियम-आधारित (बिना ML/AI)",
    privacyNote = "आपकी प्रोफ़ाइल और घटना इतिहास आपके डिवाइस पर सुरक्षित रहता है।",
    contactsCountFormat = { count -> "$count संपर्क सहेजे गए" },
    primaryPrefix = "प्राथमिक"
)

fun stringsFor(language: AppLanguage): AppStrings = when (language) {
    AppLanguage.ENGLISH -> EnglishStrings
    AppLanguage.HINDI -> HindiStrings
    AppLanguage.BENGALI -> BengaliStrings
    AppLanguage.MARATHI -> MarathiStrings
    AppLanguage.TELUGU -> TeluguStrings
    AppLanguage.TAMIL -> TamilStrings
    AppLanguage.GUJARATI -> GujaratiStrings
    AppLanguage.KANNADA -> KannadaStrings
    AppLanguage.MALAYALAM -> MalayalamStrings
    AppLanguage.PUNJABI -> PunjabiStrings
    AppLanguage.ODIA -> OdiaStrings
    AppLanguage.ASSAMESE -> AssameseStrings
    AppLanguage.KONKANI -> KonkaniStrings
    AppLanguage.NEPALI -> NepaliStrings
    AppLanguage.MANIPURI -> ManipuriStrings
    AppLanguage.MIZO -> MizoStrings
    AppLanguage.KHASI -> KhasiStrings
    AppLanguage.URDU -> UrduStrings
    AppLanguage.KASHMIRI -> KashmiriStrings
    AppLanguage.DOGRI -> DogriStrings
    AppLanguage.MAITHILI -> MaithiliStrings
    AppLanguage.SANTALI -> SantaliStrings
    AppLanguage.BODO -> BodoStrings
    AppLanguage.SANSKRIT -> SanskritStrings
}

val LocalAppStrings = staticCompositionLocalOf { EnglishStrings }
