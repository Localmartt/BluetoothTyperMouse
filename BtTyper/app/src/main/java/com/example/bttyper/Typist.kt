package com.example.bttyper

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlin.random.Random

/** Types text through the HID keyboard with human-like timing. */
class Typist(private val kb: HidKeyboard) {
    @Volatile var wpm = 60
    @Volatile var typos = true
    @Volatile var specialDelay = true

    private val rows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
    private val BACKSPACE = 0x2A

    private suspend fun gap() {
        val base = 12000.0 / wpm                       // ms per character (5 chars = 1 word)
        val ms = (base * (0.75 + Random.nextDouble() * 0.5)).toLong() - 25
        delay(maxOf(ms, 5L))
    }

    private suspend fun press(mod: Int, code: Int) {
        kb.send(mod, code)
        delay(25)
        kb.release()
    }

    private fun isSpecial(c: Char) = !c.isLetterOrDigit() && !c.isWhitespace()

    private suspend fun typeChar(c: Char) {
        val k = KeyMap.lookup(c) ?: return
        if (specialDelay && isSpecial(c)) delay(Random.nextLong(120, 320)) // hesitate on symbols
        press(k.first, k.second)
        gap()
        if (specialDelay && isSpecial(c)) delay(Random.nextLong(40, 140))
    }

    /** A neighbouring key on the same keyboard row, keeps the original case. */
    private fun wrongKey(c: Char): Char {
        val lower = c.lowercaseChar()
        val row = rows.firstOrNull { it.indexOf(lower) >= 0 } ?: return c
        val i = row.indexOf(lower)
        val options = listOfNotNull(row.getOrNull(i - 1), row.getOrNull(i + 1))
        val w = options.random()
        return if (c.isUpperCase()) w.uppercaseChar() else w
    }

    private fun nextInterval() = Random.nextInt(30, 41)   // words between mistakes

    suspend fun run(text: String, onProgress: (Int) -> Unit) {
        var i = 0
        var wordsLeft = nextInterval()
        var typoAt = -1
        while (i < text.length) {
            currentCoroutineContext().ensureActive()
            val ch = text[i]
            if (ch == '\r') { i++; continue }

            // Count words; when the countdown ends, plan a typo inside this word.
            if (typos && typoAt < 0 && ch.isLetter() && (i == 0 || !text[i - 1].isLetter())) {
                wordsLeft--
                if (wordsLeft <= 0) {
                    var end = i
                    while (end < text.length && text[end].isLetter()) end++
                    val len = end - i
                    if (len >= 4) {                      // too-short words are skipped, next one is used
                        typoAt = i + Random.nextInt(1, len - 1)
                        wordsLeft = nextInterval()
                    }
                }
            }

            if (i == typoAt) {
                typoAt = -1
                typeChar(wrongKey(ch))                   // the mistake
                var extra = 0
                val more = Random.nextInt(0, 3)          // sometimes keeps typing before noticing
                while (extra < more && i + 1 + extra < text.length && text[i + 1 + extra].isLetter()) {
                    typeChar(text[i + 1 + extra]); extra++
                }
                delay(Random.nextLong(300, 650))          // "oops" pause
                repeat(extra + 1) {
                    press(0, BACKSPACE)
                    delay(Random.nextLong(70, 150))
                }
                delay(Random.nextLong(100, 250))
                continue                                  // now type the correct letter (same i)
            }

            typeChar(ch)
            i++
            onProgress(i)
        }
    }
}
