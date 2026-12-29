package com.walkalarm.app.core

import org.junit.Assert.assertEquals
import org.junit.Test

class WalkSessionTest {
    @Test fun defaultIsTheWakeAlarmDistance() {
        val s = WalkSession()
        assertEquals(Tuning.STEPS_NEEDED, s.stepsNeeded)
        assertEquals(Tuning.TARGET_METRES, s.metresLeft, 0.0)
    }

    @Test fun shorterTarget() {
        val s = WalkSession(30.0)
        assertEquals(47, s.stepsNeeded) // 30 / 0.65, rounded up
        assertEquals(30.0, s.metresLeft, 0.0)
    }
}
