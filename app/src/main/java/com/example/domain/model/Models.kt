package com.example.domain.model

import com.squareup.moshi.JsonClass

enum class ActivityClassification(val label: String) {
    INACTIVE("Monitoring Inactive"),
    NORMAL("Normal Activity"),
    SUSPICIOUS("Suspicious Movement"),
    POSSIBLE_ACCIDENT("Possible Accident")
}

enum class SeverityLevel(val label: String) {
    LOW("Low"),
    MODERATE("Moderate"),
    HIGH("High"),
    CRITICAL("Critical"),
    UNKNOWN("Unknown")
}

enum class DetectionSource(val label: String) {
    AUTO_RULE_ENGINE("Automatic Rule Engine"),
    MANUAL_SOS("Manual SOS")
}

enum class ConfirmationStatus(val label: String) {
    PENDING("Awaiting Response"),
    SAFE("User Confirmed Safe"),
    NEEDS_HELP("Emergency Assistance Requested"),
    TIMEOUT_NO_RESPONSE("Timeout — No Response"),
    MANUAL_BYPASS("Manual SOS (Immediate)")
}

enum class SyncStatus(val label: String) {
    LOCAL_ONLY_PENDING_SYNC("Stored Locally — Pending Backend Sync"),
    SAFE_LOCAL_RECORD("Recorded Locally (Dismissed Safe)"),
    SYNCED_BACKEND_ACK("Backend Acknowledged")
}

enum class ResponseStatus(val label: String) {
    DETECTED("Accident Detected"),
    QUEUED_LOCAL("Incident Queued Locally"),
    RECEIVED_BY_BACKEND("Received by Backend"),
    ASSESSING_RESOURCES("Resources Being Assessed"),
    RESPONDER_ASSIGNED("Responder Assigned"),
    DISPATCHED("Emergency Response Dispatched"),
    HOSPITAL_COORDINATION("Hospital Coordination"),
    RESOLVED("Incident Resolved"),
    DISMISSED_SAFE("Dismissed — Occupant Safe")
}

enum class SensorAvailability(val label: String) {
    AVAILABLE("Available"),
    UNAVAILABLE("Not Available"),
    PERMISSION_DENIED("Permission Denied"),
    WAITING_FIX("Waiting for Fix")
}

data class DetectionThresholds(
    val accelThresholdG: Double = 3.0,
    val gyroThresholdDegPerSec: Double = 200.0,
    val speedDropKmh: Double = 30.0,
    val speedWindowSeconds: Int = 2,
    val confirmationTimeoutSeconds: Int = 30,
    val cooldownSeconds: Int = 15,
    val smoothingAlpha: Double = 0.25,
    val sustainWindowMillis: Long = 250L
) {
    companion object {
        val DEFAULT = DetectionThresholds()
    }
}

data class RawAccelSample(
    val xMs2: Float,
    val yMs2: Float,
    val zMs2: Float,
    val timestampMs: Long
)

data class RawGyroSample(
    val xRadSec: Float,
    val yRadSec: Float,
    val zRadSec: Float,
    val timestampMs: Long
)

data class GpsReading(
    val latitude: Double?,
    val longitude: Double?,
    val speedKmh: Double?,
    val accuracyMeters: Float?,
    val timestampMs: Long,
    val availability: SensorAvailability
) {
    val isReliable: Boolean
        get() = availability == SensorAvailability.AVAILABLE &&
            latitude != null &&
            longitude != null &&
            (accuracyMeters == null || accuracyMeters <= 50f)

    companion object {
        fun unavailable(
            status: SensorAvailability = SensorAvailability.UNAVAILABLE,
            timestampMs: Long = System.currentTimeMillis()
        ) = GpsReading(
            latitude = null,
            longitude = null,
            speedKmh = null,
            accuracyMeters = null,
            timestampMs = timestampMs,
            availability = status
        )
    }
}

data class SensorGraphPoint(
    val timestampMs: Long,
    val x: Float,
    val y: Float,
    val z: Float,
    val magnitude: Float
)

data class PreprocessedReading(
    val timestampMs: Long,
    val accelAvailable: Boolean,
    val accelXMs2: Float,
    val accelYMs2: Float,
    val accelZMs2: Float,
    val accelMagnitudeMs2: Float,
    val accelMagnitudeG: Double,
    val gyroAvailable: Boolean,
    val gyroXRadSec: Float,
    val gyroYRadSec: Float,
    val gyroZRadSec: Float,
    val gyroMagnitudeDegSec: Double,
    val gps: GpsReading,
    val speedDropKmhInWindow: Double?,
    val reliableStreamCount: Int,
    val peakAccelG: Double = accelMagnitudeG,
    val peakGyroDegSec: Double = gyroMagnitudeDegSec
) {
    companion object {
        val EMPTY = PreprocessedReading(
            timestampMs = 0L,
            accelAvailable = false,
            accelXMs2 = 0f,
            accelYMs2 = 0f,
            accelZMs2 = 0f,
            accelMagnitudeMs2 = 0f,
            accelMagnitudeG = 0.0,
            gyroAvailable = false,
            gyroXRadSec = 0f,
            gyroYRadSec = 0f,
            gyroZRadSec = 0f,
            gyroMagnitudeDegSec = 0.0,
            gps = GpsReading.unavailable(),
            speedDropKmhInWindow = null,
            reliableStreamCount = 0,
            peakAccelG = 0.0,
            peakGyroDegSec = 0.0
        )
    }
}

data class TriggeredCondition(
    val code: String,
    val label: String,
    val observedValue: String,
    val thresholdValue: String
)

data class DetectionEvaluation(
    val classification: ActivityClassification,
    val triggeredConditions: List<TriggeredCondition>,
    val ruleEvidenceRatio: Double,
    val inCooldown: Boolean,
    val cooldownRemainingSeconds: Int,
    val eventId: String? = null,
    val explanation: String
)

data class SeverityEstimate(
    val level: SeverityLevel,
    val rationale: String,
    val contributingConditions: List<String>,
    val reliableDataSufficient: Boolean
)

data class DebugLogEntry(
    val timestampMs: Long,
    val accelG: Double?,
    val gyroDegSec: Double?,
    val speedKmh: Double?,
    val classification: ActivityClassification,
    val note: String
)

data class SensorHardwareStatus(
    val accelerometer: SensorAvailability = SensorAvailability.UNAVAILABLE,
    val gyroscope: SensorAvailability = SensorAvailability.UNAVAILABLE,
    val gps: SensorAvailability = SensorAvailability.UNAVAILABLE
)

data class PendingAccidentAlert(
    val eventId: String,
    val detectedAtMs: Long,
    val reading: PreprocessedReading,
    val evaluation: DetectionEvaluation,
    val severity: SeverityEstimate,
    val timeoutSeconds: Int,
    val isTestEvent: Boolean = false
)

@JsonClass(generateAdapter = true)
data class IncidentPacketDto(
    val incident_id: String,
    val user_id: String,
    val detected_at_iso: String,
    val detected_at_epoch_ms: Long,
    val source: String,
    val is_test_event: Boolean,
    val location: LocationPayloadDto,
    val sensor_readings: SensorSnapshotDto,
    val triggered_conditions: List<TriggeredConditionDto>,
    val estimated_crash_severity: String,
    val severity_rationale: String,
    val severity_disclaimer: String,
    val rule_evidence_indicator: Double,
    val occupant_confirmation_status: String,
    val user_notes: String,
    val hazard_info: String,
    val vehicle: VehiclePayloadDto,
    val emergency_contact: EmergencyContactPayloadDto,
    val device_connectivity: DeviceConnectivityDto
)

@JsonClass(generateAdapter = true)
data class LocationPayloadDto(
    val status: String,
    val latitude: Double?,
    val longitude: Double?,
    val speed_kmh: Double?,
    val accuracy_meters: Float?
)

@JsonClass(generateAdapter = true)
data class SensorSnapshotDto(
    val accelerometer_status: String,
    val accel_x_ms2: Float?,
    val accel_y_ms2: Float?,
    val accel_z_ms2: Float?,
    val accel_magnitude_g: Double?,
    val gyroscope_status: String,
    val gyro_x_rad_sec: Float?,
    val gyro_y_rad_sec: Float?,
    val gyro_z_rad_sec: Float?,
    val gyro_magnitude_deg_sec: Double?,
    val speed_drop_kmh_in_window: Double?,
    val reliable_stream_count: Int
)

@JsonClass(generateAdapter = true)
data class TriggeredConditionDto(
    val code: String,
    val label: String,
    val observed_value: String,
    val threshold_value: String
)

@JsonClass(generateAdapter = true)
data class VehiclePayloadDto(
    val make_model: String,
    val plate_number: String,
    val color: String,
    val vehicle_type: String
)

@JsonClass(generateAdapter = true)
data class EmergencyContactPayloadDto(
    val name: String,
    val relationship: String,
    val phone: String
)

@JsonClass(generateAdapter = true)
data class DeviceConnectivityDto(
    val network_status: String,
    val device_model: String,
    val android_version: String,
    val app_mode: String
)
