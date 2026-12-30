package com.padlink

import com.padlink.core.input.InputEvent
import com.padlink.core.input.KeyMap
import com.padlink.transport.usb.UsbProtocol
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class UsbProtocolTest {

    @Test
    fun mouseMoveEncodingAndRoundTrip() {
        val positive = InputEvent.MouseMove(dx = 258, dy = 12)
        val posFrame = UsbProtocol.encode(positive)
        assertEquals(UsbProtocol.FRAME_SIZE, posFrame.size)
        assertArrayEquals(
            byteArrayOf(UsbProtocol.TYPE_MOUSE_MOVE, 0x01, 0x02, 0x00, 0x0C),
            posFrame
        )
        assertEquals(positive, decodeFrame(posFrame))

        val negative = InputEvent.MouseMove(dx = -50, dy = -300)
        val negFrame = UsbProtocol.encode(negative)
        assertEquals(UsbProtocol.FRAME_SIZE, negFrame.size)
        assertEquals(negative, decodeFrame(negFrame))
    }

    @Test
    fun mouseMoveClampsToSignedInt16() {
        val clampedHigh = UsbProtocol.encode(InputEvent.MouseMove(dx = 50_000, dy = -50_000))
        assertEquals(
            InputEvent.MouseMove(dx = Short.MAX_VALUE.toInt(), dy = Short.MIN_VALUE.toInt()),
            decodeFrame(clampedHigh)
        )
    }

    @Test
    fun mouseButtonEncodingAndRoundTrip() {
        val leftDown = InputEvent.MouseButton(button = 1, down = true)
        val leftDownFrame = UsbProtocol.encode(leftDown)
        assertArrayEquals(
            byteArrayOf(UsbProtocol.TYPE_MOUSE_BUTTON, 0x01, 0x01, 0x00, 0x00),
            leftDownFrame
        )
        assertEquals(leftDown, decodeFrame(leftDownFrame))

        val rightUp = InputEvent.MouseButton(button = 2, down = false)
        val rightUpFrame = UsbProtocol.encode(rightUp)
        assertArrayEquals(
            byteArrayOf(UsbProtocol.TYPE_MOUSE_BUTTON, 0x02, 0x00, 0x00, 0x00),
            rightUpFrame
        )
        assertEquals(rightUp, decodeFrame(rightUpFrame))
    }

    @Test
    fun scrollEncodingAndRoundTrip() {
        val down = InputEvent.Scroll(dy = -3)
        val downFrame = UsbProtocol.encode(down)
        assertArrayEquals(
            byteArrayOf(UsbProtocol.TYPE_SCROLL, 0xFF.toByte(), 0xFD.toByte(), 0x00, 0x00),
            downFrame
        )
        assertEquals(down, decodeFrame(downFrame))

        val up = InputEvent.Scroll(dy = 120)
        val upFrame = UsbProtocol.encode(up)
        assertArrayEquals(
            byteArrayOf(UsbProtocol.TYPE_SCROLL, 0x00, 0x78, 0x00, 0x00),
            upFrame
        )
        assertEquals(up, decodeFrame(upFrame))
    }

    @Test
    fun keyTapEncodingAndRoundTrip() {
        val event = InputEvent.KeyTap(
            usage = KeyMap.KEY_DELETE,
            modifiers = KeyMap.MOD_LCTRL or KeyMap.MOD_LALT
        )
        val frame = UsbProtocol.encode(event)
        assertArrayEquals(
            byteArrayOf(
                UsbProtocol.TYPE_KEY_TAP,
                KeyMap.KEY_DELETE.toByte(),
                (KeyMap.MOD_LCTRL or KeyMap.MOD_LALT).toByte(),
                0x00,
                0x00
            ),
            frame
        )
        assertEquals(event, decodeFrame(frame))
    }

    @Test
    fun keyAndModifierEncodingMatchFrameLayout() {
        val keyDown = InputEvent.Key(usage = 0x04, down = true, modifiers = KeyMap.MOD_LSHIFT)
        val keyFrame = UsbProtocol.encode(keyDown)
        assertArrayEquals(
            byteArrayOf(UsbProtocol.TYPE_KEY, 0x04, KeyMap.MOD_LSHIFT.toByte(), 0x01, 0x00),
            keyFrame
        )
        assertEquals(keyDown, decodeFrame(keyFrame))

        val modDown = InputEvent.Modifier(mask = KeyMap.MOD_LMETA, down = true)
        val modFrame = UsbProtocol.encode(modDown)
        assertArrayEquals(
            byteArrayOf(UsbProtocol.TYPE_KEY, 0x00, KeyMap.MOD_LMETA.toByte(), 0x01, 0x00),
            modFrame
        )
    }

    @Test
    fun releaseAllEncodingMatchesFrameLayout() {
        assertArrayEquals(
            byteArrayOf(UsbProtocol.TYPE_RELEASE_ALL, 0x00, 0x00, 0x00, 0x00),
            UsbProtocol.encodeReleaseAll()
        )
    }

    // Mirrors tools/windows_listener/padlink_listener.py big-endian unpacking.
    private fun decodeFrame(frame: ByteArray): InputEvent {
        assertEquals(UsbProtocol.FRAME_SIZE, frame.size)
        return when (frame[0]) {
            UsbProtocol.TYPE_MOUSE_MOVE -> {
                val dx = readInt16BE(frame, 1)
                val dy = readInt16BE(frame, 3)
                InputEvent.MouseMove(dx = dx, dy = dy)
            }

            UsbProtocol.TYPE_MOUSE_BUTTON -> {
                InputEvent.MouseButton(
                    button = frame[1].toInt() and 0xFF,
                    down = frame[2].toInt() != 0
                )
            }

            UsbProtocol.TYPE_SCROLL -> {
                InputEvent.Scroll(dy = readInt16BE(frame, 1))
            }

            UsbProtocol.TYPE_KEY_TAP -> {
                InputEvent.KeyTap(
                    usage = frame[1].toInt() and 0xFF,
                    modifiers = frame[2].toInt() and 0xFF
                )
            }

            UsbProtocol.TYPE_KEY -> {
                InputEvent.Key(
                    usage = frame[1].toInt() and 0xFF,
                    modifiers = frame[2].toInt() and 0xFF,
                    down = frame[3].toInt() != 0
                )
            }

            else -> throw AssertionError("Unexpected frame type: 0x${(frame[0].toInt() and 0xFF).toString(16)}")
        }
    }

    private fun readInt16BE(bytes: ByteArray, offset: Int): Int {
        val high = (bytes[offset].toInt() and 0xFF) shl 8
        val low = bytes[offset + 1].toInt() and 0xFF
        return (high or low).toShort().toInt()
    }
}
