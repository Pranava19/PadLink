package com.padlink.core.transport

sealed class ConnectionState {
    data class Unavailable(val reason: String) : ConnectionState()
    data object Idle : ConnectionState()
    data object Connecting : ConnectionState()
    data class Connected(val label: String) : ConnectionState()
}
