package com.example

import com.example.data.local.IncidentEntity
import com.example.data.local.UserEntity
import com.example.data.sync.SupabaseIncidentMapper
import com.example.data.sync.SupabaseIncidentSyncGateway
import com.example.data.sync.SyncResult
import com.example.domain.model.ResponseStatus
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SupabaseSyncTest {

    private fun sampleIncident(
        id: String = "INC-TEST-001",
        confirmationStatus: String = "NEEDS_HELP",
        source: String = "AUTO_RULE_ENGINE"
    ): IncidentEntity {
        val packet = JSONObject().apply {
            put("detected_at_iso", "2026-12-20T12:00:00Z")
            put("location", JSONObject().apply {
                put("status", "AVAILABLE")
                put("latitude", 20.2961)
                put("longitude", 85.8245)
            })
            put("sensor_readings", JSONObject().apply {
                put("reliable_stream_count", 3)
                put("peak_accel_g", 6.4)
            })
            put("vehicle", JSONObject().apply {
                put("make_model", "Honda City")
                put("plate_number", "OD02AB1234")
            })
            put("emergency_contact", JSONObject().apply {
                put("name", "Asha")
                put("phone", "+919999999999")
            })
        }
        return IncidentEntity(
            incidentId = id,
            userId = "firebase-uid-123",
            detectedAtMs = 1797768000000L,
            queuedAtMs = 1797768005000L,
            source = source,
            confirmationStatus = confirmationStatus,
            estimatedSeverity = "HIGH",
            severityRationale = "High impact peak detected.",
            ruleEvidenceRatio = 1.0,
            triggeredConditionsSummary = "High-G impact + gyroscope rotation",
            locationSummary = "20.2961, 85.8245",
            sensorSummary = "6.4g peak",
            vehicleSummary = "Honda City (OD02AB1234)",
            emergencyContactSummary = "Asha (+919999999999)",
            deviceConnectivitySummary = "Online",
            userNotes = "Front bumper hit",
            hazardInfo = "Smoke, Traffic",
            syncStatus = "LOCAL_ONLY_PENDING_SYNC",
            responseStatus = "QUEUED_LOCAL",
            isTestEvent = false,
            fullPacketJson = packet.toString()
        )
    }

    private fun sampleUser(): UserEntity = UserEntity(
        userId = "firebase-uid-123",
        fullName = "Rohan Das",
        age = 28,
        email = "rohan@example.com",
        phone = "+918888888888",
        passwordHash = "firebase_managed",
        passwordSalt = "firebase_managed",
        createdAtMs = 1797767000000L
    )

    @Test
    fun mapper_emitsAll18RequiredColumnsWithExactTypes() {
        val incident = sampleIncident()
        val user = sampleUser()
        val row = SupabaseIncidentMapper.buildIncidentRowJson(
            incident = incident,
            user = user,
            nowIso = "2026-12-20T12:00:05Z"
        )

        val expectedKeys = setOf(
            "id",
            "reported_by_user_id",
            "detected_at",
            "location",
            "estimated_severity",
            "severity_confidence",
            "detection_source",
            "description",
            "occupants_count",
            "occupant_confirmation_status",
            "affected_people_count",
            "hazards",
            "sensor_data",
            "vehicle_info",
            "requested_resource_type",
            "overall_incident_status",
            "created_at",
            "updated_at"
        )
        assertEquals(expectedKeys, row.keys().asSequence().toSet())
        assertEquals("INC-TEST-001", row.getString("id"))
        assertTrue(row.isNull("reported_by_user_id"))
        assertEquals("2026-12-20T12:00:00Z", row.getString("detected_at"))
        assertEquals("high", row.getString("estimated_severity"))
        assertEquals("estimated", row.getString("severity_confidence"))
        assertEquals("smartphone_app", row.getString("detection_source"))
        assertEquals("confirmed", row.getString("occupant_confirmation_status"))
        assertEquals("fire_rescue", row.getString("requested_resource_type"))
        assertEquals("active", row.getString("overall_incident_status"))
        assertEquals("2026-12-20T12:00:05Z", row.getString("created_at"))
        assertEquals("2026-12-20T12:00:05Z", row.getString("updated_at"))

        assertEquals(20.2961, row.getJSONObject("location").getDouble("latitude"), 0.0001)
        assertEquals("Rohan Das", row.getJSONObject("description").getString("reported_by_name"))
        assertEquals("firebase-uid-123", row.getJSONObject("description").getString("reported_by_firebase_uid"))
        assertEquals("AUTO_RULE_ENGINE", row.getJSONObject("description").getString("detection_source_detail"))
        assertEquals("NEEDS_HELP", row.getJSONObject("description").getString("occupant_confirmation_detail"))
        assertTrue(row.getJSONObject("occupants_count").isNull("value"))
        assertEquals("UNKNOWN", row.getJSONObject("occupants_count").getString("status"))
        assertTrue(row.getJSONObject("affected_people_count").isNull("value"))
        assertEquals("UNKNOWN", row.getJSONObject("affected_people_count").getString("status"))
        assertEquals(2, row.getJSONObject("hazards").getJSONArray("items").length())

        val safeRow = SupabaseIncidentMapper.buildIncidentRowJson(
            incident = sampleIncident(confirmationStatus = "SAFE"),
            user = user
        )
        assertEquals("cancelled", safeRow.getString("overall_incident_status"))

        val timeoutRow = SupabaseIncidentMapper.buildIncidentRowJson(
            incident = sampleIncident(confirmationStatus = "TIMEOUT_NO_RESPONSE").copy(hazardInfo = "Unknown"),
            user = user
        )
        assertEquals("not_yet_received", timeoutRow.getString("occupant_confirmation_status"))
        assertEquals("ambulance", timeoutRow.getString("requested_resource_type"))
        assertEquals("active", timeoutRow.getString("overall_incident_status"))
    }

    @Test
    fun gateway_rejectsPlaceholderDefaultsAndAcceptsRealHttpsConfig() {
        val placeholder = SupabaseIncidentSyncGateway(
            supabaseUrlProvider = { "SUPABASE_URL_DEFAULT_VALUE" },
            supabaseAnonKeyProvider = { "SUPABASE_ANON_KEY_DEFAULT_VALUE" }
        )
        assertFalse(placeholder.isRemoteBackendConnected)

        val configured = SupabaseIncidentSyncGateway(
            supabaseUrlProvider = { "https://example-project.supabase.co/" },
            supabaseAnonKeyProvider = { "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.test" }
        )
        assertTrue(configured.isRemoteBackendConnected)
    }

    @Test
    fun gateway_returnsAcknowledgedOn201AndSendsUpsertHeaders() = runBlocking {
        var capturedUrl = ""
        var capturedApiKey = ""
        var capturedPrefer = ""
        var capturedBody = ""

        val mockClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                capturedUrl = req.url.toString()
                capturedApiKey = req.header("apikey").orEmpty()
                capturedPrefer = req.header("Prefer").orEmpty()
                val buffer = okio.Buffer()
                req.body?.writeTo(buffer)
                capturedBody = buffer.readUtf8()
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(201)
                    .message("Created")
                    .body("".toResponseBody("application/json".toMediaType()))
                    .build()
            })
            .build()

        val gateway = SupabaseIncidentSyncGateway(
            supabaseUrlProvider = { "https://example-project.supabase.co" },
            supabaseAnonKeyProvider = { "test-anon-key-123" },
            httpClient = mockClient
        )

        val result = gateway.syncIncident(sampleIncident(), sampleUser())
        assertTrue(result is SyncResult.Acknowledged)
        assertEquals(
            ResponseStatus.RECEIVED_BY_BACKEND,
            (result as SyncResult.Acknowledged).responseStatus
        )
        assertEquals("https://example-project.supabase.co/rest/v1/incidents", capturedUrl)
        assertEquals("test-anon-key-123", capturedApiKey)
        assertEquals("return=minimal", capturedPrefer)
        assertEquals("INC-TEST-001", JSONObject(capturedBody).getString("id"))
    }

    @Test
    fun gateway_treatsDuplicateKey409AsAcknowledged() = runBlocking {
        val mockClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(409)
                    .message("Conflict")
                    .body("""{"code":"23505","message":"duplicate key value violates unique constraint"}""".toResponseBody("application/json".toMediaType()))
                    .build()
            })
            .build()

        val gateway = SupabaseIncidentSyncGateway(
            supabaseUrlProvider = { "https://example-project.supabase.co" },
            supabaseAnonKeyProvider = { "test-anon-key-123" },
            httpClient = mockClient
        )

        val result = gateway.syncIncident(sampleIncident(), sampleUser())
        assertTrue(result is SyncResult.Acknowledged)
    }

    @Test
    fun gateway_returnsFailedWithStatusOn401() = runBlocking {
        val mockClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(401)
                    .message("Unauthorized")
                    .body("""{"message":"new row violates row-level security policy"}""".toResponseBody("application/json".toMediaType()))
                    .build()
            })
            .build()

        val gateway = SupabaseIncidentSyncGateway(
            supabaseUrlProvider = { "https://example-project.supabase.co" },
            supabaseAnonKeyProvider = { "bad-key" },
            httpClient = mockClient
        )

        val result = gateway.syncIncident(sampleIncident(), sampleUser())
        assertTrue(result is SyncResult.Failed)
        val msg = (result as SyncResult.Failed).reason
        assertTrue(msg.contains("401"))
        assertTrue(msg.contains("row-level security"))
    }

    @Test
    fun gateway_fetchesAndParsesPortalStatuses() = runBlocking {
        var capturedMethod = ""
        var capturedUrl = ""

        val mockClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                capturedMethod = req.method
                capturedUrl = req.url.toString()
                val json = """
                    [
                      {
                        "id": "INC-TEST-001",
                        "overall_incident_status": "resolved",
                        "estimated_severity": "moderate",
                        "requested_resource_type": "ambulance",
                        "updated_at": "2026-12-20T12:15:00Z"
                      }
                    ]
                """.trimIndent()
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(json.toResponseBody("application/json".toMediaType()))
                    .build()
            })
            .build()

        val gateway = SupabaseIncidentSyncGateway(
            supabaseUrlProvider = { "https://example-project.supabase.co" },
            supabaseAnonKeyProvider = { "test-anon-key-123" },
            httpClient = mockClient
        )

        val result = gateway.fetchIncidentStatuses(listOf("INC-TEST-001"))
        assertTrue(result is com.example.data.sync.StatusFetchResult.Success)
        assertEquals("GET", capturedMethod)
        assertTrue(capturedUrl.contains("/rest/v1/incidents?"))
        assertTrue(capturedUrl.contains("select=id,overall_incident_status,estimated_severity,requested_resource_type,updated_at"))
        val item = (result as com.example.data.sync.StatusFetchResult.Success).statuses.single()
        assertEquals("INC-TEST-001", item.incidentId)
        assertEquals("resolved", item.overallStatus)
        assertEquals("moderate", item.estimatedSeverity)
    }
}
