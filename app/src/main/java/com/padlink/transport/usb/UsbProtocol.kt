package com.padlink.transport.usb

import com.padlink.core.input.InputEvent

object UsbProtocol {
    const val DEFAULT_HOST: String = "127.0.0.1"
    const val DEFAULT_PORT: Int = 5555
    const val FRAME_SIZE: Int = 5

    const val TYPE_MOUSE_MOVE: Byte = 0x01
    const val TYPE_MOUSE_BUTTON: Byte = 0x02
    const val TYPE_SCROLL: Byte = 0x03
    const val TYPE_KEY_TAP: Byte = 0x04
    const val TYPE_KEY: Byte = 0x05
    const val TYPE_RELEASE_ALL: Byte = 0x06

    fun encode(event: InputEvent): ByteArray {
        return when (event) {
            is InputEvent.MouseMove -> {
                val dx = event.dx.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                val dy = event.dy.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                byteArrayOf(
                    TYPE_MOUSE_MOVE,
                    ((dx shr 8) and 0xFF).toByte(),
                    (dx and 0xFF).toByte(),
                    ((dy shr 8) and 0xFF).toByte(),
                    (dy and 0xFF).toByte()
                )
            }

            is InputEvent.MouseButton -> {
                byteArrayOf(
                    TYPE_MOUSE_BUTTON,
                    (event.button and 0xFF).toByte(),
                    if (event.down) 1 else 0,
                    0,
                    0
                )
            }

            is InputEvent.Scroll -> {
                val dy = event.dy.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                byteArrayOf(
                    TYPE_SCROLL,
                    ((dy shr 8) and 0xFF).toByte(),
                    (dy and 0xFF).toByte(),
                    0,
                    0
                )
            }

            is InputEvent.KeyTap -> {
                byteArrayOf(
                    TYPE_KEY_TAP,
                    (event.usage and 0xFF).toByte(),
                    (event.modifiers and 0xFF).toByte(),
                    0,
                    0
                )
            }

            is InputEvent.Key -> {
                byteArrayOf(
                    TYPE_KEY,
                    (event.usage and 0xFF).toByte(),
                    (event.modifiers and 0xFF).toByte(),
                    if (event.down) 1 else 0,
                    0
                )
            }

            is InputEvent.Modifier -> {
                byteArrayOf(
                    TYPE_KEY,
                    0,
                    (event.mask and 0xFF).toByte(),
                    if (event.down) 1 else 0,
                    0
                )
            }
        }
    }

    fun encodeReleaseAll(): ByteArray {
        return byteArrayOf(TYPE_RELEASE_ALL, 0, 0, 0, 0)
    }
}
