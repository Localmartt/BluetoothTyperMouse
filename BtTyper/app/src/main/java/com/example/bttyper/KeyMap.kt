package com.example.bttyper

/** US QWERTY: char -> (modifier byte, HID usage code). Shift modifier = 0x02. */
object KeyMap {
    private const val SHIFT = 0x02
    private const val SHIFTED_DIGITS = "!@#$%^&*()"
    private val plain = mapOf(
        ' ' to 0x2C, '\n' to 0x28, '\t' to 0x2B, '-' to 0x2D, '=' to 0x2E, '[' to 0x2F,
        ']' to 0x30, '\\' to 0x31, ';' to 0x33, '\'' to 0x34, '`' to 0x35, ',' to 0x36,
        '.' to 0x37, '/' to 0x38
    )
    private val shifted = mapOf(
        '_' to 0x2D, '+' to 0x2E, '{' to 0x2F, '}' to 0x30, '|' to 0x31, ':' to 0x33,
        '"' to 0x34, '~' to 0x35, '<' to 0x36, '>' to 0x37, '?' to 0x38
    )

    fun lookup(c: Char): Pair<Int, Int>? = when {
        c in 'a'..'z' -> 0 to (0x04 + (c - 'a'))
        c in 'A'..'Z' -> SHIFT to (0x04 + (c - 'A'))
        c in '1'..'9' -> 0 to (0x1E + (c - '1'))
        c == '0' -> 0 to 0x27
        SHIFTED_DIGITS.indexOf(c) >= 0 -> SHIFT to (0x1E + SHIFTED_DIGITS.indexOf(c))
        plain.containsKey(c) -> 0 to plain.getValue(c)
        shifted.containsKey(c) -> SHIFT to shifted.getValue(c)
        else -> null
    }
}
