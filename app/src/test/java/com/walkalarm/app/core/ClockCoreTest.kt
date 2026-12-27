package com.walkalarm.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StopwatchTest {
    @Test
    fun startPauseResumeAccumulates() {
        val sw = Stopwatch()
        sw.start(1000)
        assertEquals(500, sw.elapsed(1500))
        sw.pause(1500)
        assertEquals(500, sw.elapsed(9000)) // paused: frozen
        sw.start(10_000)
        assertEquals(800, sw.elapsed(10_300))
    }

    @Test
    fun lapsRecordTotalsAndDurations() {
        val sw = Stopwatch()
        sw.start(0)
        sw.lap(1000)
        sw.lap(2500)
        assertEquals(listOf(1000L, 2500L), sw.laps)
        assertEquals(listOf(1000L, 1500L), sw.lapDurations)
        assertEquals(500, sw.currentLap(3000))
    }

    @Test
    fun lapIgnoredWhilePausedAndResetClears() {
        val sw = Stopwatch()
        sw.start(0)
        sw.pause(100)
        sw.lap(200)
        assertTrue(sw.laps.isEmpty())
        sw.reset()
        assertTrue(sw.isReset)
        assertEquals(0, sw.elapsed(5000))
    }

    @Test
    fun restoredFromStorageKeepsCounting() {
        val sw = Stopwatch(startedAt = 1000, accumulated = 2000, laps = listOf(1500))
        assertEquals(3000, sw.elapsed(2000))
        assertEquals(listOf(1500L), sw.laps)
    }
}

class CountdownTimerTest {
    @Test
    fun countsDownAndFinishes() {
        val t = CountdownTimer()
        t.start(10_000, now = 0)
        assertEquals(4000, t.remaining(6000))
        assertFalse(t.isDone(9999))
        assertTrue(t.isDone(10_000))
        assertEquals(0, t.remaining(20_000)) // never negative
    }

    @Test
    fun pauseAndResume() {
        val t = CountdownTimer()
        t.start(10_000, now = 0)
        t.pause(3000)
        assertEquals(7000, t.remaining(50_000))
        t.resume(60_000)
        assertEquals(67_000, t.endAt)
        assertEquals(2000, t.remaining(65_000))
    }

    @Test
    fun cancelGoesIdle() {
        val t = CountdownTimer()
        t.start(5000, now = 0)
        t.cancel()
        assertEquals(CountdownTimer.State.IDLE, t.state)
        assertFalse(t.isDone(10_000))
    }

    @Test
    fun progressRuns0To1() {
        val t = CountdownTimer()
        t.start(10_000, now = 0)
        assertEquals(0.0, t.progress(0), 1e-9)
        assertEquals(0.5, t.progress(5000), 1e-9)
        assertEquals(1.0, t.progress(99_000), 1e-9)
    }
}

class KeypadEntryTest {
    @Test
    fun digitsShiftInFromTheRight() {
        val k = KeypadEntry(6)
        k.press("1"); k.press("3"); k.press("0")
        assertEquals("000130", k.padded)
        k.press("<")
        assertEquals("000013", k.padded)
        k.press("00")
        assertEquals("001300", k.padded)
    }

    @Test
    fun leadingZerosIgnoredAndMaxLength() {
        val k = KeypadEntry(4)
        k.press("0"); k.press("00")
        assertTrue(k.isEmpty)
        "123456".forEach { k.press(it.toString()) }
        assertEquals("1234", k.padded)
    }

    @Test
    fun timerNormalisesNinetySeconds() {
        val k = KeypadEntry(6)
        k.press("9"); k.press("0")
        assertEquals(90_000, KeypadEntry.timerMillis(k))
        assertEquals("01:30", TimeText.countdown(KeypadEntry.timerMillis(k)))
    }

    @Test
    fun alarmTimeValidation24h() {
        val k = KeypadEntry(4)
        "0730".forEach { k.press(it.toString()) }
        assertEquals(7 to 30, KeypadEntry.alarmTime(k, twelveHour = false, pm = false))
        k.clear(); "2500".forEach { k.press(it.toString()) }
        assertNull(KeypadEntry.alarmTime(k, false, false))
        k.clear(); "0775".forEach { k.press(it.toString()) }
        assertNull(KeypadEntry.alarmTime(k, false, false))
    }

    @Test
    fun alarmTime12h() {
        val k = KeypadEntry(4)
        "1200".forEach { k.press(it.toString()) }
        assertEquals(0 to 0, KeypadEntry.alarmTime(k, twelveHour = true, pm = false)) // 12 AM
        assertEquals(12 to 0, KeypadEntry.alarmTime(k, twelveHour = true, pm = true)) // 12 PM
        k.clear(); "0645".forEach { k.press(it.toString()) }
        assertEquals(18 to 45, KeypadEntry.alarmTime(k, true, pm = true))
        k.clear(); "1300".forEach { k.press(it.toString()) }
        assertNull(KeypadEntry.alarmTime(k, true, false))
    }
}

class TimeTextTest {
    @Test
    fun countdownRoundsUp() {
        assertEquals("00:01", TimeText.countdown(1))
        assertEquals("00:01", TimeText.countdown(1000))
        assertEquals("00:02", TimeText.countdown(1001))
        assertEquals("00:00", TimeText.countdown(0))
        assertEquals("1:00:00", TimeText.countdown(3_600_000))
    }

    @Test
    fun stopwatchRoundsDown() {
        assertEquals("00:00.99", TimeText.stopwatch(999))
        assertEquals("01:02.34", TimeText.stopwatch(62_345))
        assertEquals("59:59.99", TimeText.stopwatch(3_599_999))
        assertEquals("1:00:00", TimeText.stopwatch(3_600_000))
    }

    @Test
    fun overdueAndOffset() {
        assertEquals("-00:12", TimeText.overdue(12_900))
        assertEquals("SAME TIME", TimeText.offset(0))
        assertEquals("+1H", TimeText.offset(60))
        assertEquals("-5H 30M", TimeText.offset(-330))
        assertEquals("+45M", TimeText.offset(45))
    }

    @Test
    fun entryFormats() {
        assertEquals("01:30:00", TimeText.entryHms("013000"))
        assertEquals("07:30", TimeText.entryHm("0730"))
    }
}
