package com.padlink.transport.usb

import android.util.Log
import com.padlink.core.input.InputEvent
import com.padlink.core.transport.ConnectionState
import com.padlink.core.transport.InputTransport
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class UsbTcpTransport(
    private val host: String = UsbProtocol.DEFAULT_HOST,
    private val port: Int = UsbProtocol.DEFAULT_PORT
) : InputTransport {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow<ConnectionState>(ConnectionState.Idle)
    override val state: StateFlow<ConnectionState> = _state.asStateFlow()

    private val queueLock = Any()
    private var pendingDx: Int = 0
    private var pendingDy: Int = 0
    private val frameQueue = ArrayDeque<ByteArray>()

    @Volatile
    private var socket: Socket? = null

    @Volatile
    private var writerJob: Job? = null

    @Volatile
    private var wakeSignal: Channel<Unit> = Channel(Channel.CONFLATED)

    override suspend fun start() {
        stop()
        _state.value = ConnectionState.Connecting
        Log.d(TAG, "start() connecting to $host:$port")

        val signal = Channel<Unit>(Channel.CONFLATED)
        wakeSignal = signal

        val targetHost = host
        val targetPort = port

        val connectedSocket = try {
            withContext(Dispatchers.IO) {
                val address = InetSocketAddress(targetHost, targetPort)
                Socket().apply {
                    tcpNoDelay = true
                    sendBufferSize = SEND_BUFFER_BYTES
                    trafficClass = IPTOS_LOWDELAY
                    connect(address, CONNECT_TIMEOUT_MS)
                }
            }
        } catch (e: IOException) {
            signal.close()
            Log.e(TAG, "USB connect failed for $host:$port", e)
            _state.value = ConnectionState.Unavailable(
                "USB listener not running. Start the Windows companion app and tap Reconnect."
            )
            return
        } catch (e: Exception) {
            signal.close()
            Log.e(TAG, "USB connect error", e)
            _state.value = ConnectionState.Unavailable(
                "USB connection failed. Check your cable and try again."
            )
            return
        }

        socket = connectedSocket
        Log.d(TAG, "Connected to $host:$port")
        _state.value = ConnectionState.Connected("USB ($host:$port)")

        writerJob = scope.launch {
            // Reused 5-byte frame buffer eliminates per-move ByteArray/InputEvent allocations.
            val mouseMoveFrame = byteArrayOf(UsbProtocol.TYPE_MOUSE_MOVE, 0, 0, 0, 0)
            try {
                val out = connectedSocket.getOutputStream()
                for (ignored in signal) {
                    while (true) {
                        val moveDx: Int
                        val moveDy: Int
                        val nextFrame: ByteArray?
                        synchronized(queueLock) {
                            moveDx = pendingDx
                            moveDy = pendingDy
                            pendingDx = 0
                            pendingDy = 0
                            nextFrame = frameQueue.removeFirstOrNull()
                        }
                        if (moveDx == 0 && moveDy == 0 && nextFrame == null) break

                        if (moveDx != 0 || moveDy != 0) {
                            val clampedDx = moveDx.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                            val clampedDy = moveDy.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                            mouseMoveFrame[1] = ((clampedDx shr 8) and 0xFF).toByte()
                            mouseMoveFrame[2] = (clampedDx and 0xFF).toByte()
                            mouseMoveFrame[3] = ((clampedDy shr 8) and 0xFF).toByte()
                            mouseMoveFrame[4] = (clampedDy and 0xFF).toByte()
                            out.write(mouseMoveFrame)
                            out.flush()
                        }
                        if (nextFrame != null) {
                            out.write(nextFrame)
                            out.flush()
                        }
                    }
                }
            } catch (e: IOException) {
                Log.e(TAG, "USB write IOException for $host:$port", e)
                if (socket === connectedSocket) {
                    closeSocketQuietly(connectedSocket)
                    socket = null
                    clearQueue()
                    _state.value = ConnectionState.Unavailable(
                        "USB connection lost. Check your cable and tap Reconnect."
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "USB write error for $host:$port", e)
                if (socket === connectedSocket) {
                    closeSocketQuietly(connectedSocket)
                    socket = null
                    clearQueue()
                    _state.value = ConnectionState.Unavailable(
                        "USB connection error. Tap Reconnect to try again."
                    )
                }
            } finally {
                signal.close()
            }
        }
    }

    fun reconnect() {
        scope.launch { start() }
    }

    override fun stop() {
        val prevJob = writerJob
        val prevSocket = socket
        val prevSignal = wakeSignal
        writerJob = null
        socket = null

        clearQueue()
        prevSignal.close()
        prevJob?.cancel()
        if (prevSocket != null) {
            closeSocketQuietly(prevSocket)
        }
        _state.value = ConnectionState.Idle
    }

    override fun send(event: InputEvent) {
        if (_state.value !is ConnectionState.Connected) return
        synchronized(queueLock) {
            if (event is InputEvent.MouseMove) {
                pendingDx += event.dx
                pendingDy += event.dy
            } else {
                frameQueue.addLast(UsbProtocol.encode(event))
            }
        }
        wakeSignal.trySend(Unit)
    }

    override fun releaseAll() {
        if (_state.value !is ConnectionState.Connected) return
        synchronized(queueLock) {
            pendingDx = 0
            pendingDy = 0
            frameQueue.addLast(UsbProtocol.encodeReleaseAll())
        }
        wakeSignal.trySend(Unit)
    }

    private fun clearQueue() {
        synchronized(queueLock) {
            pendingDx = 0
            pendingDy = 0
            frameQueue.clear()
        }
    }

    private fun closeSocketQuietly(target: Socket) {
        try {
            target.close()
        } catch (_: Exception) {
            // Ignore errors while closing socket.
        }
    }

    companion object {
        private const val TAG = "PadLinkUSB"
        private const val CONNECT_TIMEOUT_MS = 2_000
        private const val SEND_BUFFER_BYTES = 4_096
        private const val IPTOS_LOWDELAY = 0x10
    }
}
