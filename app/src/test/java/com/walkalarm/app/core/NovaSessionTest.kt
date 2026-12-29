package com.walkalarm.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

class NovaSessionTest {

    @Test fun countsUpFromZero() {
        val s = NovaSession()
        s.start(1_000)
        assertEquals(0L, s.valueMs(1_000))
        assertEquals(90_000L, s.valueMs(91_000))
        assertEquals("01:30", NovaSession.text(s.valueMs(91_000), false))
    }

    @Test fun countsUpFromAStartingTime() {
        val s = NovaSession(startMs = 3_600_000)
        s.start(0)
        assertEquals("1:00:05", NovaSession.text(s.valueMs(5_000), false))
    }

    @Test fun countsDownThenOvertime() {
        val s = NovaSession(startMs = 25 * 60_000L, countDown = true)
        s.start(0)
        assertEquals("25:00", NovaSession.text(s.valueMs(0), true))
        assertEquals("25:00", NovaSession.text(s.valueMs(500), true)) // rounds up
        assertEquals("00:01", NovaSession.text(s.valueMs(25 * 60_000L - 400), true))
        assertFalse(s.isOvertime(25 * 60_000L))
        assertTrue(s.isOvertime(25 * 60_000L + 1_000))
        assertEquals("+00:02", NovaSession.text(s.valueMs(25 * 60_000L + 2_000), true))
        assertEquals(1.0, s.progress(30 * 60_000L), 0.0)
        assertEquals(0.5, s.progress(12 * 60_000L + 30_000), 1e-9)
    }

    @Test fun breaksPauseTheCountAndAreTimed() {
        val s = NovaSession()
        s.start(0)
        s.takeBreak(60_000)          // worked 1 min
        assertTrue(s.onBreak)
        assertEquals(60_000L, s.valueMs(200_000)) // frozen during the break
        assertEquals(140_000L, s.breakMs(200_000))
        s.resume(200_000)
        assertFalse(s.onBreak)
        assertEquals(1, s.breaks)
        assertEquals(140_000L, s.breakTotal)
        assertEquals(120_000L, s.valueMs(260_000))
        s.takeBreak(260_000)
        assertEquals(170_000L, s.breakTotalMs(290_000)) // includes the break still going
    }

    @Test fun totalOnIncludesBreaks() {
        val s = NovaSession()
        s.start(1_000)
        s.takeBreak(61_000)
        s.resume(121_000)
        assertEquals(180_000L, s.totalOnMs(181_000))
        assertEquals(120_000L, s.workedMs(181_000))
        assertEquals(60_000L, s.breakTotalMs(181_000))
    }

    @Test fun msToZeroOnlyWhileCountingDown() {
        val s = NovaSession(startMs = 60_000, countDown = true)
        s.start(0)
        assertEquals(50_000L, s.msToZero(10_000))
        s.takeBreak(10_000)
        assertEquals(null, s.msToZero(20_000))
        assertEquals(null, NovaSession().also { it.start(0) }.msToZero(5))
    }

    @Test fun breakBeforeStartDoesNothing() {
        val s = NovaSession()
        s.takeBreak(10)
        assertFalse(s.onBreak)
        s.resume(20)
        assertEquals(0, s.breaks)
    }

    @Test fun timedBreakCountsDownThenRunsOver() {
        val s = NovaSession(breakLengthMs = 5 * 60_000)
        s.start(0)
        s.takeBreak(10_000)
        assertEquals(5 * 60_000L, s.breakLeftMs(10_000))
        assertEquals(60_000L, s.breakLeftMs(10_000 + 4 * 60_000))
        assertFalse(s.isBreakOver(10_000 + 4 * 60_000))
        assertTrue(s.isBreakOver(10_000 + 5 * 60_000))
        assertEquals(-30_000L, s.breakLeftMs(10_000 + 5 * 60_000 + 30_000))
        s.resume(400_000)
        assertNull(s.breakLeftMs(400_000))
    }

    @Test fun untimedBreakHasNoCountdown() {
        val s = NovaSession()
        s.start(0)
        s.takeBreak(1000)
        assertNull(s.breakLeftMs(5000))
        assertFalse(s.isBreakOver(10_000_000))
    }

    @Test fun spokenDuration() {
        assertEquals("1 h 20 min", NovaSession.spoken(80 * 60_000L))
        assertEquals("2 h", NovaSession.spoken(120 * 60_000L))
        assertEquals("25 min", NovaSession.spoken(25 * 60_000L + 59_000))
        assertEquals("40 s", NovaSession.spoken(40_000))
    }

    @Test fun exactDuration() {
        assertEquals("5 min 22 s", NovaSession.spokenExact(5 * 60_000L + 22_000))
        assertEquals("5 min", NovaSession.spokenExact(5 * 60_000L + 400))
        assertEquals("1 h 3 s", NovaSession.spokenExact(3_603_000))
        assertEquals("1 h 20 min 5 s", NovaSession.spokenExact(80 * 60_000L + 5_000))
        assertEquals("0 s", NovaSession.spokenExact(0))
    }
}
