package com.padlink.core.transport

import android.bluetooth.BluetoothDevice
import android.content.Context
import com.padlink.core.input.InputEvent
import com.padlink.transport.bt.BtHidTransport
import com.padlink.transport.bt.HidState
import com.padlink.transport.usb.UsbTcpTransport
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

enum class TransportMode {
    AUTO,
    BLUETOOTH,
    USB
}

class TransportManager(context: Context) {
    private val appContext: Context = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val closed = AtomicBoolean(false)

    private val btTransport = BtHidTransport(appContext)
    private val usbTransport = UsbTcpTransport()

    private val _mode = MutableStateFlow(TransportMode.AUTO)
    val mode: StateFlow<TransportMode> = _mode.asStateFlow()

    private val _activeTransport = MutableStateFlow(TransportMode.BLUETOOTH)
    val activeTransport: StateFlow<TransportMode> = _activeTransport.asStateFlow()

    private val _state = MutableStateFlow<ConnectionState>(btTransport.state.value)
    val state: StateFlow<ConnectionState> = _state.asStateFlow()

    val btState: StateFlow<ConnectionState> = btTransport.state
    val btHidState: StateFlow<HidState> = btTransport.hidState
    val usbState: StateFlow<ConnectionState> = usbTransport.state

    // Conflated MouseMove accumulator + ordered non-dropping discrete event queue.
    private val queueLock = Any()
    private var pendingDx: Int = 0
    private var pendingDy: Int = 0
    private val eventQueue = ArrayDeque<InputEvent>()
    private val wakeSignal = Channel<Unit>(Channel.CONFLATED)

    @Volatile
    private var pendingSwitchJob: Job? = null

    init {
        startSenderLoop()
        observeStates()
        scope.launch {
            usbTransport.start()
        }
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

                    val transport = currentTransport()
                    if (moveDx != 0 || moveDy != 0) {
                        safeSend(transport, InputEvent.MouseMove(moveDx, moveDy))
                    }
                    if (nextEvent != null) {
                        safeSend(transport, nextEvent)
                    }
                }
            }
        }
    }

    private fun observeStates() {
        scope.launch {
            combine(_mode, btTransport.state, usbTransport.state) { mode, bt, usb ->
                Triple(mode, bt, usb)
            }.collect { (currentMode, bt, usb) ->
                // Mirror active transport state immediately.
                _state.value = when (_activeTransport.value) {
                    TransportMode.USB -> usb
                    else -> bt
                }

                val desired = computeDesiredTransport(currentMode, bt, usb)
                if (desired == _activeTransport.value) {
                    pendingSwitchJob?.cancel()
                    pendingSwitchJob = null
                } else if (currentMode != TransportMode.AUTO) {
                    pendingSwitchJob?.cancel()
                    pendingSwitchJob = null
                    switchTo(desired)
                } else if (pendingSwitchJob == null || pendingSwitchJob?.isActive != true) {
                    pendingSwitchJob = scope.launch {
                        delay(AUTO_SWITCH_HYSTERESIS_MS)
                        val rechecked = computeDesiredTransport(
                            _mode.value,
                            btTransport.state.value,
                            usbTransport.state.value
                        )
                        if (rechecked != _activeTransport.value) {
                            switchTo(rechecked)
                        }
                    }
                }
            }
        }
    }

    private fun computeDesiredTransport(
        currentMode: TransportMode,
        bt: ConnectionState,
        usb: ConnectionState
    ): TransportMode {
        return when (currentMode) {
            TransportMode.BLUETOOTH -> TransportMode.BLUETOOTH
            TransportMode.USB -> TransportMode.USB
            TransportMode.AUTO -> when {
                bt is ConnectionState.Connected -> TransportMode.BLUETOOTH
                usb is ConnectionState.Connected -> TransportMode.USB
                bt is ConnectionState.Unavailable -> TransportMode.USB
                else -> TransportMode.BLUETOOTH
            }
        }
    }

    private fun switchTo(target: TransportMode) {
        if (closed.get()) return
        val normalized = if (target == TransportMode.USB) TransportMode.USB else TransportMode.BLUETOOTH
        if (_activeTransport.value == normalized) return

        // Always release any held keys/buttons on the old transport before switching.
        try {
            currentTransport().releaseAll()
        } catch (_: Exception) {
            // Ignore release errors during switch.
        }
        clearPendingEvents()

        _activeTransport.value = normalized
        _state.value = currentTransport().state.value
    }

    private fun currentTransport(): InputTransport {
        return if (_activeTransport.value == TransportMode.USB) usbTransport else btTransport
    }

    private fun safeSend(transport: InputTransport, event: InputEvent) {
        try {
            transport.send(event)
        } catch (_: Exception) {
            // Transports surface errors via their state flows; never crash sender loop.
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
        when (newMode) {
            TransportMode.BLUETOOTH -> {
                switchTo(TransportMode.BLUETOOTH)
                reconnectBt()
            }

            TransportMode.USB -> {
                switchTo(TransportMode.USB)
                if (usbTransport.state.value !is ConnectionState.Connected &&
                    usbTransport.state.value !is ConnectionState.Connecting
                ) {
                    reconnectUsb()
                }
            }

            TransportMode.AUTO -> {
                val desired = computeDesiredTransport(
                    newMode,
                    btTransport.state.value,
                    usbTransport.state.value
                )
                if (desired != _activeTransport.value) {
                    pendingSwitchJob?.cancel()
                    pendingSwitchJob = scope.launch {
                        delay(AUTO_SWITCH_HYSTERESIS_MS)
                        val rechecked = computeDesiredTransport(
                            _mode.value,
                            btTransport.state.value,
                            usbTransport.state.value
                        )
                        if (rechecked != _activeTransport.value) {
                            switchTo(rechecked)
                        }
                    }
                }
            }
        }
    }

    fun reconnectUsb() {
        if (closed.get()) return
        scope.launch {
            usbTransport.start()
        }
    }

    fun reconnectBt() {
        if (closed.get()) return
        scope.launch {
            btTransport.start()
        }
    }

    fun pairedDevices(): List<BluetoothDevice> = btTransport.pairedDevices()

    fun connectBt(device: BluetoothDevice) {
        btTransport.connect(device)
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
            currentTransport().releaseAll()
        } catch (_: Exception) {
            // Ignore errors during releaseAll.
        }
    }

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        pendingSwitchJob?.cancel()
        clearPendingEvents()
        wakeSignal.close()
        try {
            btTransport.releaseAll()
        } catch (_: Exception) {
            // Ignore errors on shutdown.
        }
        try {
            usbTransport.releaseAll()
        } catch (_: Exception) {
            // Ignore errors on shutdown.
        }
        usbTransport.stop()
        btTransport.close()
        scope.cancel()
    }

    companion object {
        private const val AUTO_SWITCH_HYSTERESIS_MS = 2_000L
    }
}
