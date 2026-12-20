package com.example.domain.detection

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import com.example.data.local.EmergencyContactEntity
import com.example.data.local.IncidentEntity
import com.example.data.local.VehicleEntity
import com.example.domain.model.ConfirmationStatus
import com.example.domain.model.DetectionEvaluation
import com.example.domain.model.DetectionSource
import com.example.domain.model.DeviceConnectivityDto
import com.example.domain.model.EmergencyContactPayloadDto
import com.example.domain.model.IncidentPacketDto
import com.example.domain.model.LocationPayloadDto
import com.example.domain.model.PreprocessedReading
import com.example.domain.model.ResponseStatus
import com.example.domain.model.SensorAvailability
import com.example.domain.model.SensorSnapshotDto
import com.example.domain.model.SeverityEstimate
import com.example.domain.model.SyncStatus
import com.example.domain.model.TriggeredConditionDto
import com.example.domain.model.VehiclePayloadDto
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.time.Instant
import java.util.Locale

object IncidentPacketBuilder {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val packetAdapter = moshi.adapter(IncidentPacketDto::class.java).indent("  ")

    fun buildIncidentEntity(
        context: Context,
        incidentId: String,
        userId: String,
        detectedAtMs: Long,
        source: DetectionSource,
        reading: PreprocessedReading,
        evaluation: DetectionEvaluation?,
        severity: SeverityEstimate,
        confirmationStatus: ConfirmationStatus,
        userNotes: String,
        hazardInfo: String,
        vehicle: VehicleEntity?,
        emergencyContact: EmergencyContactEntity?,
        syncStatus: SyncStatus,
        responseStatus: ResponseStatus,
        isTestEvent: Boolean = false
    ): IncidentEntity {
        val networkStatus = readNetworkStatus(context)
        val locationPayload = LocationPayloadDto(
            status = reading.gps.availability.label,
            latitude = reading.gps.latitude,
            longitude = reading.gps.longitude,
            speed_kmh = reading.gps.speedKmh,
            accuracy_meters = reading.gps.accuracyMeters
        )
        val sensorPayload = SensorSnapshotDto(
            accelerometer_status = if (reading.accelAvailable) SensorAvailability.AVAILABLE.label else SensorAvailability.UNAVAILABLE.label,
            accel_x_ms2 = if (reading.accelAvailable) reading.accelXMs2 else null,
            accel_y_ms2 = if (reading.accelAvailable) reading.accelYMs2 else null,
            accel_z_ms2 = if (reading.accelAvailable) reading.accelZMs2 else null,
            accel_magnitude_g = if (reading.accelAvailable) reading.accelMagnitudeG else null,
            gyroscope_status = if (reading.gyroAvailable) SensorAvailability.AVAILABLE.label else SensorAvailability.UNAVAILABLE.label,
            gyro_x_rad_sec = if (reading.gyroAvailable) reading.gyroXRadSec else null,
            gyro_y_rad_sec = if (reading.gyroAvailable) reading.gyroYRadSec else null,
            gyro_z_rad_sec = if (reading.gyroAvailable) reading.gyroZRadSec else null,
            gyro_magnitude_deg_sec = if (reading.gyroAvailable) reading.gyroMagnitudeDegSec else null,
            speed_drop_kmh_in_window = reading.speedDropKmhInWindow,
            reliable_stream_count = reading.reliableStreamCount
        )
        val triggeredDtos = evaluation?.triggeredConditions?.map {
            TriggeredConditionDto(
                code = it.code,
                label = it.label,
                observed_value = it.observedValue,
                threshold_value = it.thresholdValue
            )
        } ?: emptyList()

        val vehiclePayload = VehiclePayloadDto(
            make_model = vehicle?.makeModel?.takeIf { it.isNotBlank() } ?: "Not Available",
            plate_number = vehicle?.plateNumber?.takeIf { it.isNotBlank() } ?: "Not Available",
            color = vehicle?.color?.takeIf { it.isNotBlank() } ?: "Not Available",
            vehicle_type = vehicle?.vehicleType?.takeIf { it.isNotBlank() } ?: "Not Available"
        )
        val contactPayload = EmergencyContactPayloadDto(
            name = emergencyContact?.name?.takeIf { it.isNotBlank() } ?: "Not Available",
            relationship = emergencyContact?.relationship?.takeIf { it.isNotBlank() } ?: "Not Available",
            phone = emergencyContact?.phone?.takeIf { it.isNotBlank() } ?: "Not Available"
        )
        val devicePayload = DeviceConnectivityDto(
            network_status = networkStatus,
            device_model = "${Build.MANUFACTURER} ${Build.MODEL}",
            android_version = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            app_mode = "Local-Only (Pending Future FastAPI Sync)"
        )

        val dto = IncidentPacketDto(
            incident_id = incidentId,
            user_id = userId,
            detected_at_iso = Instant.ofEpochMilli(detectedAtMs).toString(),
            detected_at_epoch_ms = detectedAtMs,
            source = source.name,
            is_test_event = isTestEvent,
            location = locationPayload,
            sensor_readings = sensorPayload,
            triggered_conditions = triggeredDtos,
            estimated_crash_severity = severity.level.name,
            severity_rationale = severity.rationale,
            severity_disclaimer = "Estimates potential crash severity from sensor rules only. Does not determine actual occupant medical injuries.",
            rule_evidence_indicator = evaluation?.ruleEvidenceRatio ?: 0.0,
            occupant_confirmation_status = confirmationStatus.name,
            user_notes = userNotes.ifBlank { "None provided" },
            hazard_info = hazardInfo.ifBlank { "Unknown" },
            vehicle = vehiclePayload,
            emergency_contact = contactPayload,
            device_connectivity = devicePayload
        )

        val locationSummary = if (reading.gps.latitude != null && reading.gps.longitude != null) {
            String.format(
                Locale.US,
                "%.5f, %.5f (±%.0fm)%s",
                reading.gps.latitude,
                reading.gps.longitude,
                reading.gps.accuracyMeters ?: 0f,
                reading.gps.speedKmh?.let { String.format(Locale.US, " • %.1f km/h", it) } ?: ""
            )
        } else {
            "Not Available (${reading.gps.availability.label})"
        }

        val sensorSummary = buildString {
            if (reading.accelAvailable) {
                append(String.format(Locale.US, "Accel %.2f g", reading.accelMagnitudeG))
            } else {
                append("Accel Not Available")
            }
            append(" • ")
            if (reading.gyroAvailable) {
                append(String.format(Locale.US, "Gyro %.1f °/s", reading.gyroMagnitudeDegSec))
            } else {
                append("Gyro Not Available")
            }
            append(" • Streams: ${reading.reliableStreamCount}/3")
        }

        val triggeredSummary = if (triggeredDtos.isEmpty()) {
            if (source == DetectionSource.MANUAL_SOS) "Manual emergency activation by user" else "None recorded"
        } else {
            triggeredDtos.joinToString("\n") { "${it.label}: ${it.observed_value} (${it.threshold_value})" }
        }

        val vehicleSummary = if (vehicle != null && vehicle.makeModel.isNotBlank()) {
            "${vehicle.makeModel} (${vehicle.color.ifBlank { "Color Unknown" }}) • ${vehicle.plateNumber.ifBlank { "Plate N/A" }}"
        } else {
            "Not Available"
        }

        val contactSummary = if (emergencyContact != null && emergencyContact.name.isNotBlank()) {
            "${emergencyContact.name} (${emergencyContact.relationship.ifBlank { "Contact" }}) • ${emergencyContact.phone}"
        } else {
            "Not Available"
        }

        return IncidentEntity(
            incidentId = incidentId,
            userId = userId,
            detectedAtMs = detectedAtMs,
            queuedAtMs = if (syncStatus == SyncStatus.LOCAL_ONLY_PENDING_SYNC) System.currentTimeMillis() else null,
            source = source.name,
            isTestEvent = isTestEvent,
            estimatedSeverity = severity.level.name,
            severityRationale = severity.rationale,
            ruleEvidenceRatio = evaluation?.ruleEvidenceRatio ?: 0.0,
            triggeredConditionsSummary = triggeredSummary,
            locationSummary = locationSummary,
            sensorSummary = sensorSummary,
            vehicleSummary = vehicleSummary,
            emergencyContactSummary = contactSummary,
            deviceConnectivitySummary = "${devicePayload.device_model} • $networkStatus",
            confirmationStatus = confirmationStatus.name,
            userNotes = userNotes.trim(),
            hazardInfo = hazardInfo.trim().ifBlank { "Unknown" },
            syncStatus = syncStatus.name,
            responseStatus = responseStatus.name,
            fullPacketJson = packetAdapter.toJson(dto)
        )
    }

    private fun readNetworkStatus(context: Context): String {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return "Unknown"
            val network = cm.activeNetwork ?: return "Offline"
            val caps = cm.getNetworkCapabilities(network) ?: return "Offline"
            when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi Connected"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular Connected"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet Connected"
                else -> "Connected (Other)"
            }
        } catch (_: SecurityException) {
            "Unknown"
        }
    }
}
