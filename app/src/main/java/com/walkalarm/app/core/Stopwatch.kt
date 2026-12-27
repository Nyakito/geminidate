package com.walkalarm.app.core

/**
 * Stopwatch on a monotonic clock (ms). [startedAt] is set while running;
 * [accumulated] holds time from earlier runs. [laps] are lap end totals.
 */
class Stopwatch(
    var startedAt: Long? = null,
    var accumulated: Long = 0,
    laps: List<Long> = emptyList(),
) {
    private val lapTotals = laps.toMutableList()

    val isRunning: Boolean get() = startedAt != null
    val isReset: Boolean get() = !isRunning && accumulated == 0L && lapTotals.isEmpty()

    fun elapsed(now: Long): Long = accumulated + (startedAt?.let { (now - it).coerceAtLeast(0) } ?: 0)

    fun start(now: Long) {
        if (startedAt == null) startedAt = now
    }

    fun pause(now: Long) {
        val s = startedAt ?: return
        accumulated += (now - s).coerceAtLeast(0)
        startedAt = null
    }

    fun lap(now: Long) {
        if (isRunning) lapTotals.add(elapsed(now))
    }

    fun reset() {
        startedAt = null
        accumulated = 0
        lapTotals.clear()
    }

    /** Lap end totals, oldest first. */
    val laps: List<Long> get() = lapTotals.toList()

    /** Each lap's own duration, oldest first. */
    val lapDurations: List<Long>
        get() = lapTotals.mapIndexed { i, t -> t - (if (i == 0) 0 else lapTotals[i - 1]) }

    /** The running lap's duration so far. */
    fun currentLap(now: Long): Long = elapsed(now) - (lapTotals.lastOrNull() ?: 0)
}
