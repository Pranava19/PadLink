package com.padlink.core.input

sealed interface InputEvent {
    data class MouseMove(val dx: Int, val dy: Int) : InputEvent
    data class MouseButton(val button: Int, val down: Boolean) : InputEvent
    data class Scroll(val dy: Int, val dx: Int = 0) : InputEvent
    data class KeyTap(val usage: Int, val modifiers: Int = 0) : InputEvent
    data class Key(val usage: Int, val down: Boolean, val modifiers: Int = 0) : InputEvent
    data class Modifier(val mask: Int, val down: Boolean) : InputEvent
    data class ConsumerTap(val mask: Int) : InputEvent
}
