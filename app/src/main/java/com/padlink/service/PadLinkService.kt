package com.padlink.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Binder
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.padlink.MainActivity
import com.padlink.core.transport.ConnectionState
import com.padlink.core.transport.TransportManager
import com.padlink.core.transport.TransportMode
import com.padlink.data.SettingsRepository
import com.padlink.transport.bt.HidState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class PadLinkService : Service() {
    inner class LocalBinder : Binder() {
        fun getService(): PadLinkService = this@PadLinkService
    }

    private val binder = LocalBinder()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    lateinit var transportManager: TransportManager
        private set

    lateinit var settingsRepository: SettingsRepository
        private set

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        transportManager = TransportManager(applicationContext)
        settingsRepository = SettingsRepository(applicationContext)

        // Apply saved transport mode on startup.
        serviceScope.launch {
            try {
                val savedMode = settingsRepository.transportMode.first()
                transportManager.setMode(savedMode)
            } catch (_: Exception) {
                // Keep default AUTO mode on DataStore read errors.
            }
        }

        serviceScope.launch {
            combine(
                transportManager.state,
                transportManager.btHidState
            ) { state, btHid ->
                if (btHid is HidState.Connected) {
                    val addr = try { btHid.device.address } catch (_: Exception) { null }
                    if (!addr.isNullOrBlank()) {
                        serviceScope.launch {
                            try {
                                settingsRepository.setLastDeviceAddress(addr)
                            } catch (_: Exception) {
                            }
                        }
                    }
                }
                val detail = if (state is ConnectionState.Idle &&
                    btHid is HidState.Registered
                ) {
                    "Ready (pair laptop)"
                } else {
                    formatConnectionState(state)
                }
                "BT: $detail"
            }.collect { statusText ->
                updateNotification(statusText)
            }
        }
        // Trigger one auto-reconnect attempt as soon as HID registration completes on launch.
        serviceScope.launch {
            var attemptedOnLaunch = false
            transportManager.btHidState.collect { btHid ->
                if (!attemptedOnLaunch && btHid is HidState.Registered) {
                    attemptedOnLaunch = true
                    tryAutoReconnectLastDevice()
                }
            }
        }
    }

    fun tryAutoReconnectLastDevice() {
        serviceScope.launch {
            try {
                val lastAddr = settingsRepository.lastDeviceAddress.first()
                if (!lastAddr.isNullOrBlank()) {
                    transportManager.tryAutoReconnect(lastAddr)
                }
            } catch (_: Exception) {
            }
        }
    }

    fun stopCleanly() {
        try {
            transportManager.releaseAll()
            transportManager.disconnectBt()
        } catch (_: Exception) {
        }
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {
        }
        stopSelf()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopCleanly()
            return START_NOT_STICKY
        }

        startForegroundSafe(formatConnectionState(transportManager.state.value))
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        stopCleanly()
        super.onTaskRemoved(rootIntent)
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        serviceScope.cancel()
        transportManager.close()
        super.onDestroy()
    }

    private fun startForegroundSafe(statusText: String) {
        val notification = buildNotification(statusText)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (_: SecurityException) {
            // Gracefully handle missing BLUETOOTH_CONNECT / POST_NOTIFICATIONS on newer APIs.
        } catch (_: Exception) {
            // Never crash on foreground service start restrictions.
        }
    }

    private fun updateNotification(statusText: String) {
        try {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            manager.notify(NOTIFICATION_ID, buildNotification(statusText))
        } catch (_: SecurityException) {
            // Ignore when POST_NOTIFICATIONS is denied on API 33+.
        } catch (_: Exception) {
            // Ignore notification update errors.
        }
    }

    private fun buildNotification(statusText: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = Intent(this, PadLinkService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("PadLink")
            .setContentText("PadLink active — $statusText")
            .setContentIntent(openPendingIntent)
            .setOngoing(true)
            .setSilent(true)
            .addAction(0, "Stop", stopPendingIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "PadLink Connection",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows the active PadLink connection status."
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    private fun formatConnectionState(state: ConnectionState): String {
        return when (state) {
            is ConnectionState.Connected -> "Connected (${state.label})"
            ConnectionState.Connecting -> "Connecting"
            ConnectionState.Idle -> "Idle"
            is ConnectionState.Unavailable -> state.reason
        }
    }

    companion object {
        private const val CHANNEL_ID = "padlink_status"
        private const val NOTIFICATION_ID = 1001
        const val ACTION_STOP = "com.padlink.action.STOP"
    }
}
