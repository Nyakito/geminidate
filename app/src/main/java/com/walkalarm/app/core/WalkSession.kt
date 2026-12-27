package com.walkalarm.app.core

import kotlin.math.max
import kotlin.math.min

/** One ringing alarm: steps, distance and loudness together. */
class WalkSession {
    val detector = StepDetector()
    val loudness = Loudness()

    private var walking = false

    fun onSample(timestampNs: Long, x: Double, y: Double, z: Double) =
        detector.onSample(timestampNs, x, y, z)

    /** Call every [Tuning.TICK_MS]. [nowNs] uses the same clock as sensor timestamps. */
    fun tick(dtSeconds: Double, nowNs: Long) {
        walking = detector.isWalking(nowNs)
        loudness.tick(dtSeconds, walking)
    }

    val isWalking: Boolean get() = walking
    val steps: Int get() = detector.countedSteps
    val isDone: Boolean get() = steps >= Tuning.STEPS_NEEDED

    val metresWalked: Double get() = min(Tuning.TARGET_METRES, steps * Tuning.METRES_PER_STEP)
    val metresLeft: Double get() = max(0.0, Tuning.TARGET_METRES - metresWalked).let { if (isDone) 0.0 else it }
    val progress: Double get() = min(1.0, steps.toDouble() / Tuning.STEPS_NEEDED)
}
