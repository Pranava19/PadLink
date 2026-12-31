package com.padlink.core.transport

import android.bluetooth.BluetoothDevice
import android.content.Context
import com.padlink.core.input.InputEvent
import com.padlink.transport.bt.BtHidTransport
import com.padlink.transport.bt.HidState
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class TransportMode {
    BLUETOOTH
}

/**
 * Bluetooth HID-only transport manager.
 * Coalesces consecutive MouseMove deltas and dispatches discrete events in order.
 */
class TransportManager(context: Context) {
    private val appContext: Context = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val closed = AtomicBoolean(false)

    private val btTransport = BtHidTransport(appContext)

    private val _mode = MutableStateFlow(TransportMode.BLUETOOTH)
    val mode: StateFlow<TransportMode> = _mode.asStateFlow()

    val state: StateFlow<ConnectionState> = btTransport.state
    val btState: StateFlow<ConnectionState> = btTransport.state
    val btHidState: StateFlow<HidState> = btTransport.hidState
    val lastError: StateFlow<String?> = btTransport.lastError
    val isHidRegistered: StateFlow<Boolean> = btTransport.isHidRegistered

    private val queueLock = Any()
    private var pendingDx: Int = 0
    private var pendingDy: Int = 0
    private val eventQueue = ArrayDeque<InputEvent>()
    private val wakeSignal = Channel<Unit>(Channel.CONFLATED)

    init {
        startSenderLoop()
    }

    private fun startSenderLoop() {
        scope.launch {
            for (signal in wakeSignal) {
                while (!closed.get()) {
                    val moveDx: Int
                    val moveDy: Int
                    val nextEvent: InputEvent?
                    synchronized(queueLock) {
                        moveDx = pendingDx
                        moveDy = pendingDy
                        pendingDx = 0
                        pendingDy = 0
                        nextEvent = eventQueue.removeFirstOrNull()
                    }
                    if (moveDx == 0 && moveDy == 0 && nextEvent == null) break

                    if (moveDx != 0 || moveDy != 0) {
                        safeSend(InputEvent.MouseMove(moveDx, moveDy))
                    }
                    if (nextEvent != null) {
                        safeSend(nextEvent)
                    }
                }
            }
        }
    }

    private fun safeSend(event: InputEvent) {
        try {
            btTransport.send(event)
        } catch (_: Exception) {
            // Transport surfaces errors via state flow; never crash sender loop.
        }
    }

    private fun clearPendingEvents() {
        synchronized(queueLock) {
            pendingDx = 0
            pendingDy = 0
            eventQueue.clear()
        }
    }

    fun setMode(newMode: TransportMode) {
        _mode.value = newMode
        reconnectBt()
    }

    fun reconnectBt() {
        if (closed.get()) return
        scope.launch {
            btTransport.start()
        }
    }

    fun isBluetoothEnabled(): Boolean = btTransport.isBluetoothEnabled()

    fun tryAutoReconnect(deviceAddress: String?): Boolean = btTransport.tryAutoReconnect(deviceAddress)

    fun pairedDevices(): List<BluetoothDevice> = btTransport.pairedDevices()

    fun connectBt(device: BluetoothDevice) {
        btTransport.connect(device)
    }

    fun switchBtDevice(device: BluetoothDevice) {
        btTransport.switchToDevice(device)
    }

    fun disconnectBt() {
        btTransport.disconnect()
    }

    fun send(event: InputEvent) {
        if (closed.get()) return
        synchronized(queueLock) {
            if (event is InputEvent.MouseMove) {
                pendingDx += event.dx
                pendingDy += event.dy
            } else {
                eventQueue.addLast(event)
            }
        }
        wakeSignal.trySend(Unit)
    }

    fun releaseAll() {
        clearPendingEvents()
        try {
            btTransport.releaseAll()
        } catch (_: Exception) {
            // Ignore errors during releaseAll.
        }
    }

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        clearPendingEvents()
        wakeSignal.close()
        try {
            btTransport.releaseAll()
        } catch (_: Exception) {
            // Ignore errors on shutdown.
        }
        btTransport.close()
        scope.cancel()
    }
}
