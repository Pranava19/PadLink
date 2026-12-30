package com.padlink.core.transport

import com.padlink.core.input.InputEvent
import kotlinx.coroutines.flow.StateFlow

interface InputTransport {
    val state: StateFlow<ConnectionState>
    suspend fun start()
    fun stop()
    fun send(event: InputEvent)
    fun releaseAll()
}
