package com.padlink.ui

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.padlink.transport.bt.BtHidTransport
import com.padlink.transport.bt.HidState
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun M1TestScreen(
    transport: BtHidTransport,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val hidState by transport.hidState.collectAsStateWithLifecycle()

    var paired by remember(transport, hidState) { mutableStateOf(transport.pairedDevices()) }

    DisposableEffect(lifecycleOwner, transport) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                paired = transport.pairedDevices()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val discoverableLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { }

    val advertisePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            try {
                val intent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).apply {
                    putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 120)
                }
                discoverableLauncher.launch(intent)
            } catch (_: Exception) {
                // Ignore if system refuses the discoverable prompt.
            }
        }
    }

    val stateText = when (val s = hidState) {
        is HidState.Unavailable -> "Unavailable: ${s.reason}"
        HidState.Idle -> "Idle"
        HidState.Registered -> "Registered"
        is HidState.Connecting -> "Connecting: ${safeDeviceLabel(s.device)}"
        is HidState.Connected -> "Connected: ${safeDeviceLabel(s.device)}"
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = { TopAppBar(title = { Text("PadLink M1 Test") }) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(text = stateText)

            Button(onClick = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.BLUETOOTH_ADVERTISE
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    advertisePermissionLauncher.launch(Manifest.permission.BLUETOOTH_ADVERTISE)
                } else {
                    try {
                        val intent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).apply {
                            putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 120)
                        }
                        discoverableLauncher.launch(intent)
                    } catch (_: Exception) {
                        // Ignore if system refuses the discoverable prompt.
                    }
                }
            }) {
                Text("Make discoverable")
            }

            Text(text = "Paired devices:")
            if (paired.isEmpty()) {
                Text(text = "None")
            } else {
                paired.forEach { device ->
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { transport.connect(device) }
                    ) {
                        Text(safeDeviceLabel(device))
                    }
                }
            }

            Button(onClick = { scope.launch { transport.sendKeyTap(0x04) } }) {
                Text("Send A")
            }
            Button(onClick = { scope.launch { transport.sendKeyTap(0x28) } }) {
                Text("Send Enter")
            }
            Button(onClick = { transport.sendMouseReport(0, 50, 0, 0) }) {
                Text("Mouse right 50px")
            }
            Button(onClick = { transport.sendMouseReport(0, 0, 50, 0) }) {
                Text("Mouse down 50px")
            }
            Button(onClick = { transport.sendMouseClick(1) }) {
                Text("Left click")
            }
            Button(onClick = { transport.sendMouseReport(0, 0, 0, -1) }) {
                Text("Scroll down")
            }
        }
    }
}

private fun safeDeviceLabel(device: BluetoothDevice): String {
    return try {
        val name = device.name
        if (!name.isNullOrBlank()) "$name (${device.address})" else device.address
    } catch (_: SecurityException) {
        "Bluetooth device"
    } catch (_: Exception) {
        "Bluetooth device"
    }
}
