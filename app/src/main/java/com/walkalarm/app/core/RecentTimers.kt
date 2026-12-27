package com.walkalarm.app.core

/** The last few timer durations used, newest first, without repeats. */
object RecentTimers {
    const val MAX = 5

    fun add(recent: List<Long>, durationMs: Long, max: Int = MAX): List<Long> =
        if (durationMs <= 0) recent
        else (listOf(durationMs) + recent.filter { it != durationMs }).take(max)

    fun remove(recent: List<Long>, durationMs: Long): List<Long> = recent.filter { it != durationMs }

    fun encode(recent: List<Long>): String = recent.joinToString(",")

    fun decode(s: String?): List<Long> =
        s.orEmpty().split(',').mapNotNull { it.toLongOrNull() }.filter { it > 0 }.distinct().take(MAX)
}
