package com.walkalarm.app.core

/**
 * Alarm loudness from 0 to 1. Falls while walking, rises while still,
 * and only ever goes up from button presses.
 */
class Loudness(start: Double = Tuning.LOUD_START) {

    var level: Double = start.coerceIn(0.0, Tuning.LOUD_MAX)
        private set

    /** Advance by [dtSeconds]. */
    fun tick(dtSeconds: Double, walking: Boolean) {
        level = if (walking) {
            if (level <= Tuning.LOUD_MIN_WHILE_WALKING) level
            else (level - Tuning.LOUD_FALL_PER_S * dtSeconds).coerceAtLeast(Tuning.LOUD_MIN_WHILE_WALKING)
        } else {
            (level + Tuning.LOUD_RISE_PER_S * dtSeconds).coerceAtMost(Tuning.LOUD_MAX)
        }
    }

    /** A volume button was pressed: louder, never quieter. */
    fun boost() {
        level = (level + Tuning.LOUD_BUTTON_BOOST).coerceAtMost(Tuning.LOUD_MAX)
    }

    /** What to pass to the player. Squared so changes sound gradual. */
    val playerVolume: Float get() = (level * level).toFloat()
}
