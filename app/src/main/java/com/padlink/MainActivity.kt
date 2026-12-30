package com.padlink

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import com.padlink.service.PadLinkService
import com.padlink.transport.usb.UsbAttachReceiver
import com.padlink.ui.TrackpadScreen

class MainActivity : ComponentActivity() {
    private var boundService by mutableStateOf<PadLinkService?>(null)
    private var isBound = false
    private var pendingAutoConnectUsb = false

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val localService = (service as? PadLinkService.LocalBinder)?.getService()
            boundService = localService
            localService?.transportManager?.reconnectBt()
            if (pendingAutoConnectUsb) {
                pendingAutoConnectUsb = false
                localService?.transportManager?.reconnectUsb()
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            boundService = null
        }
    }

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            startPadLinkService()
            boundService?.transportManager?.reconnectBt()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleAutoConnectIntent(intent)

        if (savedInstanceState == null) {
            requestRuntimePermissionsAndStart()
        } else {
            startPadLinkService()
        }

        setContent {
            MaterialTheme {
                val service = boundService
                if (service != null) {
                    TrackpadScreen(
                        transportManager = service.transportManager,
                        settingsRepository = service.settingsRepository
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF121316)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = "Starting PadLink...", color = Color(0xFF9AA0A6))
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAutoConnectIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        val intent = Intent(this, PadLinkService::class.java)
        isBound = bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
    }

    override fun onResume() {
        super.onResume()
        // Retry BT HID registration when returning to foreground (required by Android).
        boundService?.transportManager?.reconnectBt()
    }

    override fun onStop() {
        if (isBound) {
            try {
                unbindService(serviceConnection)
            } catch (_: IllegalArgumentException) {
                // Service already unbound.
            }
            isBound = false
        }
        super.onStop()
    }

    private fun requestRuntimePermissionsAndStart() {
        val needed = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                ContextCompat.checkSelfPermission(
                    this@MainActivity,
                    Manifest.permission.BLUETOOTH_CONNECT
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    this@MainActivity,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        if (needed.isNotEmpty()) {
            permissionLauncher.launch(needed.toTypedArray())
        } else {
            startPadLinkService()
        }
    }

    private fun handleAutoConnectIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(UsbAttachReceiver.EXTRA_AUTO_CONNECT_USB, false) == true) {
            intent.removeExtra(UsbAttachReceiver.EXTRA_AUTO_CONNECT_USB)
            val service = boundService
            if (service != null) {
                service.transportManager.reconnectUsb()
            } else {
                pendingAutoConnectUsb = true
            }
        }
    }

    private fun startPadLinkService() {
        try {
            val intent = Intent(this, PadLinkService::class.java)
            ContextCompat.startForegroundService(this, intent)
        } catch (_: SecurityException) {
            // Bound service still provides TransportManager even if FGS start is restricted.
        } catch (_: Exception) {
            // Never crash on foreground service start restrictions.
        }
    }
}
