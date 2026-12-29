package com.walkalarm.app.core

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Detects walking steps from raw accelerometer samples.
 *
 * Pure Kotlin: feed it sensor timestamps (nanoseconds) and x/y/z in m/s².
 * Steps only count once [Tuning.CONFIRM_STEPS] rhythmic steps happen in a row;
 * then all of them count, and each further rhythmic step counts on its own.
 */
class StepDetector {

    /** Steps that have been confirmed and counted. */
    var countedSteps: Int = 0
        private set

    private var gravity = Double.NaN
    private var smooth = 0.0
    private var lastSampleNs = Long.MIN_VALUE

    private var armed = true
    private var lastPeakNs = Long.MIN_VALUE
    private var lastGapMs = -1L
    private var streak = 0
    private var lastCountedNs = Long.MIN_VALUE

    /** The latest smoothed signal, for debugging. */
    val signal: Double get() = smooth

    fun onSample(timestampNs: Long, x: Double, y: Double, z: Double) {
        val mag = sqrt(x * x + y * y + z * z)

        if (gravity.isNaN()) {
            // Seed from the first sample so the first second isn't a fake step or shake.
            gravity = mag
            smooth = 0.0
            lastSampleNs = timestampNs
            return
        }

        val dt = ((timestampNs - lastSampleNs) / 1e9).coerceIn(0.0, 0.5)
        lastSampleNs = timestampNs
        if (dt <= 0.0) return

        val gAlpha = dt / (Tuning.GRAVITY_TAU_S + dt)
        gravity += gAlpha * (mag - gravity)
        val linear = mag - gravity

        if (abs(linear) > Tuning.SHAKE_LIMIT) {
            resetStreak()
            // Keep the time so peaks right after a shake look too fast, not like a fresh start.
            lastPeakNs = timestampNs
        }

        val sAlpha = dt / (Tuning.SMOOTH_TAU_S + dt)
        smooth += sAlpha * (linear - smooth)

        if (armed && smooth > Tuning.PEAK_HIGH) {
            armed = false
            onPeak(timestampNs)
        } else if (!armed && smooth < Tuning.PEAK_LOW) {
            armed = true
        }
    }

    private fun onPeak(ns: Long) {
        if (lastPeakNs == Long.MIN_VALUE) {
            lastPeakNs = ns
            streak = 1
            return
        }
        val gapMs = (ns - lastPeakNs) / 1_000_000
        lastPeakNs = ns

        when {
            gapMs < Tuning.MIN_STEP_GAP_MS -> {
                // Too fast for a step: shaking.
                resetStreak()
            }
            gapMs > Tuning.MAX_STEP_GAP_MS -> {
                // Too slow: this peak starts a new streak.
                streak = 1
                lastGapMs = -1
            }
            lastGapMs > 0 && !inRhythm(gapMs, lastGapMs) -> {
                // Rhythm broke: the last two peaks start a new streak.
                streak = 2
                lastGapMs = gapMs
            }
            else -> {
                streak += 1
                lastGapMs = gapMs
                if (streak == Tuning.CONFIRM_STEPS) {
                    countedSteps += Tuning.CONFIRM_STEPS
                    lastCountedNs = ns
                } else if (streak > Tuning.CONFIRM_STEPS) {
                    countedSteps += 1
                    lastCountedNs = ns
                }
            }
        }
    }

    private fun inRhythm(gap: Long, prev: Long): Boolean {
        val r = gap.toDouble() / prev
        return r >= Tuning.RHYTHM_MIN_RATIO && r <= Tuning.RHYTHM_MAX_RATIO
    }

    private fun resetStreak() {
        streak = 0
        lastGapMs = -1
    }

    /** True if a step was counted within [Tuning.STOPPED_AFTER_MS] of [nowNs]. */
    fun isWalking(nowNs: Long): Boolean =
        lastCountedNs != Long.MIN_VALUE &&
            (nowNs - lastCountedNs) / 1_000_000 < Tuning.STOPPED_AFTER_MS
}
