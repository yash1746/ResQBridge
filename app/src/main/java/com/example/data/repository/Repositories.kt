package com.example.data.repository

import android.content.Context
import com.example.data.local.EmergencyContactDao
import com.example.data.local.EmergencyContactEntity
import com.example.data.local.IncidentDao
import com.example.data.local.IncidentEntity
import com.example.data.local.PasswordHasher
import com.example.data.local.UserDao
import com.example.data.local.UserEntity
import com.example.data.local.UserPreferences
import com.example.data.local.VehicleDao
import com.example.data.local.VehicleEntity
import com.example.data.sync.IncidentSyncGateway
import com.example.data.sync.RemoteIncidentStatus
import com.example.data.sync.StatusFetchResult
import com.example.data.sync.SyncResult
import com.example.domain.detection.IncidentPacketBuilder
import com.example.domain.model.ConfirmationStatus
import com.example.domain.model.DetectionEvaluation
import com.example.domain.model.DetectionSource
import com.example.domain.model.PreprocessedReading
import com.example.domain.model.ResponseStatus
import com.example.domain.model.SeverityEstimate
import com.example.domain.model.SeverityLevel
import com.example.domain.model.SyncStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID

sealed interface GoogleSignInOutcome {
    data class ExistingUser(val user: UserEntity) : GoogleSignInOutcome
    data class NeedsProfileCompletion(
        val email: String,
        val suggestedName: String,
        val providerUid: String,
        val existingUserId: String? = null
    ) : GoogleSignInOutcome
    data class Error(val message: String) : GoogleSignInOutcome
}

sealed interface AuthResult {
    data class Success(val user: UserEntity) : AuthResult
    data class Error(val message: String) : AuthResult
}

class AuthRepository(
    private val userDao: UserDao,
    private val contactDao: EmergencyContactDao,
    private val vehicleDao: VehicleDao,
    private val preferences: UserPreferences
) {
    companion object {
        const val GOOGLE_AUTH_NO_PASSWORD = "__GOOGLE_AUTH_NO_PASSWORD__"
    }

    val activeUserId: Flow<String?> = preferences.activeUserId

    fun observeUser(userId: String): Flow<UserEntity?> = userDao.observeById(userId)

    fun observeContacts(userId: String): Flow<List<EmergencyContactEntity>> =
        contactDao.observeForUser(userId)

    fun observeVehicle(userId: String): Flow<VehicleEntity?> =
        vehicleDao.observeForUser(userId)

    suspend fun register(
        fullName: String,
        age: Int,
        phone: String,
        email: String,
        password: String,
        contactName: String,
        contactRelation: String,
        contactPhone: String,
        vehicleMakeModel: String,
        vehiclePlate: String,
        vehicleColor: String,
        vehicleType: String
    ): AuthResult = withContext(Dispatchers.IO) {
        val normalizedEmail = email.trim().lowercase(Locale.US)
        if (fullName.isBlank() || normalizedEmail.isBlank() || password.length < 6) {
            return@withContext AuthResult.Error("Please enter your name, valid email, and a password of at least 6 characters.")
        }
        if (age !in 13..120) {
            return@withContext AuthResult.Error("Please enter a valid age between 13 and 120.")
        }
        if (phone.trim().length < 7) {
            return@withContext AuthResult.Error("Please enter a valid phone number.")
        }
        val existing = userDao.getByEmail(normalizedEmail)
        if (existing != null) {
            return@withContext AuthResult.Error("An account with this email already exists on this device.")
        }

        val userId = "USR-${UUID.randomUUID().toString().take(8).uppercase(Locale.US)}"
        val salt = PasswordHasher.generateSalt()
        val hash = PasswordHasher.hashPassword(password, salt)

        val user = UserEntity(
            userId = userId,
            fullName = fullName.trim(),
            age = age,
            phone = phone.trim(),
            email = normalizedEmail,
            passwordHash = hash,
            passwordSalt = salt
        )
        userDao.insert(user)

        saveOptionalContactAndVehicle(
            userId = userId,
            contactName = contactName,
            contactRelation = contactRelation,
            contactPhone = contactPhone,
            vehicleMakeModel = vehicleMakeModel,
            vehiclePlate = vehiclePlate,
            vehicleColor = vehicleColor,
            vehicleType = vehicleType
        )

        preferences.setActiveUserId(userId)
        AuthResult.Success(user)
    }

    suspend fun login(email: String, password: String): AuthResult = withContext(Dispatchers.IO) {
        val normalizedEmail = email.trim().lowercase(Locale.US)
        if (normalizedEmail.isBlank() || password.isBlank()) {
            return@withContext AuthResult.Error("Enter both email and password.")
        }
        val user = userDao.getByEmail(normalizedEmail)
            ?: return@withContext AuthResult.Error("No local account found for this email.")

        if (user.passwordHash == GOOGLE_AUTH_NO_PASSWORD) {
            return@withContext AuthResult.Error(
                "This account uses Google Sign-In. Please tap Continue with Google."
            )
        }

        if (!PasswordHasher.verify(password, user.passwordSalt, user.passwordHash)) {
            return@withContext AuthResult.Error("Incorrect password. Please try again.")
        }

        preferences.setActiveUserId(user.userId)
        AuthResult.Success(user)
    }

    /**
     * Checks whether a Firebase-authenticated Google user already has a complete profile
     * for this exact Firebase UID. If Firebase reports isNewUser == true (for example after
     * deleting and recreating the account in Firebase Console) or no profile matches the
     * current UID, any stale local profile row for that email is removed and the user is
     * prompted to enter their details again. Event/incident history stays untouched.
     */
    suspend fun evaluateGoogleUser(
        email: String,
        fullName: String,
        providerUid: String,
        isNewUser: Boolean = false
    ): GoogleSignInOutcome = withContext(Dispatchers.IO) {
        val normalizedEmail = email.trim().lowercase(Locale.US)
        if (normalizedEmail.isBlank()) {
            return@withContext GoogleSignInOutcome.Error("Google account did not provide a valid email address.")
        }
        val cleanUid = providerUid.trim()
        val expectedUserId = if (cleanUid.isNotBlank()) {
            "USR-G-${cleanUid.take(24)}"
        } else {
            return@withContext GoogleSignInOutcome.NeedsProfileCompletion(
                email = normalizedEmail,
                suggestedName = fullName.trim().ifBlank { normalizedEmail.substringBefore('@') },
                providerUid = "",
                existingUserId = null
            )
        }
        val suggestedName = fullName.trim().ifBlank { normalizedEmail.substringBefore('@') }

        if (isNewUser) {
            userDao.deleteStaleByEmail(normalizedEmail, expectedUserId)
            userDao.getById(expectedUserId)?.let { userDao.delete(it) }
            return@withContext GoogleSignInOutcome.NeedsProfileCompletion(
                email = normalizedEmail,
                suggestedName = suggestedName,
                providerUid = cleanUid,
                existingUserId = null
            )
        }

        val existingByUid = userDao.getById(expectedUserId)
        if (existingByUid != null) {
            val isComplete = existingByUid.fullName.isNotBlank() &&
                existingByUid.age in 13..120 &&
                existingByUid.phone.trim().length >= 7
            return@withContext if (isComplete) {
                preferences.setActiveUserId(existingByUid.userId)
                GoogleSignInOutcome.ExistingUser(existingByUid)
            } else {
                GoogleSignInOutcome.NeedsProfileCompletion(
                    email = normalizedEmail,
                    suggestedName = existingByUid.fullName.ifBlank { suggestedName },
                    providerUid = cleanUid,
                    existingUserId = existingByUid.userId
                )
            }
        }

        // Different Firebase UID with same email => previous Firebase account was deleted
        userDao.deleteStaleByEmail(normalizedEmail, expectedUserId)
        GoogleSignInOutcome.NeedsProfileCompletion(
            email = normalizedEmail,
            suggestedName = suggestedName,
            providerUid = cleanUid,
            existingUserId = null
        )
    }

    suspend fun completeGoogleProfile(
        email: String,
        providerUid: String,
        existingUserId: String?,
        fullName: String,
        age: Int,
        phone: String,
        contactName: String,
        contactRelation: String,
        contactPhone: String,
        vehicleMakeModel: String,
        vehiclePlate: String,
        vehicleColor: String,
        vehicleType: String
    ): AuthResult = withContext(Dispatchers.IO) {
        val normalizedEmail = email.trim().lowercase(Locale.US)
        if (normalizedEmail.isBlank()) {
            return@withContext AuthResult.Error("Google email address is missing.")
        }
        if (fullName.isBlank()) {
            return@withContext AuthResult.Error("Please enter your full name.")
        }
        if (age !in 13..120) {
            return@withContext AuthResult.Error("Please enter a valid age between 13 and 120.")
        }
        if (phone.trim().length < 7) {
            return@withContext AuthResult.Error("Please enter a valid phone number.")
        }

        val cleanUid = providerUid.trim()
        val resolvedNewId = if (cleanUid.isNotBlank()) {
            "USR-G-${cleanUid.take(24)}"
        } else {
            "USR-G-${UUID.randomUUID().toString().take(8).uppercase(Locale.US)}"
        }

        val existing = existingUserId?.let { userDao.getById(it) }
        val user = if (existing != null) {
            existing.copy(
                fullName = fullName.trim(),
                age = age,
                phone = phone.trim()
            ).also { userDao.update(it) }
        } else {
            userDao.deleteStaleByEmail(normalizedEmail, resolvedNewId)
            userDao.getById(resolvedNewId)?.let { userDao.delete(it) }
            UserEntity(
                userId = resolvedNewId,
                fullName = fullName.trim(),
                age = age,
                phone = phone.trim(),
                email = normalizedEmail,
                passwordHash = GOOGLE_AUTH_NO_PASSWORD,
                passwordSalt = GOOGLE_AUTH_NO_PASSWORD
            ).also { userDao.insert(it) }
        }

        saveOptionalContactAndVehicle(
            userId = user.userId,
            contactName = contactName,
            contactRelation = contactRelation,
            contactPhone = contactPhone,
            vehicleMakeModel = vehicleMakeModel,
            vehiclePlate = vehiclePlate,
            vehicleColor = vehicleColor,
            vehicleType = vehicleType
        )

        preferences.setActiveUserId(user.userId)
        AuthResult.Success(user)
    }

    suspend fun signInWithGoogle(
        email: String,
        fullName: String,
        providerUid: String
    ): AuthResult = withContext(Dispatchers.IO) {
        val normalizedEmail = email.trim().lowercase(Locale.US)
        if (normalizedEmail.isBlank()) {
            return@withContext AuthResult.Error("Google account did not provide a valid email address.")
        }
        val cleanName = fullName.trim().ifBlank { normalizedEmail.substringBefore('@') }

        val existing = userDao.getByEmail(normalizedEmail)
        if (existing != null) {
            val resolved = if (existing.fullName.isBlank()) {
                existing.copy(fullName = cleanName).also { userDao.update(it) }
            } else {
                existing
            }
            preferences.setActiveUserId(resolved.userId)
            return@withContext AuthResult.Success(resolved)
        }

        val cleanUid = providerUid.trim()
        val userId = if (cleanUid.isNotBlank()) {
            "USR-G-${cleanUid.take(24)}"
        } else {
            "USR-G-${UUID.randomUUID().toString().take(8).uppercase(Locale.US)}"
        }

        val newUser = UserEntity(
            userId = userId,
            fullName = cleanName,
            age = 0,
            phone = "",
            email = normalizedEmail,
            passwordHash = GOOGLE_AUTH_NO_PASSWORD,
            passwordSalt = GOOGLE_AUTH_NO_PASSWORD
        )
        userDao.insert(newUser)
        preferences.setActiveUserId(newUser.userId)
        AuthResult.Success(newUser)
    }

    private suspend fun saveOptionalContactAndVehicle(
        userId: String,
        contactName: String,
        contactRelation: String,
        contactPhone: String,
        vehicleMakeModel: String,
        vehiclePlate: String,
        vehicleColor: String,
        vehicleType: String
    ) {
        if (contactName.isNotBlank() && contactPhone.isNotBlank()) {
            contactDao.upsert(
                EmergencyContactEntity(
                    contactId = "CNT-${UUID.randomUUID().toString().take(8).uppercase(Locale.US)}",
                    userId = userId,
                    name = contactName.trim(),
                    relationship = contactRelation.trim().ifBlank { "Emergency Contact" },
                    phone = contactPhone.trim(),
                    isPrimary = true
                )
            )
        }
        if (vehicleMakeModel.isNotBlank() || vehiclePlate.isNotBlank()) {
            vehicleDao.upsert(
                VehicleEntity(
                    vehicleId = "VEH-${UUID.randomUUID().toString().take(8).uppercase(Locale.US)}",
                    userId = userId,
                    makeModel = vehicleMakeModel.trim().ifBlank { "Unspecified Vehicle" },
                    plateNumber = vehiclePlate.trim().uppercase(Locale.US),
                    color = vehicleColor.trim(),
                    vehicleType = vehicleType.trim().ifBlank { "Car" }
                )
            )
        }
    }

    suspend fun logout() {
        preferences.setActiveUserId(null)
    }

    suspend fun updateProfile(user: UserEntity, fullName: String, age: Int, phone: String) =
        withContext(Dispatchers.IO) {
            userDao.update(
                user.copy(
                    fullName = fullName.trim(),
                    age = if (age <= 0) 0 else age.coerceIn(13, 120),
                    phone = phone.trim()
                )
            )
        }

    suspend fun saveEmergencyContact(
        userId: String,
        existingId: String?,
        name: String,
        relationship: String,
        phone: String,
        isPrimary: Boolean
    ) = withContext(Dispatchers.IO) {
        if (isPrimary) {
            contactDao.clearPrimary(userId)
        }
        contactDao.upsert(
            EmergencyContactEntity(
                contactId = existingId ?: "CNT-${UUID.randomUUID().toString().take(8).uppercase(Locale.US)}",
                userId = userId,
                name = name.trim(),
                relationship = relationship.trim().ifBlank { "Emergency Contact" },
                phone = phone.trim(),
                isPrimary = isPrimary
            )
        )
    }

    suspend fun deleteEmergencyContact(contact: EmergencyContactEntity) =
        withContext(Dispatchers.IO) {
            contactDao.delete(contact)
        }

    suspend fun saveVehicle(
        userId: String,
        existingId: String?,
        makeModel: String,
        plateNumber: String,
        color: String,
        vehicleType: String
    ) = withContext(Dispatchers.IO) {
        vehicleDao.upsert(
            VehicleEntity(
                vehicleId = existingId ?: "VEH-${UUID.randomUUID().toString().take(8).uppercase(Locale.US)}",
                userId = userId,
                makeModel = makeModel.trim(),
                plateNumber = plateNumber.trim().uppercase(Locale.US),
                color = color.trim(),
                vehicleType = vehicleType.trim().ifBlank { "Car" }
            )
        )
    }
}

class IncidentRepository(
    private val context: Context,
    private val incidentDao: IncidentDao,
    private val vehicleDao: VehicleDao,
    private val contactDao: EmergencyContactDao,
    private val preferences: UserPreferences,
    private val syncGateway: IncidentSyncGateway,
    private val userDao: UserDao? = null
) {
    val isRemoteSyncConfigured: Boolean
        get() = syncGateway.isRemoteBackendConnected

    fun observeForUser(userId: String): Flow<List<IncidentEntity>> =
        incidentDao.observeForUser(userId)

    fun observeLatestForUser(userId: String): Flow<IncidentEntity?> =
        incidentDao.observeLatestForUser(userId)

    fun observeById(incidentId: String): Flow<IncidentEntity?> =
        incidentDao.observeById(incidentId)

    fun observePendingSyncCount(userId: String): Flow<Int> =
        incidentDao.observePendingSyncCount(userId)

    suspend fun recordAutoDetectedIncident(
        eventId: String,
        detectedAtMs: Long,
        reading: PreprocessedReading,
        evaluation: DetectionEvaluation,
        severity: SeverityEstimate,
        confirmationStatus: ConfirmationStatus,
        userNotes: String,
        hazardInfo: String,
        isTestEvent: Boolean = false
    ): IncidentEntity? = withContext(Dispatchers.IO) {
        val userId = preferences.activeUserId.firstOrNull() ?: return@withContext null
        val user = userDao?.getById(userId)
        val vehicle = vehicleDao.getForUser(userId)
        val contact = contactDao.getPrimaryForUser(userId)

        val syncStatus = if (confirmationStatus == ConfirmationStatus.SAFE) {
            SyncStatus.SAFE_LOCAL_RECORD
        } else {
            syncGateway.initialSyncStatus()
        }
        val responseStatus = if (confirmationStatus == ConfirmationStatus.SAFE) {
            ResponseStatus.DISMISSED_SAFE
        } else {
            ResponseStatus.QUEUED_LOCAL
        }

        val entity = IncidentPacketBuilder.buildIncidentEntity(
            context = context,
            incidentId = eventId,
            userId = userId,
            detectedAtMs = detectedAtMs,
            source = DetectionSource.AUTO_RULE_ENGINE,
            reading = reading,
            evaluation = evaluation,
            severity = severity,
            confirmationStatus = confirmationStatus,
            userNotes = userNotes,
            hazardInfo = hazardInfo,
            vehicle = vehicle,
            emergencyContact = contact,
            syncStatus = syncStatus,
            responseStatus = responseStatus,
            isTestEvent = isTestEvent
        )
        incidentDao.insertIfAbsent(entity)

        // Automatically upload non-dismissed incidents to Supabase; safe dismissals stay local.
        if (confirmationStatus != ConfirmationStatus.SAFE) {
            val (updated, _) = attemptRemoteSync(entity, user)
            updated
        } else {
            entity
        }
    }

    suspend fun triggerManualSos(
        reading: PreprocessedReading,
        userNotes: String,
        hazardInfo: String
    ): IncidentEntity? = withContext(Dispatchers.IO) {
        val userId = preferences.activeUserId.firstOrNull() ?: return@withContext null
        val user = userDao?.getById(userId)
        val vehicle = vehicleDao.getForUser(userId)
        val contact = contactDao.getPrimaryForUser(userId)
        val incidentId = "SOS-${UUID.randomUUID().toString().take(8).uppercase(Locale.US)}"
        val now = System.currentTimeMillis()

        val manualSeverity = SeverityEstimate(
            level = SeverityLevel.UNKNOWN,
            rationale = "Manual SOS triggered by occupant. Potential crash severity is marked Unknown until assessed.",
            contributingConditions = listOf("Occupant pressed Manual SOS"),
            reliableDataSufficient = false
        )

        val entity = IncidentPacketBuilder.buildIncidentEntity(
            context = context,
            incidentId = incidentId,
            userId = userId,
            detectedAtMs = now,
            source = DetectionSource.MANUAL_SOS,
            reading = reading,
            evaluation = null,
            severity = manualSeverity,
            confirmationStatus = ConfirmationStatus.MANUAL_BYPASS,
            userNotes = userNotes,
            hazardInfo = hazardInfo,
            vehicle = vehicle,
            emergencyContact = contact,
            syncStatus = syncGateway.initialSyncStatus(),
            responseStatus = ResponseStatus.QUEUED_LOCAL
        )
        incidentDao.insertIfAbsent(entity)
        val (updated, _) = attemptRemoteSync(entity, user)
        updated
    }

    suspend fun retrySyncIncident(incidentId: String): SyncResult = withContext(Dispatchers.IO) {
        val entity = incidentDao.getById(incidentId)
            ?: return@withContext SyncResult.Failed("Incident record not found.")
        val user = userDao?.getById(entity.userId)
        val (_, result) = attemptRemoteSync(entity, user)
        result
    }

    suspend fun syncAllPendingIncidents(): Triple<Int, Int, String?> = withContext(Dispatchers.IO) {
        val userId = preferences.activeUserId.firstOrNull() ?: return@withContext Triple(0, 0, null)
        val user = userDao?.getById(userId)
        val pending = incidentDao.observeForUser(userId).firstOrNull()
            .orEmpty()
            .filter { it.syncStatus == SyncStatus.LOCAL_ONLY_PENDING_SYNC.name }
        var synced = 0
        var failed = 0
        var firstError: String? = null
        for (entity in pending) {
            val (_, result) = attemptRemoteSync(entity, user)
            when (result) {
                is SyncResult.Acknowledged -> synced++
                is SyncResult.QueuedLocally -> {
                    failed++
                    if (firstError == null) firstError = result.message
                }
                is SyncResult.Failed -> {
                    failed++
                    if (firstError == null) firstError = result.reason
                }
            }
        }
        Triple(synced, failed, firstError)
    }

    private suspend fun attemptRemoteSync(
        entity: IncidentEntity,
        user: UserEntity?
    ): Pair<IncidentEntity, SyncResult> {
        val result = syncGateway.syncIncident(entity, user)
        return when (result) {
            is SyncResult.Acknowledged -> {
                val updated = entity.copy(
                    syncStatus = SyncStatus.SYNCED_BACKEND_ACK.name,
                    responseStatus = result.responseStatus.name
                )
                incidentDao.update(updated)
                updated to result
            }
            is SyncResult.QueuedLocally, is SyncResult.Failed -> entity to result
        }
    }

    suspend fun refreshIncidentStatusFromPortal(incidentId: String): StatusFetchResult =
        withContext(Dispatchers.IO) {
            val existing = incidentDao.getById(incidentId)
                ?: return@withContext StatusFetchResult.Skipped("Incident not found.")
            if (existing.syncStatus != SyncStatus.SYNCED_BACKEND_ACK.name) {
                return@withContext StatusFetchResult.Skipped("Sync this incident to the portal first.")
            }
            when (val result = syncGateway.fetchIncidentStatuses(listOf(incidentId))) {
                is StatusFetchResult.Success -> {
                    result.statuses.firstOrNull { it.incidentId == incidentId }?.let { remote ->
                        applyRemoteStatus(existing, remote)
                    }
                    result
                }
                is StatusFetchResult.Skipped, is StatusFetchResult.Failed -> result
            }
        }

    suspend fun refreshAllSyncedIncidents(): StatusFetchResult = withContext(Dispatchers.IO) {
        val userId = preferences.activeUserId.firstOrNull()
            ?: return@withContext StatusFetchResult.Skipped("No active user.")
        val synced = incidentDao.observeForUser(userId).firstOrNull()
            .orEmpty()
            .filter { it.syncStatus == SyncStatus.SYNCED_BACKEND_ACK.name }
        if (synced.isEmpty()) {
            return@withContext StatusFetchResult.Success(emptyList())
        }
        when (val result = syncGateway.fetchIncidentStatuses(synced.map { it.incidentId })) {
            is StatusFetchResult.Success -> {
                val byId = synced.associateBy { it.incidentId }
                for (remote in result.statuses) {
                    val local = byId[remote.incidentId] ?: continue
                    applyRemoteStatus(local, remote)
                }
                result
            }
            is StatusFetchResult.Skipped, is StatusFetchResult.Failed -> result
        }
    }

    private suspend fun applyRemoteStatus(
        local: IncidentEntity,
        remote: RemoteIncidentStatus
    ) {
        val mappedResponseStatus = when (remote.overallStatus.lowercase(Locale.US)) {
            "resolved" -> ResponseStatus.RESOLVED.name
            "cancelled" -> ResponseStatus.DISMISSED_SAFE.name
            "active" -> ResponseStatus.RECEIVED_BY_BACKEND.name
            else -> local.responseStatus
        }
        val mappedSeverity = when (remote.estimatedSeverity.lowercase(Locale.US)) {
            "critical" -> SeverityLevel.CRITICAL.name
            "high" -> SeverityLevel.HIGH.name
            "moderate" -> SeverityLevel.MODERATE.name
            "low" -> SeverityLevel.LOW.name
            "unknown" -> SeverityLevel.UNKNOWN.name
            else -> local.estimatedSeverity
        }
        if (mappedResponseStatus != local.responseStatus || mappedSeverity != local.estimatedSeverity) {
            incidentDao.update(
                local.copy(
                    responseStatus = mappedResponseStatus,
                    estimatedSeverity = mappedSeverity
                )
            )
        }
    }

    suspend fun deleteIncident(incidentId: String) = withContext(Dispatchers.IO) {
        val userId = preferences.activeUserId.firstOrNull() ?: return@withContext
        incidentDao.deleteById(incidentId, userId)
    }

    suspend fun deleteAllIncidents() = withContext(Dispatchers.IO) {
        val userId = preferences.activeUserId.firstOrNull() ?: return@withContext
        incidentDao.deleteAllForUser(userId)
    }
}
