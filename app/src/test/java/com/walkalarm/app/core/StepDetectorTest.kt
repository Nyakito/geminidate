package com.walkalarm.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

/**
 * Feeds synthetic accelerometer signals at about 50 Hz (SENSOR_DELAY_GAME).
 * The phone is held still with gravity on z, plus the motion on top.
 */
class StepDetectorTest {

    private val g = 9.81
    private val sampleNs = 20_000_000L // 50 Hz

    /** Builds a signal sample by sample and feeds it to a session. */
    private class Feeder(val session: WalkSession, seed: Int = 42) {
        val rnd = Random(seed)
        var tNs = 1_000_000_000L
        var sinceTickNs = 0L

        fun run(seconds: Double, extraZ: (tS: Double) -> Double) {
            val startNs = tNs
            val n = (seconds * 50).toInt()
            repeat(n) {
                val tS = (tNs - startNs) / 1e9
                val noise = { rnd.nextDouble(-0.05, 0.05) }
                session.onSample(tNs, noise(), noise(), 9.81 + extraZ(tS) + noise())
                tNs += 20_000_000L
                sinceTickNs += 20_000_000L
                if (sinceTickNs >= Tuning.TICK_MS * 1_000_000) {
                    session.tick(sinceTickNs / 1e9, tNs)
                    sinceTickNs = 0
                }
            }
        }
    }

    /** Walking: one bump per step, [hz] steps per second, [amp] m/s². */
    private fun walk(hz: Double, amp: Double): (Double) -> Double = { t ->
        amp * max(0.0, sin(2 * PI * hz * t)) - amp / PI // zero-mean half-wave bumps
    }

    private fun still(): (Double) -> Double = { 0.0 }

    @Test
    fun settlesWithPhoneStillAtStart() {
        val f = Feeder(WalkSession())
        f.run(5.0, still())
        assertEquals(0, f.session.steps)
        assertFalse(f.session.isWalking)
    }

    @Test
    fun normalWalkingReachesTarget() {
        val f = Feeder(WalkSession())
        f.run(1.0, still())
        f.run(50.0, walk(1.8, 3.0)) // ~90 steps, 77 needed
        assertTrue("steps=${f.session.steps}", f.session.isDone)
        assertEquals(0.0, f.session.metresLeft, 1e-9)
    }

    @Test
    fun normalWalkingCountsAboutRight() {
        val f = Feeder(WalkSession())
        f.run(1.0, still())
        f.run(5.0, walk(1.8, 3.0)) // 9 steps expected
        val s = f.session.steps
        assertTrue("steps=$s", s in 7..10)
    }

    @Test
    fun slowWalkingStillCounts() {
        val f = Feeder(WalkSession())
        f.run(1.0, still())
        f.run(80.0, walk(1.1, 1.8)) // ~88 slow steps
        assertTrue("steps=${f.session.steps}", f.session.isDone)
    }

    @Test
    fun lyingStillCountsNothingAndGetsLouder() {
        val f = Feeder(WalkSession())
        f.run(30.0, still())
        assertEquals(0, f.session.steps)
        assertEquals(Tuning.LOUD_MAX, f.session.loudness.level, 1e-9)
    }

    @Test
    fun shakingCountsNothing() {
        val f = Feeder(WalkSession())
        f.run(1.0, still())
        f.run(10.0) { t -> 15.0 * sin(2 * PI * 6.0 * t) }
        assertEquals(0, f.session.steps)
    }

    @Test
    fun slowerHardShakingCountsNothing() {
        // Rhythmic but violent (above the shake limit), at walking pace.
        val f = Feeder(WalkSession())
        f.run(1.0, still())
        f.run(10.0) { t -> 16.0 * sin(2 * PI * 2.0 * t) }
        assertEquals(0, f.session.steps)
    }

    @Test
    fun fiftyMetresNeeds77Steps() {
        assertEquals(77, Tuning.STEPS_NEEDED)
        val f = Feeder(WalkSession())
        f.run(1.0, still())
        f.run(10.0, walk(1.8, 3.0)) // ~18 steps: well short of 50 m
        assertFalse(f.session.isDone)
    }

    @Test
    fun pickingPhoneUpCountsNothing() {
        val f = Feeder(WalkSession())
        f.run(2.0, still())
        // One bump of about 4 m/s² lasting ~0.3 s, then a smaller rebound.
        f.run(3.0) { t ->
            4.0 * exp(-((t - 0.5) * (t - 0.5)) / 0.01) - 1.5 * exp(-((t - 0.9) * (t - 0.9)) / 0.01)
        }
        f.run(2.0, still())
        assertEquals(0, f.session.steps)
    }

    @Test
    fun stoppingHalfwayKeepsDistanceAndGetsLouderThenFinishes() {
        val f = Feeder(WalkSession())
        f.run(1.0, still())
        // Durations are whole step cycles at 1.8 Hz, so the signal joins up smoothly.
        f.run(3 / 1.8, walk(1.8, 3.0)) // 3 steps: just confirmed
        assertTrue(f.session.isWalking)
        val atConfirm = f.session.loudness.level
        f.run(2 / 1.8, walk(1.8, 3.0)) // 2 more steps
        val half = f.session.steps
        assertTrue("half=$half", half in 3..6)
        assertTrue(f.session.isWalking)
        val quietWhileWalking = f.session.loudness.level
        assertTrue("fell from $atConfirm to $quietWhileWalking", quietWhileWalking < atConfirm - 0.15)

        f.run(4.0, still())
        assertEquals("distance kept", half, f.session.steps)
        assertTrue(f.session.metresLeft > 40.0)
        assertFalse(f.session.isWalking)
        assertTrue(f.session.loudness.level > quietWhileWalking)
        assertFalse(f.session.isDone)

        f.run(30.0, walk(1.8, 3.0))
        assertFalse("not done 30 s into the walk", f.session.isDone)
        f.run(15.0, walk(1.8, 3.0))
        assertTrue("steps=${f.session.steps}", f.session.isDone)
    }
}
