package com.padlink.transport.bt

import com.padlink.core.input.KeyMap
import com.padlink.data.OsMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HidDescriptorTest {

    @Test
    fun reportMapIsNonEmpty() {
        assertTrue("REPORT_MAP must not be empty", HidDescriptor.REPORT_MAP.isNotEmpty())
    }

    @Test
    fun collectionsAreBalanced() {
        val map = HidDescriptor.REPORT_MAP
        var depth = 0
        var openCount = 0
        var closeCount = 0
        var index = 0

        while (index < map.size) {
            val prefix = map[index].toInt() and 0xFF
            val dataSize = when (prefix and 0x03) {
                0 -> 0
                1 -> 1
                2 -> 2
                else -> 4
            }
            assertTrue("Truncated HID item at index $index", index + dataSize < map.size)

            when (prefix) {
                0xA1 -> {
                    depth++
                    openCount++
                }

                0xC0 -> {
                    depth--
                    closeCount++
                    assertTrue("Unmatched End Collection at index $index", depth >= 0)
                }
            }
            index += 1 + dataSize
        }

        assertEquals("Descriptor did not end on item boundary", map.size, index)
        assertEquals("Collection depth must return to 0", 0, depth)
        assertEquals("Open/close collection counts must match", openCount, closeCount)
        assertEquals(4, openCount) // Keyboard app, Mouse app, Mouse physical, Consumer app
    }

    @Test
    fun declaresExpectedKeyboardMouseAndConsumerReportIds() {
        val map = HidDescriptor.REPORT_MAP
        val reportIds = mutableListOf<Int>()
        val usages = mutableListOf<Int>()
        var index = 0

        while (index < map.size) {
            val prefix = map[index].toInt() and 0xFF
            val dataSize = when (prefix and 0x03) {
                0 -> 0
                1 -> 1
                2 -> 2
                else -> 4
            }
            if (prefix == 0x85 && dataSize == 1) {
                reportIds.add(map[index + 1].toInt() and 0xFF)
            } else if (prefix == 0x09 && dataSize == 1) {
                usages.add(map[index + 1].toInt() and 0xFF)
            }
            index += 1 + dataSize
        }

        assertEquals(1, HidDescriptor.KEYBOARD_ID)
        assertEquals(2, HidDescriptor.MOUSE_ID)
        assertEquals(3, HidDescriptor.CONSUMER_ID)
        assertEquals(
            listOf(HidDescriptor.KEYBOARD_ID, HidDescriptor.MOUSE_ID, HidDescriptor.CONSUMER_ID),
            reportIds
        )
        assertTrue("Missing keyboard usage (0x06)", usages.contains(0x06))
        assertTrue("Missing mouse usage (0x02)", usages.contains(0x02))
        assertTrue("Missing consumer control usage (0x01)", usages.contains(0x01))
        assertTrue("Missing Play/Pause (0xCD)", usages.contains(0xCD))
        assertTrue("Missing Next Track (0xB5)", usages.contains(0xB5))
        assertTrue("Missing Prev Track (0xB6)", usages.contains(0xB6))
        assertTrue("Missing Volume Up (0xE9)", usages.contains(0xE9))
        assertTrue("Missing Volume Down (0xEA)", usages.contains(0xEA))
        assertTrue("Missing Mute (0xE2)", usages.contains(0xE2))
        // Sanity check OS enum exists
        assertEquals(3, OsMode.entries.size)
        assertTrue(KeyMap.KEY_ESC > 0)
    }
}
