package com.walkalarm.app.core

import java.util.Locale

/**
 * NovaMode: a big landscape counter for studying or chores. It counts up from
 * [startMs] (0 for a plain count-up), or down from it towards 0 and then into
 * overtime. Breaks pause the count and are timed on their own.
 *
 * Times are on a monotonic clock (ms), like the stopwatch.
 */
class NovaSession(
    val startMs: Long = 0,
    val countDown: Boolean = false,
    /** Set while counting; null while on a break (or before the start). */
    var runningSince: Long? = null,
    /** Counted time from earlier stretches. */
    var worked: Long = 0,
    /** Set while on a break. */
    var breakSince: Long? = null,
    /** Breaks finished so far, and their total length. */
    var breaks: Int = 0,
    var breakTotal: Long = 0,
    /** When the session began; null before the start. */
    var begunAt: Long? = null,
    /** What it's for, e.g. "Training"; shown on screen and in the summary. */
    val name: String = "",
    /** How long a break lasts before the alert; 0 means breaks aren't timed. */
    val breakLengthMs: Long = 0,
) {
    val onBreak: Boolean get() = breakSince != null

    fun start(now: Long) {
        if (runningSince == null && breakSince == null) runningSince = now
        if (begunAt == null) begunAt = now
    }

    /** How long NovaMode has been on, breaks included. */
    fun totalOnMs(now: Long): Long = begunAt?.let { (now - it).coerceAtLeast(0) } ?: 0

    /** Time until a countdown reaches zero while counting, or null. */
    fun msToZero(now: Long): Long? =
        if (countDown && runningSince != null && valueMs(now) > 0) valueMs(now) else null

    /** Time actually counted (breaks excluded). */
    fun workedMs(now: Long): Long = worked + (runningSince?.let { (now - it).coerceAtLeast(0) } ?: 0)

    /** The number on screen: counts up from [startMs], or down from it (negative = overtime). */
    fun valueMs(now: Long): Long = if (countDown) startMs - workedMs(now) else startMs + workedMs(now)

    /** Counting down and past zero. */
    fun isOvertime(now: Long): Boolean = countDown && valueMs(now) < 0

    /** 0..1 through a countdown; 0 when counting up. */
    fun progress(now: Long): Double =
        if (!countDown || startMs <= 0) 0.0 else (workedMs(now).toDouble() / startMs).coerceIn(0.0, 1.0)

    fun takeBreak(now: Long) {
        val s = runningSince ?: return
        worked += (now - s).coerceAtLeast(0)
        runningSince = null
        breakSince = now
    }

    fun resume(now: Long) {
        val b = breakSince ?: return
        breakTotal += (now - b).coerceAtLeast(0)
        breaks++
        breakSince = null
        runningSince = now
    }

    /** Length of the current break. */
    fun breakMs(now: Long): Long = breakSince?.let { (now - it).coerceAtLeast(0) } ?: 0

    /** Time left on the current timed break; negative once it's over. Null if not on a timed break. */
    fun breakLeftMs(now: Long): Long? =
        if (onBreak && breakLengthMs > 0) breakLengthMs - breakMs(now) else null

    /** On a timed break that has run out. */
    fun isBreakOver(now: Long): Boolean = (breakLeftMs(now) ?: 1) <= 0

    /** All break time, including a break still going. */
    fun breakTotalMs(now: Long): Long = breakTotal + breakMs(now)

    companion object {
        /**
         * Big display text: "00:00", "25:00", "1:05:09"; overtime as "+02:10".
         * Counting up rounds down; counting down rounds up so it never shows 00:00 early.
         */
        fun text(ms: Long, countDown: Boolean): String {
            if (ms < 0) return "+" + hms((-ms) / 1000)
            val secs = if (countDown) (ms + 999) / 1000 else ms / 1000
            return hms(secs)
        }

        /** "1 h 20 min", "25 min", "40 s": for the summary notification. */
        fun spoken(ms: Long): String {
            val total = ms / 1000
            val h = total / 3600
            val m = (total / 60) % 60
            return when {
                h > 0 && m > 0 -> "$h h $m min"
                h > 0 -> "$h h"
                m > 0 -> "$m min"
                else -> "${total % 60} s"
            }
        }

        /** "5 min 22 s", "1 h 3 s", "40 s": exact to the second, for break time. */
        fun spokenExact(ms: Long): String {
            val total = ms / 1000
            val h = total / 3600
            val m = (total / 60) % 60
            val s = total % 60
            val parts = buildList {
                if (h > 0) add("$h h")
                if (m > 0) add("$m min")
                if (s > 0 || (h == 0L && m == 0L)) add("$s s")
            }
            return parts.joinToString(" ")
        }

        private fun hms(total: Long): String {
            val h = total / 3600
            val m = (total / 60) % 60
            val s = total % 60
            return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
            else String.format(Locale.US, "%02d:%02d", m, s)
        }
    }
}
