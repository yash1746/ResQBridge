package com.example.data.sync

import com.example.BuildConfig
import com.example.data.local.IncidentEntity
import com.example.data.local.UserEntity
import com.example.domain.model.ResponseStatus
import com.example.domain.model.SyncStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * Payload builder and REST gateway for posting ResQBridge incidents directly
 * to the Supabase `incidents` table so they appear live on the responder web portal.
 */
object SupabaseIncidentMapper {

    fun buildIncidentRowJson(
        incident: IncidentEntity,
        user: UserEntity? = null,
        nowIso: String = Instant.now().toString()
    ): JSONObject {
        val packet = runCatching { JSONObject(incident.fullPacketJson) }.getOrNull()
        val locationObj = packet?.optJSONObject("location") ?: JSONObject().apply {
            put("status", "UNKNOWN")
            put("summary", incident.locationSummary)
        }
        val sensorObj = packet?.optJSONObject("sensor_readings")
        val vehicleObj = packet?.optJSONObject("vehicle")
        val contactObj = packet?.optJSONObject("emergency_contact")
        val triggeredArray = packet?.optJSONArray("triggered_conditions") ?: JSONArray()

        val reliableStreams = sensorObj?.optInt("reliable_stream_count", 0) ?: 0
        val severityConfidence = when {
            incident.source == "MANUAL_SOS" -> "unknown"
            reliableStreams >= 1 -> "estimated"
            else -> "unknown"
        }

        val estimatedSeverity = when (incident.estimatedSeverity.uppercase()) {
            "CRITICAL" -> "critical"
            "HIGH" -> "high"
            "MODERATE" -> "moderate"
            "LOW" -> "low"
            else -> "unknown"
        }

        val detectionSource = when (incident.source.uppercase()) {
            "AUTO_RULE_ENGINE", "MANUAL_SOS" -> "smartphone_app"
            else -> "smartphone_app"
        }

        val occupantConfirmationStatus = when (incident.confirmationStatus.uppercase()) {
            "NEEDS_HELP", "SAFE", "MANUAL_BYPASS" -> "confirmed"
            "TIMEOUT_NO_RESPONSE" -> "not_yet_received"
            else -> "unknown"
        }

        val hazardLower = incident.hazardInfo.lowercase()
        val requestedResourceType = when {
            hazardLower.contains("fire") || hazardLower.contains("smoke") || hazardLower.contains("flame") -> "fire_rescue"
            hazardLower.contains("hazmat") || hazardLower.contains("chemical") || hazardLower.contains("gas leak") || hazardLower.contains("toxic") -> "hazmat"
            else -> "ambulance"
        }

        val hazardItems = incident.hazardInfo
            .split(',', ';')
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.equals("Unknown", ignoreCase = true) }

        val hazardsJson = JSONObject().apply {
            put("raw", incident.hazardInfo.ifBlank { "Unknown" })
            put("items", JSONArray(hazardItems))
        }

        val descriptionJson = JSONObject().apply {
            put("summary", incident.triggeredConditionsSummary.ifBlank { incident.source })
            put("user_notes", incident.userNotes.ifBlank { "None provided" })
            put("severity_rationale", incident.severityRationale)
            put("rule_evidence_ratio", incident.ruleEvidenceRatio)
            put("detection_source_detail", incident.source)
            put("occupant_confirmation_detail", incident.confirmationStatus)
            put("is_test_event", incident.isTestEvent)
            put("device_connectivity", incident.deviceConnectivitySummary)
            put("triggered_conditions", triggeredArray)
            if (user != null) {
                put("reported_by_name", user.fullName)
                put("reported_by_phone", user.phone)
                put("reported_by_email", user.email)
                put("reported_by_firebase_uid", user.userId)
            }
            if (contactObj != null) {
                put("emergency_contact", contactObj)
            }
        }

        val unknownCountJson = {
            JSONObject().apply {
                put("value", JSONObject.NULL)
                put("status", "UNKNOWN")
            }
        }

        val detectedIso = packet?.optString("detected_at_iso")?.takeIf { it.isNotBlank() }
            ?: Instant.ofEpochMilli(incident.detectedAtMs).toString()

        val overallStatus = if (incident.confirmationStatus.equals("SAFE", ignoreCase = true)) {
            "cancelled"
        } else {
            "active"
        }

        return JSONObject().apply {
            put("id", incident.incidentId)
            put("reported_by_user_id", JSONObject.NULL)
            put("detected_at", detectedIso)
            put("location", locationObj)
            put("estimated_severity", estimatedSeverity)
            put("severity_confidence", severityConfidence)
            put("detection_source", detectionSource)
            put("description", descriptionJson)
            put("occupants_count", unknownCountJson())
            put("occupant_confirmation_status", occupantConfirmationStatus)
            put("affected_people_count", unknownCountJson())
            put("hazards", hazardsJson)
            put("sensor_data", sensorObj ?: JSONObject.NULL)
            put("vehicle_info", vehicleObj ?: JSONObject.NULL)
            put("requested_resource_type", requestedResourceType)
            put("overall_incident_status", overallStatus)
            put("created_at", nowIso)
            put("updated_at", nowIso)
        }
    }
}

class SupabaseIncidentSyncGateway(
    private val supabaseUrlProvider: () -> String = { BuildConfig.SUPABASE_URL },
    private val supabaseAnonKeyProvider: () -> String = { BuildConfig.SUPABASE_ANON_KEY },
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()
) : IncidentSyncGateway {

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private const val URL_PLACEHOLDER = "SUPABASE_URL_DEFAULT_VALUE"
        private const val KEY_PLACEHOLDER = "SUPABASE_ANON_KEY_DEFAULT_VALUE"
    }

    private fun normalizedUrl(): String = supabaseUrlProvider().trim().trimEnd('/')
    private fun normalizedKey(): String = supabaseAnonKeyProvider().trim()

    override val isRemoteBackendConnected: Boolean
        get() {
            val url = normalizedUrl()
            val key = normalizedKey()
            return url.startsWith("https://") &&
                url != URL_PLACEHOLDER &&
                !url.contains("DEFAULT_VALUE") &&
                key.isNotBlank() &&
                key != KEY_PLACEHOLDER &&
                !key.contains("DEFAULT_VALUE")
        }

    override fun initialSyncStatus(): SyncStatus = SyncStatus.LOCAL_ONLY_PENDING_SYNC

    override suspend fun submitOrQueue(packet: com.example.domain.model.IncidentPacketDto): SyncResult {
        return SyncResult.QueuedLocally("Use syncIncident(entity, user) to push full Supabase row.")
    }

    override suspend fun syncIncident(
        incident: IncidentEntity,
        user: UserEntity?
    ): SyncResult = withContext(Dispatchers.IO) {
        if (!isRemoteBackendConnected) {
            return@withContext SyncResult.QueuedLocally(
                "Supabase credentials are not configured. Saved locally on device."
            )
        }

        val url = "${normalizedUrl()}/rest/v1/incidents"
        val key = normalizedKey()
        val payload = SupabaseIncidentMapper.buildIncidentRowJson(incident, user).toString()

        val request = Request.Builder()
            .url(url)
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .addHeader("apikey", key)
            .addHeader("Authorization", "Bearer $key")
            .addHeader("Content-Type", "application/json")
            .addHeader("Prefer", "return=minimal")
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    SyncResult.Acknowledged(
                        receivedAtIso = Instant.now().toString(),
                        responseStatus = ResponseStatus.RECEIVED_BY_BACKEND
                    )
                } else {
                    val errBody = response.body?.string().orEmpty()
                    if (response.code == 409 && errBody.contains("23505")) {
                        SyncResult.Acknowledged(
                            receivedAtIso = Instant.now().toString(),
                            responseStatus = ResponseStatus.RECEIVED_BY_BACKEND
                        )
                    } else {
                        SyncResult.Failed(
                            "Supabase rejected upload (HTTP ${response.code}): ${errBody.take(160).ifBlank { response.message }}"
                        )
                    }
                }
            }
        }.getOrElse { error ->
            SyncResult.Failed(error.message ?: "Network error while sending to Supabase.")
        }
    }

    override suspend fun fetchIncidentStatuses(incidentIds: List<String>): StatusFetchResult =
        withContext(Dispatchers.IO) {
            if (!isRemoteBackendConnected) {
                return@withContext StatusFetchResult.Skipped(
                    "Supabase credentials are not configured."
                )
            }
            val cleanIds = incidentIds
                .map { it.trim().replace(Regex("[^A-Za-z0-9_\\-]"), "") }
                .filter { it.isNotBlank() }
                .distinct()
            if (cleanIds.isEmpty()) {
                return@withContext StatusFetchResult.Success(emptyList())
            }

            val idFilter = if (cleanIds.size == 1) {
                "id=eq.${cleanIds.first()}"
            } else {
                "id=in.(${cleanIds.joinToString(",")})"
            }
            val url = "${normalizedUrl()}/rest/v1/incidents" +
                "?$idFilter" +
                "&select=id,overall_incident_status,estimated_severity,requested_resource_type,updated_at"
            val key = normalizedKey()

            val request = Request.Builder()
                .url(url)
                .get()
                .addHeader("apikey", key)
                .addHeader("Authorization", "Bearer $key")
                .addHeader("Accept", "application/json")
                .build()

            runCatching {
                httpClient.newCall(request).execute().use { response ->
                    val bodyStr = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        return@withContext StatusFetchResult.Failed(
                            "Supabase status fetch failed (HTTP ${response.code}): ${bodyStr.take(160).ifBlank { response.message }}"
                        )
                    }
                    val arr = JSONArray(bodyStr.ifBlank { "[]" })
                    val results = buildList {
                        for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                            add(
                                RemoteIncidentStatus(
                                    incidentId = id,
                                    overallStatus = obj.optString("overall_incident_status", "active"),
                                    estimatedSeverity = obj.optString("estimated_severity", ""),
                                    requestedResourceType = obj.optString("requested_resource_type", ""),
                                    updatedAtIso = obj.optString("updated_at", "")
                                )
                            )
                        }
                    }
                    StatusFetchResult.Success(results)
                }
            }.getOrElse { error ->
                StatusFetchResult.Failed(error.message ?: "Network error while checking Supabase status.")
            }
        }
}
