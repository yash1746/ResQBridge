package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        UserEntity::class,
        EmergencyContactEntity::class,
        VehicleEntity::class,
        IncidentEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class ResQDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun emergencyContactDao(): EmergencyContactDao
    abstract fun vehicleDao(): VehicleDao
    abstract fun incidentDao(): IncidentDao

    companion object {
        @Volatile
        private var INSTANCE: ResQDatabase? = null

        fun getInstance(context: Context): ResQDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ResQDatabase::class.java,
                    "resqbridge_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
