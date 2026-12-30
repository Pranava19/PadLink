package com.padlink

import com.padlink.transport.bt.HidDescriptor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HidDescriptorTest {

    @Test
    fun reportMapIsNonEmpty() {
        assertTrue("REPORT_MAP must not be empty", HidDescriptor.REPORT_MAP.isNotEmpty())
        assertEquals(119, HidDescriptor.REPORT_MAP.size)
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
        assertEquals(3, openCount) // Keyboard app, Mouse app, Mouse physical
    }

    @Test
    fun declaresExpectedKeyboardAndMouseReportIds() {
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
        assertTrue("Missing keyboard Report ID", reportIds.contains(HidDescriptor.KEYBOARD_ID))
        assertTrue("Missing mouse Report ID", reportIds.contains(HidDescriptor.MOUSE_ID))
        assertEquals(listOf(HidDescriptor.KEYBOARD_ID, HidDescriptor.MOUSE_ID), reportIds)
        assertTrue("Missing keyboard usage (0x06)", usages.contains(0x06))
        assertTrue("Missing mouse usage (0x02)", usages.contains(0x02))
    }
}
