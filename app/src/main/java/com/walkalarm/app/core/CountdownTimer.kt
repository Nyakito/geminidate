package com.walkalarm.app.core

/** Countdown on a wall clock (ms), so it can be rebuilt after a reboot. */
class CountdownTimer(
    var state: State = State.IDLE,
    var durationMs: Long = 0,
    /** End time while running. */
    var endAt: Long = 0,
    /** Time left while paused. */
    var pausedLeft: Long = 0,
) {
    enum class State { IDLE, RUNNING, PAUSED }

    fun start(durationMs: Long, now: Long) {
        require(durationMs > 0)
        this.durationMs = durationMs
        endAt = now + durationMs
        state = State.RUNNING
    }

    fun pause(now: Long) {
        if (state != State.RUNNING) return
        pausedLeft = (endAt - now).coerceAtLeast(0)
        state = State.PAUSED
    }

    fun resume(now: Long) {
        if (state != State.PAUSED) return
        endAt = now + pausedLeft
        state = State.RUNNING
    }

    fun cancel() {
        state = State.IDLE
        endAt = 0
        pausedLeft = 0
    }

    fun remaining(now: Long): Long = when (state) {
        State.RUNNING -> (endAt - now).coerceAtLeast(0)
        State.PAUSED -> pausedLeft
        State.IDLE -> durationMs
    }

    fun isDone(now: Long): Boolean = state == State.RUNNING && now >= endAt

    /** 0 at the start, 1 when finished. */
    fun progress(now: Long): Double =
        if (durationMs <= 0) 0.0 else (1.0 - remaining(now).toDouble() / durationMs).coerceIn(0.0, 1.0)
}
