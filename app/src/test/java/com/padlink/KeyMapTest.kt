package com.padlink

import com.padlink.core.input.KeyMap
import com.padlink.core.input.KeyStroke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyMapTest {

    @Test
    fun lowercaseLettersMapWithoutShift() {
        for (c in 'a'..'z') {
            val stroke = KeyMap.charToStroke(c)
            assertNotNull("Missing mapping for '$c'", stroke)
            assertEquals(0x04 + (c - 'a'), stroke!!.usage)
            assertFalse("'$c' should not require shift", stroke.shift)
        }
    }

    @Test
    fun uppercaseLettersMapWithShift() {
        for (c in 'A'..'Z') {
            val stroke = KeyMap.charToStroke(c)
            assertNotNull("Missing mapping for '$c'", stroke)
            assertEquals(0x04 + (c - 'A'), stroke!!.usage)
            assertTrue("'$c' should require shift", stroke.shift)
            val modifiers = if (stroke.shift) KeyMap.MOD_LSHIFT else 0
            assertEquals(KeyMap.MOD_LSHIFT, modifiers)
        }
    }

    @Test
    fun digitsMapCorrectly() {
        for (c in '1'..'9') {
            val stroke = KeyMap.charToStroke(c)
            assertNotNull("Missing mapping for '$c'", stroke)
            assertEquals(0x1E + (c - '1'), stroke!!.usage)
            assertFalse(stroke.shift)
        }
        val zero = KeyMap.charToStroke('0')
        assertEquals(KeyStroke(0x27, false), zero)
    }

    @Test
    fun whitespaceAndControlCharactersMapCorrectly() {
        assertEquals(KeyStroke(KeyMap.KEY_SPACE, false), KeyMap.charToStroke(' '))
        assertEquals(KeyStroke(KeyMap.KEY_ENTER, false), KeyMap.charToStroke('\n'))
        assertEquals(KeyStroke(KeyMap.KEY_ENTER, false), KeyMap.charToStroke('\r'))
        assertEquals(KeyStroke(KeyMap.KEY_TAB, false), KeyMap.charToStroke('\t'))
        assertEquals(KeyStroke(KeyMap.KEY_BACKSPACE, false), KeyMap.charToStroke('\b'))
    }

    @Test
    fun commonSymbolsMapCorrectly() {
        val expected = mapOf(
            '!' to KeyStroke(0x1E, true),
            '@' to KeyStroke(0x1F, true),
            '#' to KeyStroke(0x20, true),
            '$' to KeyStroke(0x21, true),
            '%' to KeyStroke(0x22, true),
            '^' to KeyStroke(0x23, true),
            '&' to KeyStroke(0x24, true),
            '*' to KeyStroke(0x25, true),
            '(' to KeyStroke(0x26, true),
            ')' to KeyStroke(0x27, true),
            '-' to KeyStroke(0x2D, false),
            '_' to KeyStroke(0x2D, true),
            '=' to KeyStroke(0x2E, false),
            '+' to KeyStroke(0x2E, true),
            '[' to KeyStroke(0x2F, false),
            '{' to KeyStroke(0x2F, true),
            ']' to KeyStroke(0x30, false),
            '}' to KeyStroke(0x30, true),
            '\\' to KeyStroke(0x31, false),
            '|' to KeyStroke(0x31, true),
            ';' to KeyStroke(0x33, false),
            ':' to KeyStroke(0x33, true),
            '\'' to KeyStroke(0x34, false),
            '"' to KeyStroke(0x34, true),
            '`' to KeyStroke(0x35, false),
            '~' to KeyStroke(0x35, true),
            ',' to KeyStroke(0x36, false),
            '<' to KeyStroke(0x36, true),
            '.' to KeyStroke(0x37, false),
            '>' to KeyStroke(0x37, true),
            '/' to KeyStroke(0x38, false),
            '?' to KeyStroke(0x38, true)
        )
        for ((ch, stroke) in expected) {
            assertEquals("Mismatch for symbol '$ch'", stroke, KeyMap.charToStroke(ch))
        }
    }

    @Test
    fun unsupportedCharacterReturnsNull() {
        assertNull(KeyMap.charToStroke('€'))
        assertNull(KeyMap.charToStroke('Ω'))
    }

    @Test
    fun navigationAndFunctionConstantsMatchUsbHidSpec() {
        assertEquals(0x4A, KeyMap.KEY_HOME)
        assertEquals(0x4B, KeyMap.KEY_PAGE_UP)
        assertEquals(0x4C, KeyMap.KEY_DELETE)
        assertEquals(0x4D, KeyMap.KEY_END)
        assertEquals(0x4E, KeyMap.KEY_PAGE_DOWN)

        assertEquals(0x3A, KeyMap.KEY_F1)
        assertEquals(0x3B, KeyMap.KEY_F2)
        assertEquals(0x3C, KeyMap.KEY_F3)
        assertEquals(0x3D, KeyMap.KEY_F4)
        assertEquals(0x3E, KeyMap.KEY_F5)
        assertEquals(0x3F, KeyMap.KEY_F6)
        assertEquals(0x40, KeyMap.KEY_F7)
        assertEquals(0x41, KeyMap.KEY_F8)
        assertEquals(0x42, KeyMap.KEY_F9)
        assertEquals(0x43, KeyMap.KEY_F10)
        assertEquals(0x44, KeyMap.KEY_F11)
        assertEquals(0x45, KeyMap.KEY_F12)
    }

    @Test
    fun modifierMasksAndCoreKeysMatchUsbHidSpec() {
        assertEquals(0x01, KeyMap.MOD_LCTRL)
        assertEquals(0x02, KeyMap.MOD_LSHIFT)
        assertEquals(0x04, KeyMap.MOD_LALT)
        assertEquals(0x08, KeyMap.MOD_LMETA)

        assertEquals(0x28, KeyMap.KEY_ENTER)
        assertEquals(0x29, KeyMap.KEY_ESC)
        assertEquals(0x2A, KeyMap.KEY_BACKSPACE)
        assertEquals(0x2B, KeyMap.KEY_TAB)
        assertEquals(0x2C, KeyMap.KEY_SPACE)
        assertEquals(0x4F, KeyMap.KEY_RIGHT)
        assertEquals(0x50, KeyMap.KEY_LEFT)
        assertEquals(0x51, KeyMap.KEY_DOWN)
        assertEquals(0x52, KeyMap.KEY_UP)
    }
}
