package com.padlink.transport.usb

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.padlink.MainActivity

class UsbAttachReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_USB_STATE) return

        val connected = intent.getBooleanExtra(EXTRA_USB_CONNECTED, false)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        if (!connected) {
            try {
                manager.cancel(NOTIFICATION_ID)
            } catch (_: Exception) {
                // Ignore notification cancellation errors.
            }
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        ensureChannel(manager)

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_AUTO_CONNECT_USB, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_CONNECT_USB,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("PadLink")
            .setContentText("Laptop USB connected — Tap to connect PadLink")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(0, "Connect", pendingIntent)
            .build()

        try {
            manager.notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Ignore when POST_NOTIFICATIONS is denied on API 33+.
        } catch (_: Exception) {
            // Ignore notification errors.
        }
    }

    private fun ensureChannel(manager: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "PadLink USB Detection",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts when a laptop is connected over USB."
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        const val ACTION_USB_STATE = "android.hardware.usb.action.USB_STATE"
        const val EXTRA_USB_CONNECTED = "connected"
        const val EXTRA_AUTO_CONNECT_USB = "AUTO_CONNECT_USB"

        private const val CHANNEL_ID = "padlink_usb_attach"
        private const val NOTIFICATION_ID = 1002
        private const val REQUEST_CODE_CONNECT_USB = 2001
    }
}
