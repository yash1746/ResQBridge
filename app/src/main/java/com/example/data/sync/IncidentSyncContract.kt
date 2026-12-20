package com.example.data.sync

import com.example.data.local.IncidentEntity
import com.example.data.local.UserEntity
import com.example.domain.model.IncidentPacketDto
import com.example.domain.model.ResponseStatus
import com.example.domain.model.SyncStatus
import com.squareup.moshi.JsonClass
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

/**
 * Retrofit contract aligned with a future Python FastAPI + PostgreSQL backend.
 * Not invoked while ResQBridge operates in Local-Only mode.
 */
interface ResQFastApiService {
    @POST("api/v1/incidents")
    suspend fun submitIncident(@Body packet: IncidentPacketDto): Response<BackendAckDto>

    @GET("api/v1/incidents/{incidentId}/status")
    suspend fun getIncidentStatus(@Path("incidentId") incidentId: String): Response<BackendStatusDto>
}

@JsonClass(generateAdapter = true)
data class BackendAckDto(
    val incident_id: String,
    val received_at_iso: String,
    val response_status: String
)

@JsonClass(generateAdapter = true)
data class BackendStatusDto(
    val incident_id: String,
    val response_status: String,
    val updated_at_iso: String
)

data class RemoteIncidentStatus(
    val incidentId: String,
    val overallStatus: String,
    val estimatedSeverity: String,
    val requestedResourceType: String,
    val updatedAtIso: String
)

sealed interface StatusFetchResult {
    data class Success(val statuses: List<RemoteIncidentStatus>) : StatusFetchResult
    data class Skipped(val reason: String) : StatusFetchResult
    data class Failed(val reason: String) : StatusFetchResult
}

sealed interface SyncResult {
    data class QueuedLocally(val message: String) : SyncResult
    data class Acknowledged(val receivedAtIso: String, val responseStatus: ResponseStatus) : SyncResult
    data class Failed(val reason: String) : SyncResult
}

interface IncidentSyncGateway {
    val isRemoteBackendConnected: Boolean
    suspend fun submitOrQueue(packet: IncidentPacketDto): SyncResult
    suspend fun syncIncident(incident: IncidentEntity, user: UserEntity?): SyncResult
    suspend fun fetchIncidentStatuses(incidentIds: List<String>): StatusFetchResult =
        StatusFetchResult.Skipped("Remote status sync is not configured.")
    fun initialSyncStatus(): SyncStatus
}

/**
 * Honest local-only implementation: stores incident packets strictly in Room and never
 * claims backend acknowledgement or fabricates responder statuses.
 */
class LocalOnlySyncGateway : IncidentSyncGateway {
    override val isRemoteBackendConnected: Boolean = false

    override suspend fun submitOrQueue(packet: IncidentPacketDto): SyncResult {
        return SyncResult.QueuedLocally(
            "Stored locally on device. Pending sync when a backend is configured."
        )
    }

    override suspend fun syncIncident(incident: IncidentEntity, user: UserEntity?): SyncResult {
        return SyncResult.QueuedLocally(
            "Stored locally on device. Pending sync when a backend is configured."
        )
    }

    override fun initialSyncStatus(): SyncStatus = SyncStatus.LOCAL_ONLY_PENDING_SYNC
}
