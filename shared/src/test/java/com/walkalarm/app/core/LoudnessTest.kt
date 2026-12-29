package com.walkalarm.app.core

import org.junit.Assert.assertEquals
import org.junit.Test

class LoudnessTest {

    @Test
    fun startsAtSixTenths() {
        assertEquals(0.6, Loudness().level, 1e-9)
    }

    @Test
    fun fallsWhileWalkingToFloor() {
        val l = Loudness()
        repeat(10) { l.tick(0.1, walking = true) } // 1 s
        assertEquals(0.4, l.level, 1e-9)
        repeat(100) { l.tick(0.1, walking = true) }
        assertEquals(Tuning.LOUD_MIN_WHILE_WALKING, l.level, 1e-9)
    }

    @Test
    fun risesWhileStillToMax() {
        val l = Loudness()
        repeat(10) { l.tick(0.1, walking = false) }
        assertEquals(0.72, l.level, 1e-9)
        repeat(100) { l.tick(0.1, walking = false) }
        assertEquals(1.0, l.level, 1e-9)
    }

    @Test
    fun buttonsOnlyMakeItLouderAndCap() {
        val l = Loudness()
        l.boost()
        assertEquals(0.8, l.level, 1e-9)
        l.boost(); l.boost()
        assertEquals(1.0, l.level, 1e-9)
    }

    @Test
    fun playerVolumeIsSquared() {
        val l = Loudness()
        assertEquals(0.36f, l.playerVolume, 1e-6f)
    }
}
