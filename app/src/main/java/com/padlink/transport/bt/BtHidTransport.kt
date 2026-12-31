package com.padlink.transport.bt

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppQosSettings
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.padlink.core.input.InputEvent
import com.padlink.core.transport.ConnectionState
import com.padlink.core.transport.InputTransport
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed class HidState {
    data class Unavailable(val reason: String) : HidState()
    data object Idle : HidState()
    data object Registered : HidState()
    data class Connecting(val device: BluetoothDevice) : HidState()
    data class Connected(val device: BluetoothDevice) : HidState()
}

class BtHidTransport(context: Context) : InputTransport {
    private val appContext: Context = context.applicationContext
    private val callbackExecutor: Executor = ContextCompat.getMainExecutor(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val closed = AtomicBoolean(false)
    private val proxyRequested = AtomicBoolean(false)
    private val registering = AtomicBoolean(false)

    private val _hidState = MutableStateFlow<HidState>(HidState.Idle)
    val hidState: StateFlow<HidState> = _hidState.asStateFlow()

    private val _state = MutableStateFlow<ConnectionState>(ConnectionState.Idle)
    override val state: StateFlow<ConnectionState> = _state.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _isHidRegistered = MutableStateFlow(false)
    val isHidRegistered: StateFlow<Boolean> = _isHidRegistered.asStateFlow()

    @Volatile
    private var adapter: BluetoothAdapter? = null

    @Volatile
    private var hidDevice: BluetoothHidDevice? = null

    @Volatile
    private var connectedDevice: BluetoothDevice? = null

    @Volatile
    private var isRegistered: Boolean = false

    @Volatile
    private var activeMouseButtons: Int = 0

    @Volatile
    private var activeModifiers: Int = 0

    // Tracks up to 6 simultaneous held keyboard usages (bytes 2..7) with pre-allocated buffer.
    private val keyLock = Any()
    private val heldKeys = LinkedHashSet<Byte>()
    private val keyboardReportBuffer = ByteArray(KEYBOARD_REPORT_SIZE)

    // Coalesces consecutive MouseMove deltas if sendReport() is busy.
    private val pendingMouseDx = AtomicInteger(0)
    private val pendingMouseDy = AtomicInteger(0)
    private val mouseSendActive = AtomicBoolean(false)
    // Pre-allocated 4-byte mouse report buffer eliminates per-move ByteArray allocations.
    private val mouseBufferLock = Any()
    private val mouseReportBuffer = ByteArray(MOUSE_REPORT_SIZE)

    private val callback = object : BluetoothHidDevice.Callback() {
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
            val deviceLabel = pluggedDevice?.let { safeDeviceName(it) } ?: "null"
            Log.i(
                TAG,
                "onAppStatusChanged(pluggedDevice=$deviceLabel, registered=$registered, closed=${closed.get()})"
            )
            if (closed.get()) return
            isRegistered = registered
            _isHidRegistered.value = registered
            if (registered) {
                if (connectedDevice == null) {
                    updateHidState(HidState.Registered)
                }
            } else {
                connectedDevice = null
                activeMouseButtons = 0
                activeModifiers = 0
                synchronized(keyLock) { heldKeys.clear() }
                updateHidState(HidState.Idle)
            }
        }

        override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
            Log.i(
                TAG,
                "onConnectionStateChanged(device=${safeDeviceName(device)}, state=${connStateName(state)} [$state], closed=${closed.get()})"
            )
            if (closed.get()) return
            try {
                when (state) {
                    BluetoothProfile.STATE_CONNECTING -> {
                        updateHidState(HidState.Connecting(device))
                    }

                    BluetoothProfile.STATE_CONNECTED -> {
                        connectedDevice = device
                        updateHidState(HidState.Connected(device))
                    }

                    BluetoothProfile.STATE_DISCONNECTED -> {
                        if (connectedDevice?.address == device.address ||
                            (_hidState.value as? HidState.Connecting)?.device?.address == device.address
                        ) {
                            connectedDevice = null
                            activeMouseButtons = 0
                            activeModifiers = 0
                            synchronized(keyLock) { heldKeys.clear() }
                            updateHidState(if (isRegistered) HidState.Registered else HidState.Idle)
                        }
                    }

                    BluetoothProfile.STATE_DISCONNECTING -> {
                        // Wait for STATE_DISCONNECTED to update final state.
                    }
                }
            } catch (e: SecurityException) {
                Log.e(TAG, "onConnectionStateChanged SecurityException: ${e.message}", e)
                updateHidState(HidState.Unavailable(e.message ?: "Bluetooth permission denied"))
            } catch (e: Exception) {
                Log.e(TAG, "onConnectionStateChanged Exception: ${e.message}", e)
                updateHidState(HidState.Unavailable(e.message ?: "Connection state error"))
            }
        }

        override fun onGetReport(device: BluetoothDevice, type: Byte, id: Byte, bufferSize: Int) {
            Log.d(TAG, "onGetReport(type=$type, id=$id, bufferSize=$bufferSize)")
            if (closed.get()) return
            val hid = hidDevice ?: return
            try {
                if (hasMissingConnectPermission()) {
                    Log.w(TAG, "onGetReport: BLUETOOTH_CONNECT missing")
                    updateHidState(HidState.Unavailable("Bluetooth permission denied"))
                    return
                }
                val reportId = id.toInt()
                val data = when {
                    type == BluetoothHidDevice.REPORT_TYPE_OUTPUT &&
                        reportId == HidDescriptor.KEYBOARD_ID -> ByteArray(1)

                    reportId == HidDescriptor.KEYBOARD_ID -> ByteArray(KEYBOARD_REPORT_SIZE)
                    reportId == HidDescriptor.MOUSE_ID -> ByteArray(MOUSE_REPORT_SIZE)
                    reportId == HidDescriptor.CONSUMER_ID -> ByteArray(CONSUMER_REPORT_SIZE)
                    else -> null
                }
                if (data != null) {
                    hid.replyReport(device, type, id, data)
                } else {
                    hid.reportError(device, BluetoothHidDevice.ERROR_RSP_INVALID_RPT_ID)
                }
            } catch (e: SecurityException) {
                Log.e(TAG, "onGetReport SecurityException: ${e.message}", e)
                updateHidState(HidState.Unavailable("Bluetooth permission denied"))
            } catch (e: Exception) {
                Log.e(TAG, "onGetReport Exception: ${e.message}", e)
                updateHidState(HidState.Unavailable(e.message ?: "Failed to handle GET_REPORT"))
            }
        }

        override fun onSetReport(device: BluetoothDevice, type: Byte, id: Byte, data: ByteArray?) {
            Log.d(TAG, "onSetReport(type=$type, id=$id, len=${data?.size ?: 0})")
            if (closed.get()) return
            val hid = hidDevice ?: return
            try {
                if (hasMissingConnectPermission()) {
                    Log.w(TAG, "onSetReport: BLUETOOTH_CONNECT missing")
                    updateHidState(HidState.Unavailable("Bluetooth permission denied"))
                    return
                }
                hid.reportError(device, BluetoothHidDevice.ERROR_RSP_SUCCESS)
            } catch (e: SecurityException) {
                Log.e(TAG, "onSetReport SecurityException: ${e.message}", e)
                updateHidState(HidState.Unavailable("Bluetooth permission denied"))
            } catch (e: Exception) {
                Log.e(TAG, "onSetReport Exception: ${e.message}", e)
                updateHidState(HidState.Unavailable(e.message ?: "Failed to handle SET_REPORT"))
            }
        }

        override fun onInterruptData(device: BluetoothDevice, reportId: Byte, data: ByteArray?) {
            Log.d(TAG, "onInterruptData(reportId=$reportId, len=${data?.size ?: 0})")
        }
    }

    init {
        Log.d(TAG, "BtHidTransport init (SDK=${Build.VERSION.SDK_INT})")
        openProfileProxy()
    }

    override suspend fun start() {
        Log.d(
            TAG,
            "start() called: closed=${closed.get()}, hasProxy=${hidDevice != null}, proxyRequested=${proxyRequested.get()}, isRegistered=$isRegistered"
        )
        if (closed.get()) return
        val hid = hidDevice
        when {
            hid == null -> openProfileProxy()
            !isRegistered -> registerHidAppWithRetry(hid)
        }
    }

    override fun stop() {
        Log.d(TAG, "stop() called")
        releaseAll()
        disconnect()
    }

    override fun send(event: InputEvent) {
        if (closed.get() || connectedDevice == null) return
        try {
            when (event) {
                is InputEvent.MouseMove -> {
                    pendingMouseDx.addAndGet(event.dx)
                    pendingMouseDy.addAndGet(event.dy)
                    flushPendingMouseMoves()
                }

                is InputEvent.MouseButton -> {
                    val updated = if (event.down) {
                        activeMouseButtons or event.button
                    } else {
                        activeMouseButtons and event.button.inv()
                    }
                    activeMouseButtons = updated
                    sendMouseReport(updated, 0, 0, 0)
                }

                is InputEvent.Scroll -> {
                    sendMouseReport(activeMouseButtons, 0, 0, event.dy, event.dx)
                }

                is InputEvent.ConsumerTap -> {
                    scope.launch {
                        try {
                            sendConsumerTap(event.mask)
                        } catch (e: Exception) {
                            Log.e(TAG, "send(ConsumerTap) async Exception: ${e.message}", e)
                        }
                    }
                }

                is InputEvent.KeyTap -> {
                    val mods = event.modifiers or activeModifiers
                    scope.launch {
                        try {
                            sendKeyTap(event.usage, mods)
                        } catch (e: Exception) {
                            Log.e(TAG, "send(KeyTap) async Exception: ${e.message}", e)
                        }
                    }
                }

                is InputEvent.Key -> {
                    synchronized(keyLock) {
                        val code = event.usage.toByte()
                        if (event.down) {
                            if (event.usage != 0 && heldKeys.size < MAX_ROLLOVER_KEYS) {
                                heldKeys.add(code)
                            }
                            sendKeyboardStateLocked(event.modifiers or activeModifiers)
                        } else {
                            if (event.usage != 0) {
                                heldKeys.remove(code)
                            }
                            sendKeyboardStateLocked(activeModifiers)
                        }
                    }
                }

                is InputEvent.Modifier -> {
                    val updated = if (event.down) {
                        activeModifiers or event.mask
                    } else {
                        activeModifiers and event.mask.inv()
                    }
                    activeModifiers = updated
                    synchronized(keyLock) {
                        sendKeyboardStateLocked(updated)
                    }
                }
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "send() SecurityException: ${e.message}", e)
            updateHidState(HidState.Unavailable("Bluetooth permission denied"))
        } catch (e: Exception) {
            Log.e(TAG, "send() Exception: ${e.message}", e)
            updateHidState(HidState.Unavailable(e.message ?: "Failed to send input event"))
        }
    }

    private fun flushPendingMouseMoves() {
        while (!closed.get() && connectedDevice != null) {
            if (!mouseSendActive.compareAndSet(false, true)) return
            try {
                while (!closed.get() && connectedDevice != null) {
                    val dx = pendingMouseDx.getAndSet(0)
                    val dy = pendingMouseDy.getAndSet(0)
                    if (dx == 0 && dy == 0) break
                    sendMouseReport(activeMouseButtons, dx, dy, 0)
                }
            } finally {
                mouseSendActive.set(false)
            }
            if (pendingMouseDx.get() == 0 && pendingMouseDy.get() == 0) return
        }
    }

    override fun releaseAll() {
        pendingMouseDx.set(0)
        pendingMouseDy.set(0)
        activeMouseButtons = 0
        activeModifiers = 0
        synchronized(keyLock) {
            heldKeys.clear()
        }
        if (connectedDevice == null || hidDevice == null) return
        synchronized(keyLock) {
            sendKeyboardStateLocked(0)
        }
        sendMouseReport(0, 0, 0, 0, 0)
        sendConsumerReport(0)
    }

    private fun updateHidState(newState: HidState) {
        Log.d(TAG, "HidState -> $newState")
        if (newState is HidState.Unavailable) {
            _lastError.value = newState.reason
        } else if (newState is HidState.Connected || newState is HidState.Registered) {
            _lastError.value = null
        }
        _hidState.value = newState
        _state.value = when (newState) {
            is HidState.Unavailable -> ConnectionState.Unavailable(newState.reason)
            HidState.Idle -> ConnectionState.Idle
            HidState.Registered -> ConnectionState.Idle
            is HidState.Connecting -> ConnectionState.Connecting
            is HidState.Connected -> ConnectionState.Connected(safeDeviceName(newState.device))
        }
    }

    private fun safeDeviceName(device: BluetoothDevice): String {
        return try {
            device.name?.takeIf { it.isNotBlank() } ?: device.address
        } catch (e: SecurityException) {
            Log.w(TAG, "safeDeviceName SecurityException: ${e.message}")
            "Bluetooth device"
        } catch (e: Exception) {
            Log.w(TAG, "safeDeviceName Exception: ${e.message}")
            "Bluetooth device"
        }
    }

    private fun openProfileProxy() {
        val missingPermission = hasMissingConnectPermission()
        Log.i(
            TAG,
            "openProfileProxy(): SDK=${Build.VERSION.SDK_INT}, BLUETOOTH_CONNECT_granted=${!missingPermission}, proxyRequested=${proxyRequested.get()}"
        )
        if (missingPermission) {
            Log.w(TAG, "BLUETOOTH_CONNECT permission not granted yet")
            updateHidState(HidState.Unavailable("Bluetooth permission denied"))
            return
        }

        if (!proxyRequested.compareAndSet(false, true)) {
            Log.d(TAG, "openProfileProxy() skipped: proxy request already active")
            return
        }

        try {
            val bluetoothManager =
                appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val btAdapter = bluetoothManager?.adapter
            adapter = btAdapter

            if (btAdapter == null) {
                proxyRequested.set(false)
                Log.w(TAG, "BluetoothAdapter is null (no Bluetooth hardware)")
                updateHidState(HidState.Unavailable("No Bluetooth hardware"))
                return
            }

            val enabled = btAdapter.isEnabled
            Log.d(TAG, "BluetoothAdapter.isEnabled=$enabled")
            if (!enabled) {
                proxyRequested.set(false)
                updateHidState(HidState.Unavailable("Bluetooth is turned off"))
                return
            }

            val listener = object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                    Log.i(
                        TAG,
                        "onServiceConnected(profile=$profile, proxy=${proxy.javaClass.name}, closed=${closed.get()})"
                    )
                    if (profile != BluetoothProfile.HID_DEVICE) {
                        safeCloseProxy(btAdapter, profile, proxy)
                        return
                    }
                    if (closed.get()) {
                        Log.w(TAG, "onServiceConnected after close(); closing proxy")
                        safeCloseProxy(btAdapter, profile, proxy)
                        return
                    }
                    val hid = proxy as? BluetoothHidDevice
                    if (hid == null) {
                        proxyRequested.set(false)
                        Log.e(TAG, "Proxy is not BluetoothHidDevice")
                        updateHidState(HidState.Unavailable("Invalid HID Device proxy"))
                        safeCloseProxy(btAdapter, profile, proxy)
                        return
                    }
                    hidDevice = hid
                    registerHidAppWithRetry(hid)
                }

                override fun onServiceDisconnected(profile: Int) {
                    Log.w(TAG, "onServiceDisconnected(profile=$profile, closed=${closed.get()})")
                    if (profile == BluetoothProfile.HID_DEVICE && !closed.get()) {
                        proxyRequested.set(false)
                        hidDevice = null
                        connectedDevice = null
                        isRegistered = false
                        activeMouseButtons = 0
                        activeModifiers = 0
                        synchronized(keyLock) { heldKeys.clear() }
                        updateHidState(HidState.Idle)
                    }
                }
            }

            val requested = btAdapter.getProfileProxy(
                appContext,
                listener,
                BluetoothProfile.HID_DEVICE
            )
            Log.i(TAG, "getProfileProxy(HID_DEVICE) returned $requested")
            if (!requested) {
                proxyRequested.set(false)
                updateHidState(
                    HidState.Unavailable("This device does not expose the HID Device profile")
                )
            }
        } catch (e: SecurityException) {
            proxyRequested.set(false)
            Log.e(TAG, "openProfileProxy SecurityException: ${e.message}", e)
            updateHidState(HidState.Unavailable("Bluetooth permission denied"))
        } catch (e: Exception) {
            proxyRequested.set(false)
            Log.e(TAG, "openProfileProxy Exception: ${e.message}", e)
            updateHidState(HidState.Unavailable(e.message ?: "Unable to initialize Bluetooth HID"))
        }
    }

    private fun registerHidAppWithRetry(hid: BluetoothHidDevice) {
        if (!registering.compareAndSet(false, true)) {
            Log.d(TAG, "registerHidAppWithRetry skipped: registration already in progress")
            return
        }

        scope.launch {
            try {
                if (closed.get()) return@launch
                if (hasMissingConnectPermission()) {
                    Log.w(TAG, "registerHidAppWithRetry: BLUETOOTH_CONNECT missing")
                    updateHidState(HidState.Unavailable("Bluetooth permission denied"))
                    return@launch
                }

                val sdp = BluetoothHidDeviceAppSdpSettings(
                    "PadLink",
                    "Phone keyboard and mouse",
                    "PadLink",
                    BluetoothHidDevice.SUBCLASS1_COMBO,
                    HidDescriptor.REPORT_MAP
                )

                // Attempt 1: default (null, null) QoS
                val firstResult = tryRegister(hid, sdp, null, null, "attempt1(nullQoS)")
                if (firstResult) return@launch

                // Stale registration guard: unregister once and wait briefly before retrying.
                Log.w(TAG, "registerApp returned false; calling unregisterApp() and retrying")
                safeUnregister(hid)
                delay(REGISTER_RETRY_DELAY_MS)
                if (closed.get()) return@launch

                // Attempt 2: retry default (null, null) QoS
                val secondResult = tryRegister(hid, sdp, null, null, "attempt2(nullQoS)")
                if (secondResult) return@launch

                // Attempt 3: explicit best-effort outgoing QoS (required on some OEM stacks)
                val outQos = BluetoothHidDeviceAppQosSettings(
                    BluetoothHidDeviceAppQosSettings.SERVICE_BEST_EFFORT,
                    800,
                    9,
                    0,
                    11250,
                    BluetoothHidDeviceAppQosSettings.MAX
                )
                delay(REGISTER_RETRY_DELAY_MS)
                if (closed.get()) return@launch

                val thirdResult = tryRegister(hid, sdp, null, outQos, "attempt3(bestEffortOutQos)")
                if (!thirdResult) {
                    Log.e(TAG, "All registerApp() attempts returned false")
                    updateHidState(
                        HidState.Unavailable("Failed to register HID app (all attempts returned false)")
                    )
                }
            } catch (e: SecurityException) {
                Log.e(TAG, "registerHidAppWithRetry SecurityException: ${e.message}", e)
                updateHidState(HidState.Unavailable("Bluetooth permission denied"))
            } catch (e: Exception) {
                Log.e(TAG, "registerHidAppWithRetry Exception: ${e.message}", e)
                updateHidState(HidState.Unavailable(e.message ?: "Failed to register HID app"))
            } finally {
                registering.set(false)
            }
        }
    }

    private fun tryRegister(
        hid: BluetoothHidDevice,
        sdp: BluetoothHidDeviceAppSdpSettings,
        inQos: BluetoothHidDeviceAppQosSettings?,
        outQos: BluetoothHidDeviceAppQosSettings?,
        label: String
    ): Boolean {
        return try {
            val result = hid.registerApp(sdp, inQos, outQos, callbackExecutor, callback)
            Log.i(TAG, "registerApp [$label] returned $result")
            result
        } catch (e: SecurityException) {
            Log.e(TAG, "registerApp [$label] SecurityException: ${e.message}", e)
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "registerApp [$label] Exception: ${e.message}", e)
            false
        }
    }

    private fun safeUnregister(hid: BluetoothHidDevice) {
        try {
            if (!hasMissingConnectPermission()) {
                val res = hid.unregisterApp()
                Log.d(TAG, "unregisterApp() returned $res")
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "unregisterApp SecurityException: ${e.message}", e)
        } catch (e: Exception) {
            Log.e(TAG, "unregisterApp Exception: ${e.message}", e)
        }
    }

    fun connect(device: BluetoothDevice) {
        val hid = hidDevice ?: run {
            Log.w(TAG, "connect() called but hidDevice proxy is null")
            updateHidState(HidState.Unavailable("HID device proxy not ready"))
            return
        }
        if (!isRegistered) {
            Log.w(TAG, "connect() called before HID app registered (isRegistered=false); triggering registerHidAppWithRetry")
            registerHidAppWithRetry(hid)
            updateHidState(
                HidState.Unavailable(
                    "Bluetooth HID is still initializing. Wait a moment and tap Connect again."
                )
            )
            return
        }
        try {
            if (hasMissingConnectPermission()) {
                Log.w(TAG, "connect(): BLUETOOTH_CONNECT missing")
                updateHidState(HidState.Unavailable("Bluetooth permission denied"))
                return
            }
            val result = hid.connect(device)
            Log.i(
                TAG,
                "connect(${safeDeviceName(device)}) isRegistered=$isRegistered returned $result"
            )
            if (result) {
                updateHidState(HidState.Connecting(device))
            } else {
                Log.e(
                    TAG,
                    "hid.connect(${safeDeviceName(device)}) returned false (isRegistered=$isRegistered)"
                )
                updateHidState(HidState.Unavailable("Failed to initiate connection"))
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "connect SecurityException: ${e.message}", e)
            updateHidState(HidState.Unavailable("Bluetooth permission denied"))
        } catch (e: Exception) {
            Log.e(TAG, "connect Exception: ${e.message}", e)
            updateHidState(HidState.Unavailable(e.message ?: "Failed to connect"))
        }
    }

    fun switchToDevice(device: BluetoothDevice) {
        val current = connectedDevice
        if (current != null && current.address.equals(device.address, ignoreCase = true)) {
            return
        }
        if (current != null) {
            releaseAll()
            disconnect()
            scope.launch {
                delay(180L)
                if (!closed.get()) {
                    connect(device)
                }
            }
        } else {
            connect(device)
        }
    }

    fun disconnect() {
        val hid = hidDevice ?: return
        val device = connectedDevice
            ?: (_hidState.value as? HidState.Connecting)?.device
            ?: return
        try {
            if (hasMissingConnectPermission()) {
                Log.w(TAG, "disconnect(): BLUETOOTH_CONNECT missing")
                updateHidState(HidState.Unavailable("Bluetooth permission denied"))
                return
            }
            val result = hid.disconnect(device)
            Log.d(TAG, "disconnect(${safeDeviceName(device)}) returned $result")
        } catch (e: SecurityException) {
            Log.e(TAG, "disconnect SecurityException: ${e.message}", e)
            updateHidState(HidState.Unavailable("Bluetooth permission denied"))
        } catch (e: Exception) {
            Log.e(TAG, "disconnect Exception: ${e.message}", e)
            updateHidState(HidState.Unavailable(e.message ?: "Failed to disconnect"))
        }
    }

    fun pairedDevices(): List<BluetoothDevice> {
        val btAdapter = adapter ?: return emptyList()
        return try {
            if (hasMissingConnectPermission()) {
                Log.w(TAG, "pairedDevices(): BLUETOOTH_CONNECT missing")
                updateHidState(HidState.Unavailable("Bluetooth permission denied"))
                return emptyList()
            }
            btAdapter.bondedDevices?.toList().orEmpty()
        } catch (e: SecurityException) {
            Log.e(TAG, "pairedDevices SecurityException: ${e.message}", e)
            updateHidState(HidState.Unavailable("Bluetooth permission denied"))
            emptyList()
        } catch (e: Exception) {
            Log.e(TAG, "pairedDevices Exception: ${e.message}", e)
            updateHidState(HidState.Unavailable(e.message ?: "Failed to read paired devices"))
            emptyList()
        }
    }

    fun sendKeyReport(modifiers: Int, usage: Int) {
        val hid = hidDevice ?: return
        val device = connectedDevice ?: return
        try {
            if (hasMissingConnectPermission()) {
                updateHidState(HidState.Unavailable("Bluetooth permission denied"))
                return
            }
            val data = byteArrayOf(
                modifiers.toByte(),
                0,
                usage.toByte(),
                0,
                0,
                0,
                0,
                0
            )
            val sent = hid.sendReport(device, HidDescriptor.KEYBOARD_ID, data)
            if (!sent) {
                Log.e(
                    TAG,
                    "sendReport(KEYBOARD_ID) returned false (modifiers=$modifiers, usage=$usage, isRegistered=$isRegistered)"
                )
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "sendKeyReport SecurityException: ${e.message}", e)
            updateHidState(HidState.Unavailable("Bluetooth permission denied"))
        } catch (e: Exception) {
            Log.e(TAG, "sendKeyReport Exception: ${e.message}", e)
            updateHidState(HidState.Unavailable(e.message ?: "Failed to send keyboard report"))
        }
    }

    private fun sendKeyboardStateLocked(modifiers: Int) {
        val hid = hidDevice ?: return
        val device = connectedDevice ?: return
        try {
            if (hasMissingConnectPermission()) {
                updateHidState(HidState.Unavailable("Bluetooth permission denied"))
                return
            }
            keyboardReportBuffer[0] = modifiers.toByte()
            keyboardReportBuffer[1] = 0
            var slot = 2
            for (usage in heldKeys) {
                if (slot >= KEYBOARD_REPORT_SIZE) break
                keyboardReportBuffer[slot] = usage
                slot++
            }
            while (slot < KEYBOARD_REPORT_SIZE) {
                keyboardReportBuffer[slot] = 0
                slot++
            }
            val sent = hid.sendReport(device, HidDescriptor.KEYBOARD_ID, keyboardReportBuffer)
            if (!sent) {
                Log.e(
                    TAG,
                    "sendReport(KEYBOARD_ID) returned false (modifiers=$modifiers, held=${heldKeys.size}, isRegistered=$isRegistered)"
                )
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "sendKeyboardStateLocked SecurityException: ${e.message}", e)
            updateHidState(HidState.Unavailable("Bluetooth permission denied"))
        } catch (e: Exception) {
            Log.e(TAG, "sendKeyboardStateLocked Exception: ${e.message}", e)
            updateHidState(HidState.Unavailable(e.message ?: "Failed to send keyboard report"))
        }
    }

    suspend fun sendKeyTap(usage: Int, modifiers: Int = 0) {
        val code = usage.toByte()
        try {
            synchronized(keyLock) {
                if (usage != 0 && heldKeys.size < MAX_ROLLOVER_KEYS) {
                    heldKeys.add(code)
                }
                sendKeyboardStateLocked(modifiers)
            }
            delay(KEY_TAP_DELAY_MS)
        } finally {
            withContext(NonCancellable) {
                synchronized(keyLock) {
                    if (usage != 0) {
                        heldKeys.remove(code)
                    }
                    sendKeyboardStateLocked(activeModifiers)
                }
            }
        }
    }

    fun isBluetoothEnabled(): Boolean {
        return try {
            adapter?.isEnabled == true
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    fun tryAutoReconnect(deviceAddress: String?): Boolean {
        if (closed.get() || deviceAddress.isNullOrBlank()) return false
        if (connectedDevice != null || _hidState.value is HidState.Connecting) return false
        if (!isRegistered || !isBluetoothEnabled()) return false
        val target = pairedDevices().firstOrNull { it.address.equals(deviceAddress, ignoreCase = true) }
            ?: return false
        Log.i(TAG, "Auto-reconnecting to last host ${safeDeviceName(target)}")
        connect(target)
        return true
    }

    fun sendConsumerReport(mask: Int) {
        val hid = hidDevice ?: return
        val device = connectedDevice ?: return
        try {
            if (hasMissingConnectPermission()) {
                updateHidState(HidState.Unavailable("Bluetooth permission denied"))
                return
            }
            val data = byteArrayOf(mask.toByte())
            val sent = hid.sendReport(device, HidDescriptor.CONSUMER_ID, data)
            if (!sent) {
                Log.e(TAG, "sendReport(CONSUMER_ID) returned false (mask=$mask)")
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "sendConsumerReport SecurityException: ${e.message}", e)
            updateHidState(HidState.Unavailable("Bluetooth permission denied"))
        } catch (e: Exception) {
            Log.e(TAG, "sendConsumerReport Exception: ${e.message}", e)
            updateHidState(HidState.Unavailable(e.message ?: "Failed to send media report"))
        }
    }

    suspend fun sendConsumerTap(mask: Int) {
        try {
            sendConsumerReport(mask)
            delay(KEY_TAP_DELAY_MS)
        } finally {
            withContext(NonCancellable) {
                sendConsumerReport(0)
            }
        }
    }

    fun sendMouseReport(buttons: Int, dx: Int, dy: Int, wheel: Int, pan: Int = 0) {
        val hid = hidDevice ?: return
        val device = connectedDevice ?: return
        try {
            if (hasMissingConnectPermission()) {
                updateHidState(HidState.Unavailable("Bluetooth permission denied"))
                return
            }
            var remX = dx
            var remY = dy
            var remWheel = wheel
            var remPan = pan
            synchronized(mouseBufferLock) {
                do {
                    val stepX = remX.coerceIn(-MAX_MOUSE_DELTA, MAX_MOUSE_DELTA)
                    val stepY = remY.coerceIn(-MAX_MOUSE_DELTA, MAX_MOUSE_DELTA)
                    val stepWheel = remWheel.coerceIn(-MAX_MOUSE_DELTA, MAX_MOUSE_DELTA)
                    val stepPan = remPan.coerceIn(-MAX_MOUSE_DELTA, MAX_MOUSE_DELTA)
                    mouseReportBuffer[0] = buttons.toByte()
                    mouseReportBuffer[1] = stepX.toByte()
                    mouseReportBuffer[2] = stepY.toByte()
                    mouseReportBuffer[3] = stepWheel.toByte()
                    mouseReportBuffer[4] = stepPan.toByte()
                    val sent = hid.sendReport(device, HidDescriptor.MOUSE_ID, mouseReportBuffer)
                    if (!sent) {
                        Log.e(
                            TAG,
                            "sendReport(MOUSE_ID) returned false (buttons=$buttons, dx=$stepX, dy=$stepY, wheel=$stepWheel, pan=$stepPan, isRegistered=$isRegistered)"
                        )
                    }
                    remX -= stepX
                    remY -= stepY
                    remWheel -= stepWheel
                    remPan -= stepPan
                } while (remX != 0 || remY != 0 || remWheel != 0 || remPan != 0)
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "sendMouseReport SecurityException: ${e.message}", e)
            updateHidState(HidState.Unavailable("Bluetooth permission denied"))
        } catch (e: Exception) {
            Log.e(TAG, "sendMouseReport Exception: ${e.message}", e)
            updateHidState(HidState.Unavailable(e.message ?: "Failed to send mouse report"))
        }
    }

    fun sendMouseClick(button: Int) {
        try {
            sendMouseReport(button, 0, 0, 0)
        } finally {
            sendMouseReport(0, 0, 0, 0)
        }
    }

    fun close() {
        Log.d(TAG, "close() called (alreadyClosed=${closed.get()})")
        if (!closed.compareAndSet(false, true)) return
        scope.cancel()

        val hid = hidDevice
        val btAdapter = adapter
        hidDevice = null
        connectedDevice = null
        isRegistered = false
        proxyRequested.set(false)
        activeMouseButtons = 0
        activeModifiers = 0
        synchronized(keyLock) { heldKeys.clear() }

        if (hid != null) {
            safeUnregister(hid)
            if (btAdapter != null) {
                safeCloseProxy(btAdapter, BluetoothProfile.HID_DEVICE, hid)
            }
        }
    }

    private fun hasMissingConnectPermission(): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.BLUETOOTH_CONNECT
            ) != PackageManager.PERMISSION_GRANTED
    }

    private fun safeCloseProxy(
        btAdapter: BluetoothAdapter,
        profile: Int,
        proxy: BluetoothProfile
    ) {
        try {
            btAdapter.closeProfileProxy(profile, proxy)
            Log.d(TAG, "closeProfileProxy(profile=$profile) done")
        } catch (e: SecurityException) {
            Log.e(TAG, "closeProfileProxy SecurityException: ${e.message}", e)
        } catch (e: Exception) {
            Log.e(TAG, "closeProfileProxy Exception: ${e.message}", e)
        }
    }

    private fun connStateName(state: Int): String = when (state) {
        BluetoothProfile.STATE_DISCONNECTED -> "DISCONNECTED"
        BluetoothProfile.STATE_CONNECTING -> "CONNECTING"
        BluetoothProfile.STATE_CONNECTED -> "CONNECTED"
        BluetoothProfile.STATE_DISCONNECTING -> "DISCONNECTING"
        else -> "UNKNOWN($state)"
    }

    companion object {
        private const val TAG = "PadLinkBT"
        private const val KEYBOARD_REPORT_SIZE = 8
        private const val MAX_ROLLOVER_KEYS = 6
        private const val MOUSE_REPORT_SIZE = 5
        private const val CONSUMER_REPORT_SIZE = 1
        private const val MAX_MOUSE_DELTA = 127
        private const val KEY_TAP_DELAY_MS = 10L
        private const val REGISTER_RETRY_DELAY_MS = 350L
    }
}
