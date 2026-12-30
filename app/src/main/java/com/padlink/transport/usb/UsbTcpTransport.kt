package com.padlink.transport.usb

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

    @Volatile
    private var socket: Socket? = null

    @Volatile
    private var writerJob: Job? = null

    @Volatile
    private var outChannel: Channel<ByteArray> = Channel(Channel.UNLIMITED)

    override suspend fun start() {
        stop()
        _state.value = ConnectionState.Connecting

        val channel = Channel<ByteArray>(Channel.UNLIMITED)
        outChannel = channel

        val connectedSocket = try {
            withContext(Dispatchers.IO) {
                Socket().apply {
                    tcpNoDelay = true
                    connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
                }
            }
        } catch (_: IOException) {
            channel.close()
            _state.value = ConnectionState.Unavailable("USB listener not reachable")
            return
        } catch (e: Exception) {
            channel.close()
            _state.value = ConnectionState.Unavailable(e.message ?: "USB connection failed")
            return
        }

        socket = connectedSocket
        _state.value = ConnectionState.Connected("USB ($host:$port)")

        writerJob = scope.launch {
            try {
                val out = connectedSocket.getOutputStream()
                for (frame in channel) {
                    out.write(frame)
                    out.flush()
                }
            } catch (_: IOException) {
                if (socket === connectedSocket) {
                    closeSocketQuietly(connectedSocket)
                    socket = null
                    _state.value = ConnectionState.Unavailable("USB connection lost")
                }
            } catch (_: Exception) {
                if (socket === connectedSocket) {
                    closeSocketQuietly(connectedSocket)
                    socket = null
                    _state.value = ConnectionState.Unavailable("USB write error")
                }
            } finally {
                channel.close()
            }
        }
    }

    fun reconnect() {
        scope.launch { start() }
    }

    override fun stop() {
        val prevJob = writerJob
        val prevSocket = socket
        val prevChannel = outChannel
        writerJob = null
        socket = null

        prevChannel.close()
        prevJob?.cancel()
        if (prevSocket != null) {
            closeSocketQuietly(prevSocket)
        }
        _state.value = ConnectionState.Idle
    }

    override fun send(event: InputEvent) {
        if (_state.value !is ConnectionState.Connected) return
        outChannel.trySend(UsbProtocol.encode(event))
    }

    override fun releaseAll() {
        if (_state.value !is ConnectionState.Connected) return
        outChannel.trySend(UsbProtocol.encodeReleaseAll())
    }

    private fun closeSocketQuietly(target: Socket) {
        try {
            target.close()
        } catch (_: Exception) {
            // Ignore errors while closing socket.
        }
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 2_000
    }
}
