package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "users",
    indices = [Index(value = ["email"], unique = true)]
)
data class UserEntity(
    @PrimaryKey val userId: String,
    val fullName: String,
    val age: Int,
    val phone: String,
    val email: String,
    val passwordHash: String,
    val passwordSalt: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "emergency_contacts",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["userId"],
            childColumns = ["userId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["userId"])]
)
data class EmergencyContactEntity(
    @PrimaryKey val contactId: String,
    val userId: String,
    val name: String,
    val relationship: String,
    val phone: String,
    val isPrimary: Boolean = true
)

@Entity(
    tableName = "vehicles",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["userId"],
            childColumns = ["userId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["userId"])]
)
data class VehicleEntity(
    @PrimaryKey val vehicleId: String,
    val userId: String,
    val makeModel: String,
    val plateNumber: String,
    val color: String,
    val vehicleType: String
)

@Entity(
    tableName = "incidents",
    indices = [Index(value = ["userId"]), Index(value = ["detectedAtMs"])]
)
data class IncidentEntity(
    @PrimaryKey val incidentId: String,
    val userId: String,
    val detectedAtMs: Long,
    val queuedAtMs: Long?,
    val source: String,
    val isTestEvent: Boolean,
    val estimatedSeverity: String,
    val severityRationale: String,
    val ruleEvidenceRatio: Double,
    val triggeredConditionsSummary: String,
    val locationSummary: String,
    val sensorSummary: String,
    val vehicleSummary: String,
    val emergencyContactSummary: String,
    val deviceConnectivitySummary: String,
    val confirmationStatus: String,
    val userNotes: String,
    val hazardInfo: String,
    val syncStatus: String,
    val responseStatus: String,
    val fullPacketJson: String
)
