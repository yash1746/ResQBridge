package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {
    @Query("SELECT * FROM users WHERE email = :email LIMIT 1")
    suspend fun getByEmail(email: String): UserEntity?

    @Query("SELECT * FROM users WHERE userId = :userId LIMIT 1")
    fun observeById(userId: String): Flow<UserEntity?>

    @Query("SELECT * FROM users WHERE userId = :userId LIMIT 1")
    suspend fun getById(userId: String): UserEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(user: UserEntity)

    @Update
    suspend fun update(user: UserEntity)

    @Query("DELETE FROM users WHERE email = :email AND userId != :keepUserId")
    suspend fun deleteStaleByEmail(email: String, keepUserId: String)

    @Delete
    suspend fun delete(user: UserEntity)
}

@Dao
interface EmergencyContactDao {
    @Query("SELECT * FROM emergency_contacts WHERE userId = :userId ORDER BY isPrimary DESC, name ASC")
    fun observeForUser(userId: String): Flow<List<EmergencyContactEntity>>

    @Query("SELECT * FROM emergency_contacts WHERE userId = :userId ORDER BY isPrimary DESC LIMIT 1")
    suspend fun getPrimaryForUser(userId: String): EmergencyContactEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(contact: EmergencyContactEntity)

    @Delete
    suspend fun delete(contact: EmergencyContactEntity)

    @Query("UPDATE emergency_contacts SET isPrimary = 0 WHERE userId = :userId")
    suspend fun clearPrimary(userId: String)
}

@Dao
interface VehicleDao {
    @Query("SELECT * FROM vehicles WHERE userId = :userId LIMIT 1")
    fun observeForUser(userId: String): Flow<VehicleEntity?>

    @Query("SELECT * FROM vehicles WHERE userId = :userId LIMIT 1")
    suspend fun getForUser(userId: String): VehicleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(vehicle: VehicleEntity)
}

@Dao
interface IncidentDao {
    @Query("SELECT * FROM incidents WHERE userId = :userId ORDER BY detectedAtMs DESC")
    fun observeForUser(userId: String): Flow<List<IncidentEntity>>

    @Query("SELECT * FROM incidents WHERE userId = :userId ORDER BY detectedAtMs DESC LIMIT 1")
    fun observeLatestForUser(userId: String): Flow<IncidentEntity?>

    @Query("SELECT * FROM incidents WHERE incidentId = :incidentId LIMIT 1")
    fun observeById(incidentId: String): Flow<IncidentEntity?>

    @Query("SELECT * FROM incidents WHERE incidentId = :incidentId LIMIT 1")
    suspend fun getById(incidentId: String): IncidentEntity?

    @Query("SELECT COUNT(*) FROM incidents WHERE userId = :userId AND syncStatus = 'LOCAL_ONLY_PENDING_SYNC'")
    fun observePendingSyncCount(userId: String): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(incident: IncidentEntity): Long

    @Update
    suspend fun update(incident: IncidentEntity)

    @Query("DELETE FROM incidents WHERE incidentId = :incidentId AND userId = :userId")
    suspend fun deleteById(incidentId: String, userId: String)

    @Query("DELETE FROM incidents WHERE userId = :userId")
    suspend fun deleteAllForUser(userId: String)
}
