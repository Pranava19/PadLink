package com.padlink.transport.bt

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed class BtSupport {
    data object Checking : BtSupport()
    data object Supported : BtSupport()
    data class Unsupported(val reason: String) : BtSupport()
}

class BtCompat(context: Context) {
    private val appContext: Context = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val generation = AtomicInteger(0)

    @Volatile
    private var timeoutRunnable: Runnable? = null

    private val _state = MutableStateFlow<BtSupport>(BtSupport.Checking)
    val state: StateFlow<BtSupport> = _state.asStateFlow()

    fun check() {
        val attempt = generation.incrementAndGet()
        cancelTimeout()
        _state.value = BtSupport.Checking

        val completed = AtomicBoolean(false)

        try {
            val bluetoothManager =
                appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter = bluetoothManager?.adapter

            if (adapter == null) {
                finish(attempt, completed, BtSupport.Unsupported("No Bluetooth hardware"))
                return
            }

            if (hasMissingConnectPermission()) {
                finish(attempt, completed, BtSupport.Unsupported("Bluetooth permission denied"))
                return
            }

            if (!adapter.isEnabled) {
                finish(attempt, completed, BtSupport.Unsupported("Bluetooth is turned off"))
                return
            }

            val timeout = Runnable {
                finish(
                    attempt,
                    completed,
                    BtSupport.Unsupported("HID Device profile check timed out")
                )
            }
            timeoutRunnable = timeout
            mainHandler.postDelayed(timeout, PROXY_TIMEOUT_MS)

            val listener = object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                    if (profile == BluetoothProfile.HID_DEVICE) {
                        finish(attempt, completed, BtSupport.Supported)
                    }
                    safeCloseProxy(adapter, profile, proxy)
                }

                override fun onServiceDisconnected(profile: Int) {
                    // Handled by the completion guard / timeout.
                }
            }

            val requested = adapter.getProfileProxy(
                appContext,
                listener,
                BluetoothProfile.HID_DEVICE
            )
            if (!requested) {
                finish(
                    attempt,
                    completed,
                    BtSupport.Unsupported("This device does not expose the HID Device profile")
                )
            }
        } catch (_: SecurityException) {
            finish(attempt, completed, BtSupport.Unsupported("Bluetooth permission denied"))
        } catch (e: Exception) {
            finish(
                attempt,
                completed,
                BtSupport.Unsupported(e.message ?: "Unable to verify Bluetooth HID support")
            )
        }
    }

    private fun hasMissingConnectPermission(): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.BLUETOOTH_CONNECT
            ) != PackageManager.PERMISSION_GRANTED
    }

    private fun finish(attempt: Int, completed: AtomicBoolean, result: BtSupport) {
        if (generation.get() == attempt && completed.compareAndSet(false, true)) {
            cancelTimeout()
            _state.value = result
        }
    }

    private fun cancelTimeout() {
        timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        timeoutRunnable = null
    }

    private fun safeCloseProxy(
        adapter: BluetoothAdapter,
        profile: Int,
        proxy: BluetoothProfile
    ) {
        try {
            adapter.closeProfileProxy(profile, proxy)
        } catch (_: SecurityException) {
            // Ignore permission revocation while closing the proxy.
        } catch (_: Exception) {
            // Ignore OEM Bluetooth stack exceptions while closing the proxy.
        }
    }

    companion object {
        private const val PROXY_TIMEOUT_MS = 3_000L
    }
}
