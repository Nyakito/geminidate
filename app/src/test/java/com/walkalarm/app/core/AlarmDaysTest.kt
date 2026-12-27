package com.walkalarm.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime

class AlarmDaysTest {
    private val zone = ZoneId.of("Europe/London")

    // Sunday 27 Dec 2026, 15:00
    private val sunAfternoon = ZonedDateTime.of(2026, 12, 27, 15, 0, 0, 0, zone)

    @Test
    fun everyDayPicksTomorrowWhenTimePassed() {
        val n = AlarmDays.next(sunAfternoon, 7, 0, AlarmDays.EVERY_DAY)!!
        assertEquals(DayOfWeek.MONDAY, n.dayOfWeek)
        assertEquals(28, n.dayOfMonth)
    }

    @Test
    fun laterTodayIfStillAhead() {
        val n = AlarmDays.next(sunAfternoon, 18, 30, AlarmDays.EVERY_DAY)!!
        assertEquals(27, n.dayOfMonth)
        assertEquals(18, n.hour)
    }

    @Test
    fun skipsDaysSwitchedOff() {
        // Weekdays only, asked on Friday evening: next is Monday.
        val friEvening = ZonedDateTime.of(2027, 1, 1, 20, 0, 0, 0, zone)
        val n = AlarmDays.next(friEvening, 7, 0, AlarmDays.WEEKDAYS)!!
        assertEquals(DayOfWeek.MONDAY, n.dayOfWeek)
        assertEquals(4, n.dayOfMonth)
    }

    @Test
    fun onlyTodaysDayAndTimePassedMeansNextWeek() {
        val sundayOnly = AlarmDays.bit(DayOfWeek.SUNDAY)
        val n = AlarmDays.next(sunAfternoon, 7, 0, sundayOnly)!!
        assertEquals(DayOfWeek.SUNDAY, n.dayOfWeek)
        assertEquals(3, n.dayOfMonth) // 3 Jan 2027
    }

    @Test
    fun noDaysMeansNoAlarm() {
        assertNull(AlarmDays.next(sunAfternoon, 7, 0, 0))
    }

    @Test
    fun daylightSavingKeepsWallTime() {
        // UK clocks go forward on Sunday 28 March 2027.
        val sat = ZonedDateTime.of(2027, 3, 27, 12, 0, 0, 0, zone)
        val n = AlarmDays.next(sat, 7, 0, AlarmDays.EVERY_DAY)!!
        assertEquals(28, n.dayOfMonth)
        assertEquals(7, n.hour)
    }

    @Test
    fun toggleAndSummary() {
        var m = AlarmDays.EVERY_DAY
        m = AlarmDays.toggle(m, DayOfWeek.SATURDAY)
        m = AlarmDays.toggle(m, DayOfWeek.SUNDAY)
        assertEquals(AlarmDays.WEEKDAYS, m)
        val short = { d: DayOfWeek -> d.name.take(3) }
        assertEquals("WEEKDAYS", AlarmDays.summary(m, short))
        assertEquals("EVERY DAY", AlarmDays.summary(AlarmDays.EVERY_DAY, short))
        val mwf = AlarmDays.bit(DayOfWeek.MONDAY) or AlarmDays.bit(DayOfWeek.WEDNESDAY) or AlarmDays.bit(DayOfWeek.FRIDAY)
        assertEquals("MON WED FRI", AlarmDays.summary(mwf, short))
        assertEquals("NO DAYS", AlarmDays.summary(0, short))
    }
}
