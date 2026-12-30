package com.padlink.core.input

data class KeyStroke(val usage: Int, val shift: Boolean = false)

object KeyMap {
    const val MOD_LCTRL: Int = 0x01
    const val MOD_LSHIFT: Int = 0x02
    const val MOD_LALT: Int = 0x04
    const val MOD_LMETA: Int = 0x08

    const val KEY_ENTER: Int = 0x28
    const val KEY_ESC: Int = 0x29
    const val KEY_BACKSPACE: Int = 0x2A
    const val KEY_TAB: Int = 0x2B
    const val KEY_SPACE: Int = 0x2C
    const val KEY_RIGHT: Int = 0x4F
    const val KEY_LEFT: Int = 0x50
    const val KEY_DOWN: Int = 0x51
    const val KEY_UP: Int = 0x52

    const val KEY_PRINT_SCREEN: Int = 0x46
    const val KEY_HOME: Int = 0x4A
    const val KEY_PAGE_UP: Int = 0x4B
    const val KEY_DELETE: Int = 0x4C
    const val KEY_END: Int = 0x4D
    const val KEY_PAGE_DOWN: Int = 0x4E

    const val KEY_F1: Int = 0x3A
    const val KEY_F2: Int = 0x3B
    const val KEY_F3: Int = 0x3C
    const val KEY_F4: Int = 0x3D
    const val KEY_F5: Int = 0x3E
    const val KEY_F6: Int = 0x3F
    const val KEY_F7: Int = 0x40
    const val KEY_F8: Int = 0x41
    const val KEY_F9: Int = 0x42
    const val KEY_F10: Int = 0x43
    const val KEY_F11: Int = 0x44
    const val KEY_F12: Int = 0x45

    private val specialChars: Map<Char, KeyStroke> = mapOf(
        '\n' to KeyStroke(KEY_ENTER, false),
        '\r' to KeyStroke(KEY_ENTER, false),
        '\b' to KeyStroke(KEY_BACKSPACE, false),
        '\t' to KeyStroke(KEY_TAB, false),
        ' ' to KeyStroke(KEY_SPACE, false),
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

    fun charToStroke(c: Char): KeyStroke? {
        return when (c) {
            in 'a'..'z' -> KeyStroke(0x04 + (c - 'a'), false)
            in 'A'..'Z' -> KeyStroke(0x04 + (c - 'A'), true)
            in '1'..'9' -> KeyStroke(0x1E + (c - '1'), false)
            '0' -> KeyStroke(0x27, false)
            else -> specialChars[c]
        }
    }
}
