package com.geminidate.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class TimeParserTest {
    // Tuesday 29 December 2026, 10:00.
    private val now = LocalDateTime.of(2026, 12, 29, 10, 0)
    private val today = now.toLocalDate()
    private fun p(s: String, at: LocalDateTime = now) = TimeParser.parse(s, at)
    private fun t(h: Int, m: Int = 0) = LocalTime.of(h, m)

    @Test fun plainTitleHasNoDate() {
        val r = p("Buy milk")
        assertEquals("Buy milk", r.title)
        assertNull(r.date); assertNull(r.time); assertEquals(Repeat.NONE, r.repeat)
    }

    @Test fun pmTime() {
        val r = p("Dentist 3pm")
        assertEquals("Dentist", r.title); assertEquals(today, r.date); assertEquals(t(15), r.time)
    }

    @Test fun amPmVariants() {
        assertEquals(t(15, 30), p("x 3:30pm").time)
        assertEquals(t(15, 30), p("x 3.30 p.m.").time)
        assertEquals(t(0, 15), p("x 12:15am").time)
        assertEquals(t(12), p("x 12pm").time)
    }

    @Test fun time24() {
        val r = p("Standup 15:00")
        assertEquals(t(15), r.time); assertEquals(today, r.date); assertEquals("Standup", r.title)
    }

    @Test fun pastTimeMovesToTomorrow() {
        val r = p("Call 9am")
        assertEquals(today.plusDays(1), r.date); assertEquals(t(9), r.time)
    }

    @Test fun atHourPicksNextLikely() {
        // 10:00 now: "at 3" means 15:00 today, "at 11" means 11:00 today.
        assertEquals(today.atTime(15, 0), p("Meet at 3").at)
        assertEquals(today.atTime(11, 0), p("Meet at 11").at)
        // "at 9" has passed as 09:00 but 21:00 is ahead.
        assertEquals(today.atTime(21, 0), p("Meet at 9").at)
        assertEquals("Meet", p("Meet at 3").title)
    }

    @Test fun tomorrowAtHourUsesDaytimeGuess() {
        assertEquals(today.plusDays(1).atTime(18, 0), p("Call mum tomorrow at 6").at)
        assertEquals(today.plusDays(1).atTime(9, 0), p("Gym tomorrow at 9").at)
        assertEquals("Call mum", p("Call mum tomorrow at 6").title)
    }

    @Test fun tonight() {
        assertEquals(today.atTime(20, 0), p("Movie tonight").at)
        assertEquals(today.atTime(21, 0), p("Movie tonight at 9").at)
    }

    @Test fun weekdays() {
        val fri = LocalDate.of(2027, 1, 1)
        assertEquals(fri, p("Dentist fri").date)
        assertEquals(fri.atTime(15, 0), p("Dentist fri 3pm").at)
        assertEquals("Dentist", p("Dentist fri 3pm").title)
        assertEquals(fri, p("Report on Friday").date)
        assertEquals("Report", p("Report on Friday").title)
    }

    @Test fun sameWeekdayIsTodayUnlessTimePassed() {
        // Today is Tuesday.
        assertEquals(today, p("Bins tue").date)
        assertEquals(today.atTime(18, 0), p("Bins tue 6pm").at)
        assertEquals(today.plusDays(7).atTime(8, 0), p("Bins tue 8am").at)
        assertEquals(today.plusDays(7), p("Bins next tue").date)
    }

    @Test fun nextMonday() = assertEquals(LocalDate.of(2027, 1, 4), p("Plan next monday").date)

    @Test fun shortSatSunNeedAPrefix() {
        assertNull(p("I sat in the sun").date)
        assertEquals(LocalDate.of(2027, 1, 2), p("Party on sat").date)
    }

    @Test fun dayAndMonth() {
        assertEquals(LocalDate.of(2027, 1, 5), p("Rent 5 jan").date)
        assertEquals(LocalDate.of(2027, 1, 5), p("Rent jan 5th").date)
        assertEquals("Rent", p("Rent on 5th january").title)
        // Earlier this year means next year.
        assertEquals(LocalDate.of(2027, 3, 1), p("Taxes 1 mar").date)
        assertEquals(LocalDate.of(2026, 12, 31), p("Party 31 dec 9pm").date)
    }

    @Test fun relative() {
        assertEquals(now.plusMinutes(20), p("Check oven in 20 min").at)
        assertEquals(now.plusHours(2), p("Leave in 2 hours").at)
        assertEquals(now.plusMinutes(30), p("Tea in half an hour").at)
        assertEquals(now.plusHours(1), p("Call back in an hour").at)
        assertEquals(today.plusDays(3), p("Return book in 3 days").date)
        assertNull(p("Return book in 3 days").time)
        assertEquals("Check oven", p("Check oven in 20 min").title)
    }

    @Test fun repeats() {
        assertEquals(Repeat.DAILY, p("Meds daily 8am").repeat)
        assertEquals(Repeat.WEEKDAYS, p("Standup every weekday 9:30").repeat)
        assertEquals(Repeat.MONTHLY, p("Pay rent monthly").repeat)
        assertEquals(today, p("Pay rent monthly").date)
        val gym = p("Gym every mon 7pm")
        assertEquals(Repeat.WEEKLY, gym.repeat)
        assertEquals(LocalDate.of(2027, 1, 4).atTime(19, 0), gym.at)
        assertEquals("Gym", gym.title)
    }

    @Test fun notTimes() {
        assertNull(p("Score was 2:1").time)
        assertNull(p("Costs $3.50 now").time)
        assertNull(p("Update to version 1.2.3").time)
        assertNull(p("Call 0712 345 678").time)
        assertNull(p("Video 1:02:33").time)
        assertNull(p("Battery at 15%").time)
    }

    @Test fun reminderNeedsTimeAndFuture() {
        assertNotNull(TimeParser.reminderIn("See you tomorrow at 3pm", now))
        assertNull(TimeParser.reminderIn("See you tomorrow", now))           // no time
        assertNull(TimeParser.reminderIn("Lunch was great", now))
        assertNull(TimeParser.reminderIn("Your OTP is 4821, valid till 10:30", now))
        assertNull(TimeParser.reminderIn("Verification code 123456 expires 11:00", now))
    }

    @Test fun reminderTitle() {
        val r = TimeParser.reminderIn("Dentist appointment on Friday at 3pm", now)!!
        assertEquals("Dentist appointment", r.title)
        assertEquals(LocalDate.of(2027, 1, 1).atTime(15, 0), r.at)
    }
}
