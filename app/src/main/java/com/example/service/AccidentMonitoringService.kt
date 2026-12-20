package com.example.service

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import com.example.ResQBridgeApp

class AccidentMonitoringService : Service() {

    companion object {
        const val ACTION_START = "com.example.service.ACTION_START_MONITORING"
        const val ACTION_STOP = "com.example.service.ACTION_STOP_MONITORING"
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as ResQBridgeApp
        when (intent?.action) {
            ACTION_STOP -> {
                app.monitoringRuntime.detachServiceCollector()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                NotificationHelper.createChannels(this)
                val notification = NotificationHelper.buildMonitoringNotification(
                    context = this,
                    statusText = "Rule-based sensor monitoring is active."
                )
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        startForeground(
                            NotificationHelper.NOTIFICATION_ID_MONITORING,
                            notification,
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                        )
                    } else {
                        startForeground(NotificationHelper.NOTIFICATION_ID_MONITORING, notification)
                    }
                    app.monitoringRuntime.attachServiceCollector()
                } catch (_: SecurityException) {
                    // Permission revoked before service started; stop cleanly
                    stopSelf()
                }
                return START_STICKY
            }
        }
    }

    override fun onDestroy() {
        (application as? ResQBridgeApp)?.monitoringRuntime?.detachServiceCollector()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
