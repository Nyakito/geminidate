package com.walkalarm.app.core

/** Digits that shift in from the right, like a microwave keypad. */
class KeypadEntry(private val maxDigits: Int) {

    private val buf = StringBuilder()

    val isEmpty: Boolean get() = buf.isEmpty()

    /** All digits, left-padded with zeros to [maxDigits]. */
    val padded: String get() = buf.toString().padStart(maxDigits, '0')

    fun press(key: String) {
        when (key) {
            "<" -> if (buf.isNotEmpty()) buf.deleteCharAt(buf.length - 1)
            else -> for (c in key) {
                if (!c.isDigit()) continue
                if (buf.isEmpty() && c == '0') continue // leading zeros add nothing
                if (buf.length < maxDigits) buf.append(c)
            }
        }
    }

    fun clear() = buf.clear()

    /** Splits [padded] into pairs: "013000" -> [1, 30, 0]. */
    fun pairs(): List<Int> = padded.chunked(2).map { it.toInt() }

    companion object {
        /** Timer: HHMMSS to milliseconds, normalised, so 90 s means 1:30. */
        fun timerMillis(e: KeypadEntry): Long {
            val (h, m, s) = e.pairs()
            return ((h * 3600L) + (m * 60L) + s) * 1000L
        }

        /** Alarm: HHMM to (hour, minute) in 24 h, or null if impossible. */
        fun alarmTime(e: KeypadEntry, twelveHour: Boolean, pm: Boolean): Pair<Int, Int>? {
            val (h, m) = e.pairs()
            if (m > 59) return null
            return if (twelveHour) {
                if (h !in 1..12) return null
                val h24 = (h % 12) + if (pm) 12 else 0
                h24 to m
            } else {
                if (h > 23) return null
                h to m
            }
        }
    }
}
