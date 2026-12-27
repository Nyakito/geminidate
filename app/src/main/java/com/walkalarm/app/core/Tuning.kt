package com.walkalarm.app.core

/**
 * Every tunable value for step detection and loudness, in one place.
 * Change these, re-run the unit tests, and reinstall.
 */
object Tuning {
    // ---- Distance ----
    const val METRES_PER_STEP = 0.65
    const val TARGET_METRES = 50.0
    /** 50 m / 0.65 m, rounded up: 77 steps. */
    val STEPS_NEEDED: Int = kotlin.math.ceil(TARGET_METRES / METRES_PER_STEP).toInt()

    // ---- Signal ----
    /** Time constant of the gravity low-pass filter, seconds. */
    const val GRAVITY_TAU_S = 1.0
    /** Time constant of the smoothing filter on the step signal, seconds. */
    const val SMOOTH_TAU_S = 0.05

    // ---- Step peak ----
    /** A step peak starts when the smoothed signal rises above this, m/s². */
    const val PEAK_HIGH = 0.8
    /** The signal must drop below this before the next peak can count, m/s². */
    const val PEAK_LOW = 0.1

    // ---- Timing ----
    const val MIN_STEP_GAP_MS = 280L
    const val MAX_STEP_GAP_MS = 1500L
    /** Each gap must be between these multiples of the previous gap. */
    const val RHYTHM_MIN_RATIO = 0.55
    const val RHYTHM_MAX_RATIO = 1.8
    /** Rhythmic steps in a row needed before any of them count. */
    const val CONFIRM_STEPS = 3

    // ---- Shaking ----
    /** Raw linear acceleration above this resets the streak, m/s². */
    const val SHAKE_LIMIT = 12.0

    // ---- Walking state ----
    /** No confirmed step for this long means "stopped walking". */
    const val STOPPED_AFTER_MS = 1300L

    // ---- Loudness (0..1) ----
    const val LOUD_START = 0.6
    const val LOUD_MIN_WHILE_WALKING = 0.08
    const val LOUD_MAX = 1.0
    const val LOUD_FALL_PER_S = 0.20
    const val LOUD_RISE_PER_S = 0.12
    const val LOUD_BUTTON_BOOST = 0.2
    const val TICK_MS = 100L
}
