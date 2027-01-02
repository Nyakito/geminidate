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

    @Test fun sumsNeedTenRightAnswers() {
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

    @Test fun difficultSumsStayInRange() {
        val s = Sums(Random(3), hard = true)
        val ops = mutableSetOf<Char>()
        repeat(300) {
            val c = s.current
            ops += c.op
            assertTrue("${c.text} = ${c.answer}", c.answer in 1..250)
            s.answer(-1) // wrong on purpose: a new sum each time
        }
        assertEquals(setOf('+', '-', 'x'), ops)
        assertEquals(0, s.solved)
    }

    @Test fun normalSumsAreAdditionsAndTimesTables() {
        val s = Sums(Random(5))
        repeat(300) {
            val c = s.current
            assertTrue(c.op == '+' || (c.op == 'x' && c.a < 10 && c.b < 10))
            s.answer(-1)
        }
    }

    @Test fun gentleSoundDefaultsToChime() {
        assertEquals(GentleSound.CHIME, GentleSound.from(null))
        assertEquals(GentleSound.HARP, GentleSound.from("harp"))
    }

    @Test fun sumText() {
        assertEquals("12+30", Sums.Sum(12, 30, '+').text)
        assertEquals(42, Sums.Sum(12, 30, '+').answer)
        assertEquals("4x7", Sums.Sum(4, 7, 'x').text)
        assertEquals("70-25", Sums.Sum(70, 25, '-').text)
        assertEquals(45, Sums.Sum(70, 25, '-').answer)
        assertEquals(28, Sums.Sum(4, 7, 'x').answer)
    }

    @Test fun sumsStartAtSixtyPercentAndRiseWithWrongAnswers() {
        assertEquals(0.6, AlarmStyle.sumsLevel(0), 1e-9)
        assertEquals(0.7, AlarmStyle.sumsLevel(1), 1e-9)
        assertEquals(0.9, AlarmStyle.sumsLevel(3), 1e-9)
        assertEquals(1.0, AlarmStyle.sumsLevel(4), 1e-9)
        assertEquals(1.0, AlarmStyle.sumsLevel(20), 1e-9)
    }

    @Test fun gentleWarnsBelowSeventyPercent() {
        assertEquals(11, AlarmStyle.gentleVolumeTarget(15)) // 10.5 rounds up
        assertEquals(7, AlarmStyle.gentleVolumeTarget(10))
        assertTrue(AlarmStyle.gentleVolumeLow(10, 15))
        assertFalse(AlarmStyle.gentleVolumeLow(11, 15))
        assertTrue(AlarmStyle.gentleVolumeLow(6, 10))
        assertFalse(AlarmStyle.gentleVolumeLow(7, 10))
        assertTrue(AlarmStyle.gentleVolumeLow(0, 7))
        assertFalse(AlarmStyle.gentleVolumeLow(0, 0)) // no volume control at all: nothing to say
    }
}
