package com.walkalarm.app.core

import kotlin.math.max
import kotlin.math.min

/**
 * One ringing alarm: steps, distance and loudness together. [targetMetres]
 * defaults to the wake alarm's distance; GeminiDate's walk reminders ask for less.
 */
class WalkSession(val targetMetres: Double = Tuning.TARGET_METRES) {
    val stepsNeeded: Int = kotlin.math.ceil(targetMetres / Tuning.METRES_PER_STEP).toInt()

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
    val isDone: Boolean get() = steps >= stepsNeeded

    val metresWalked: Double get() = min(targetMetres, steps * Tuning.METRES_PER_STEP)
    val metresLeft: Double get() = max(0.0, targetMetres - metresWalked).let { if (isDone) 0.0 else it }
    val progress: Double get() = min(1.0, steps.toDouble() / stepsNeeded)
}
