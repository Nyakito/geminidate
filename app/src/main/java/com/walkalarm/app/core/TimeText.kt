package com.walkalarm.app.core

import java.util.Locale

/** Text for the dot-matrix displays. */
object TimeText {

    /** Countdown: rounds UP, so it never shows 00:00 while time is left. "05:00", "1:05:00". */
    fun countdown(ms: Long): String {
        val total = (ms.coerceAtLeast(0) + 999) / 1000
        val h = total / 3600
        val m = (total / 60) % 60
        val s = total % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.US, "%02d:%02d", m, s)
    }

    /** Stopwatch: rounds DOWN. "01:02.34", or "1:02:03" past an hour. */
    fun stopwatch(ms: Long): String {
        val t = ms.coerceAtLeast(0)
        val h = t / 3_600_000
        val m = (t / 60_000) % 60
        val s = (t / 1000) % 60
        val cs = (t / 10) % 100
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.US, "%02d:%02d.%02d", m, s, cs)
    }

    /** Time since a timer finished: "-00:12". */
    fun overdue(ms: Long): String {
        val total = ms.coerceAtLeast(0) / 1000
        val h = total / 3600
        val m = (total / 60) % 60
        val s = total % 60
        return if (h > 0) String.format(Locale.US, "-%d:%02d:%02d", h, m, s)
        else String.format(Locale.US, "-%02d:%02d", m, s)
    }

    /** Keypad timer entry: "013000" -> "01:30:00". */
    fun entryHms(padded6: String): String =
        "${padded6.substring(0, 2)}:${padded6.substring(2, 4)}:${padded6.substring(4, 6)}"

    /** Keypad alarm entry: "0730" -> "07:30". */
    fun entryHm(padded4: String): String = "${padded4.substring(0, 2)}:${padded4.substring(2, 4)}"

    /** Offset from local time, in minutes: "SAME TIME", "+1H", "-5H 30M". */
    fun offset(minutes: Int): String {
        if (minutes == 0) return "SAME TIME"
        val sign = if (minutes > 0) "+" else "-"
        val a = kotlin.math.abs(minutes)
        val h = a / 60
        val m = a % 60
        return when {
            m == 0 -> "$sign${h}H"
            h == 0 -> "$sign${m}M"
            else -> "$sign${h}H ${m}M"
        }
    }
}
