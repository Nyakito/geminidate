package com.walkalarm.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class AlarmStyleTest {

    @Test fun unknownOrMissingStyleIsWalk() {
        assertEquals(AlarmStyle.WALK, AlarmStyle.from(null))
        assertEquals(AlarmStyle.WALK, AlarmStyle.from("nope"))
        assertEquals(AlarmStyle.GENTLE, AlarmStyle.from("gentle"))
        assertEquals(AlarmStyle.SUMS, AlarmStyle.from("sums"))
    }

    @Test fun onlyGentleIsQuiet() {
        assertTrue(AlarmStyle.WALK.loud)
        assertTrue(AlarmStyle.SUMS.loud)
        assertFalse(AlarmStyle.GENTLE.loud)
    }

    @Test fun choicesFallBackToDefaults() {
        assertEquals(50, AlarmStyle.walkMetres(0))
        assertEquals(100, AlarmStyle.walkMetres(100))
        assertEquals(10, AlarmStyle.snoozeMinutes(7))
        assertEquals(5, AlarmStyle.snoozeMinutes(5))
    }

    @Test fun gentleFadesInThenHolds() {
        assertEquals(AlarmStyle.GENTLE_START, AlarmStyle.gentleLevel(0.0), 1e-9)
        assertTrue(AlarmStyle.gentleLevel(30.0) < AlarmStyle.gentleLevel(60.0))
        assertEquals(1.0, AlarmStyle.gentleLevel(AlarmStyle.GENTLE_FADE_S), 1e-9)
        assertEquals(1.0, AlarmStyle.gentleLevel(600.0), 1e-9)
    }

    @Test fun sumsNeedThreeRightAnswers() {
        val s = Sums(Random(7))
        assertFalse(s.answer(-1))
        assertEquals(0, s.solved)
        repeat(Sums.COUNT) {
            assertFalse(s.done)
            assertTrue(s.answer(s.current.answer))
        }
        assertTrue(s.done)
        assertEquals(Sums.COUNT, s.solved)
    }

    @Test fun sumText() {
        assertEquals("12+30", Sums.Sum(12, 30, '+').text)
        assertEquals(42, Sums.Sum(12, 30, '+').answer)
        assertEquals("4x7", Sums.Sum(4, 7, 'x').text)
        assertEquals(28, Sums.Sum(4, 7, 'x').answer)
    }
}
