package com.example

import android.app.Application
import com.example.data.local.ResQDatabase
import com.example.data.local.UserPreferences
import com.example.data.repository.AuthRepository
import com.example.data.repository.IncidentRepository
import com.example.data.sync.IncidentSyncGateway
import com.example.data.sync.SupabaseIncidentSyncGateway
import com.example.service.MonitoringRuntime
import com.example.service.NotificationHelper

class ResQBridgeApp : Application() {
    lateinit var database: ResQDatabase
        private set
    lateinit var preferences: UserPreferences
        private set
    lateinit var syncGateway: IncidentSyncGateway
        private set
    lateinit var authRepository: AuthRepository
        private set
    lateinit var incidentRepository: IncidentRepository
        private set
    lateinit var monitoringRuntime: MonitoringRuntime
        private set

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createChannels(this)

        database = ResQDatabase.getInstance(this)
        preferences = UserPreferences(this)
        syncGateway = SupabaseIncidentSyncGateway()

        authRepository = AuthRepository(
            userDao = database.userDao(),
            contactDao = database.emergencyContactDao(),
            vehicleDao = database.vehicleDao(),
            preferences = preferences
        )
        incidentRepository = IncidentRepository(
            context = this,
            incidentDao = database.incidentDao(),
            vehicleDao = database.vehicleDao(),
            contactDao = database.emergencyContactDao(),
            preferences = preferences,
            syncGateway = syncGateway,
            userDao = database.userDao()
        )
        monitoringRuntime = MonitoringRuntime(
            context = this,
            preferences = preferences
        )
    }
}
