package com.walkalarm.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class WakePlanTest {
    private val zone = ZoneId.of("Africa/Nairobi")
    // Tuesday 29 Dec 2026, 21:00.
    private val now = ZonedDateTime.of(2026, 12, 29, 21, 0, 0, 0, zone)
    private val tomorrow = LocalDate.of(2026, 12, 30)

    private fun at(d: LocalDate, h: Int, m: Int) = d.atTime(h, m).atZone(zone)

    @Test fun withoutOneOffTheDailyAlarmRings() {
        assertEquals(at(tomorrow, 6, 0), WakePlan.next(now, true, 6, 0, AlarmDays.EVERY_DAY, null))
    }

    @Test fun oneOffLaterThanTheDailyAlarmReplacesIt() {
        val once = WakeOnce(tomorrow, 7, 30)
        assertEquals(at(tomorrow, 7, 30), WakePlan.next(now, true, 6, 0, AlarmDays.EVERY_DAY, once))
    }

    @Test fun afterTheOneOffRingsTheDailyAlarmSkipsThatDay() {
        val once = WakeOnce(tomorrow, 5, 30)
        val after = at(tomorrow, 5, 31)
        assertEquals(at(tomorrow.plusDays(1), 6, 0), WakePlan.next(after, true, 6, 0, AlarmDays.EVERY_DAY, once))
    }

    @Test fun oneOffRingsEvenWhenTheAlarmIsOffOrNotThatDay() {
        val once = WakeOnce(tomorrow, 7, 30)
        assertEquals(at(tomorrow, 7, 30), WakePlan.next(now, false, 6, 0, AlarmDays.EVERY_DAY, once))
        assertEquals(at(tomorrow, 7, 30), WakePlan.next(now, true, 6, 0, AlarmDays.WEEKEND, once))
    }

    @Test fun ringsOn() {
        val once = WakeOnce(tomorrow, 7, 30)
        assertEquals(LocalTime.of(7, 30), WakePlan.ringsOn(tomorrow, true, 6, 0, AlarmDays.EVERY_DAY, once))
        assertEquals(LocalTime.of(6, 0), WakePlan.ringsOn(tomorrow, true, 6, 0, AlarmDays.EVERY_DAY, null))
        // Wednesday isn't a weekend day.
        assertNull(WakePlan.ringsOn(tomorrow, true, 6, 0, AlarmDays.WEEKEND, null))
        assertNull(WakePlan.ringsOn(tomorrow, false, 6, 0, AlarmDays.EVERY_DAY, null))
    }

    @Test fun oneOffIsDroppedTheDayAfter() {
        val once = WakeOnce(tomorrow, 7, 30)
        assertFalse(WakePlan.isOver(once, tomorrow))
        assertTrue(WakePlan.isOver(once, tomorrow.plusDays(1)))
    }
}
