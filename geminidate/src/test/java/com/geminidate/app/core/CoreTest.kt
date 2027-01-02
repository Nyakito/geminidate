package com.geminidate.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

class RepeatTest {
    private val fri = LocalDate.of(2026, 12, 25)

    @Test fun none() = assertNull(Repeat.NONE.next(fri))
    @Test fun daily() = assertEquals(LocalDate.of(2026, 12, 26), Repeat.DAILY.next(fri))
    @Test fun weekdaysSkipsWeekend() = assertEquals(LocalDate.of(2026, 12, 28), Repeat.WEEKDAYS.next(fri))
    @Test fun weekly() = assertEquals(LocalDate.of(2027, 1, 1), Repeat.WEEKLY.next(fri))
    @Test fun monthlyClampsToMonthEnd() =
        assertEquals(LocalDate.of(2027, 2, 28), Repeat.MONTHLY.next(LocalDate.of(2027, 1, 31)))
}

class TaskLogicTest {
    private val today = LocalDate.of(2026, 12, 29)

    @Test fun completingRepeatingTaskSchedulesNextFromDueDate() {
        // Ticked two days late: the next one still follows the due date.
        val t = Task(id = 7, title = "Bins", due = today.minusDays(2), repeat = Repeat.WEEKLY)
        val (done, next) = TaskLogic.complete(t, now = 1000)
        assertEquals(1000L, done.doneAt)
        assertEquals(7L, done.id)
        assertEquals(today.plusDays(5), next!!.due)
        assertEquals(0L, next.id)
        assertNull(next.doneAt)
    }

    @Test fun completingOneOffHasNoNext() {
        val (_, next) = TaskLogic.complete(Task(title = "x", due = today), 1)
        assertNull(next)
    }

    @Test fun nextOccurrenceStartsItsOwnFocusCount() {
        val t = Task(id = 3, title = "Study", due = today, repeat = Repeat.DAILY, focusMs = 50 * 60_000L)
        val (done, next) = TaskLogic.complete(t, now = 1)
        assertEquals(50 * 60_000L, done.focusMs)
        assertEquals(0L, next!!.focusMs)
    }

    @Test fun repeatingWithoutDateHasNoNext() {
        val (_, next) = TaskLogic.complete(Task(title = "x", repeat = Repeat.DAILY), 1)
        assertNull(next)
    }

    @Test fun groupsAndOrder() {
        val tasks = listOf(
            Task(id = 1, title = "late", due = today.minusDays(1)),
            Task(id = 2, title = "today", due = today, created = 2),
            Task(id = 3, title = "today urgent", due = today, priority = true, created = 3),
            Task(id = 4, title = "soon", due = today.plusDays(3)),
            Task(id = 5, title = "someday"),
            Task(id = 6, title = "done old", due = today, doneAt = 10),
            Task(id = 7, title = "done new", due = today, doneAt = 20),
        )
        val g = TaskLogic.group(tasks, today)
        assertEquals(listOf(1L), g.overdue.map { it.id })
        assertEquals(listOf(3L, 2L), g.today.map { it.id })
        assertEquals(listOf(4L), g.upcoming.map { it.id })
        assertEquals(listOf(5L), g.someday.map { it.id })
        assertEquals(listOf(7L, 6L), g.done.map { it.id })
    }

    @Test fun todayIncludesOverdueButOtherDaysDoNot() {
        val tasks = listOf(
            Task(id = 1, title = "late", due = today.minusDays(3)),
            Task(id = 2, title = "now", due = today),
            Task(id = 3, title = "tomorrow", due = today.plusDays(1)),
        )
        assertEquals(setOf(1L, 2L), TaskLogic.forDay(tasks, today, today).map { it.id }.toSet())
        assertEquals(listOf(3L), TaskLogic.forDay(tasks, today.plusDays(1), today).map { it.id })
        assertEquals(listOf(1L), TaskLogic.forDay(tasks, today.minusDays(3), today).map { it.id })
    }
}

class DayTextTest {
    private val today = LocalDate.of(2026, 12, 29)

    @Test fun heading() = assertEquals("TUE 29", DayText.heading(today))
    @Test fun subheading() = assertEquals("December 2026 · Today", DayText.subheading(today, today))
    @Test fun subheadingFar() = assertEquals("January 2027", DayText.subheading(LocalDate.of(2027, 1, 5), today))

    @Test fun clocks() {
        assertEquals("09:05", DayText.clock(9, 5, true))
        assertEquals("9:05", DayText.clock(9, 5, false))
        assertEquals("12:00", DayText.clock(0, 0, false))
        assertEquals("12:30 AM", DayText.clockLabel(0, 30, false))
        assertEquals("1:00 PM", DayText.clockLabel(13, 0, false))
        assertEquals("13:00", DayText.clockLabel(13, 0, true))
    }

    @Test fun dueLabels() {
        assertEquals("Today", DayText.due(today, today))
        assertEquals("Tomorrow", DayText.due(today.plusDays(1), today))
        assertEquals("Yesterday", DayText.due(today.minusDays(1), today))
        assertEquals("3 days late", DayText.due(today.minusDays(3), today))
        assertEquals("Fri", DayText.due(LocalDate.of(2027, 1, 1), today))
        assertEquals("15 Dec", DayText.due(LocalDate.of(2026, 12, 15), LocalDate.of(2026, 12, 1)))
        assertEquals("8 Jan", DayText.due(LocalDate.of(2027, 1, 8), today))
        assertEquals("8 Aug 2027", DayText.due(LocalDate.of(2027, 8, 8), today))
        assertEquals("", DayText.due(null, today))
    }

    @Test fun editedLabels() {
        assertEquals("today", DayText.ago(today, today))
        assertEquals("yesterday", DayText.ago(today.minusDays(1), today))
        assertEquals("3 days ago", DayText.ago(today.minusDays(3), today))
        assertEquals("20 Dec 2026", DayText.ago(LocalDate.of(2026, 12, 20), LocalDate.of(2027, 1, 2)))
        assertEquals("Weekly", DayText.sentence("WEEKLY"))
    }

    @Test fun durations() {
        assertEquals("45 min", DayText.duration(45))
        assertEquals("1 h", DayText.duration(60))
        assertEquals("1 h 30 min", DayText.duration(90))
    }

    @Test fun focusedTime() {
        assertNull(DayText.focused(59_999))
        assertEquals("1 min", DayText.focused(60_000))
        assertEquals("1 h 5 min", DayText.focused(65 * 60_000L + 59_000))
    }
}

class AgendaTest {
    private val zone = ZoneId.of("Africa/Nairobi") // UTC+3, no DST
    private val day = LocalDate.of(2026, 12, 29)

    private fun at(h: Int, m: Int = 0, d: LocalDate = day) = ZonedDateTime.of(d.atTime(h, m), zone).toInstant().toEpochMilli()
    private fun utcMidnight(d: LocalDate) = d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    private fun ev(title: String, b: Long, e: Long, allDay: Boolean = false) = CalEvent(0, title, b, e, allDay, 0, "")

    @Test fun allDayEventIsReadInUtc() {
        // In UTC+3 the UTC midnight of the 29th is 03:00 local, still the 29th; but in
        // UTC-5 it would be the 28th locally. Reading in UTC keeps it on the 29th everywhere.
        val e = ev("Holiday", utcMidnight(day), utcMidnight(day.plusDays(1)), allDay = true)
        assertEquals(day..day, Agenda.days(e, ZoneId.of("America/New_York")))
        assertEquals(day..day, Agenda.days(e, zone))
    }

    @Test fun multiDayAllDay() {
        val e = ev("Trip", utcMidnight(day), utcMidnight(day.plusDays(3)), allDay = true)
        assertEquals(day..day.plusDays(2), Agenda.days(e, zone))
    }

    @Test fun endingAtMidnightStaysOnOneDay() {
        val e = ev("Late", at(22), at(0, 0, day.plusDays(1)))
        assertEquals(day..day, Agenda.days(e, zone))
    }

    @Test fun overnightSpansTwoDays() {
        val e = ev("Flight", at(23), at(2, 0, day.plusDays(1)))
        assertEquals(day..day.plusDays(1), Agenda.days(e, zone))
    }

    @Test fun forDayOrdersAllDayFirstThenTime() {
        val events = listOf(
            ev("B", at(15), at(16)),
            ev("A", at(9), at(10)),
            ev("Holiday", utcMidnight(day), utcMidnight(day.plusDays(1)), allDay = true),
            ev("Other day", at(9, 0, day.plusDays(1)), at(10, 0, day.plusDays(1))),
        )
        assertEquals(listOf("Holiday", "A", "B"), Agenda.forDay(events, day, zone).map { it.title })
    }

    @Test fun duplicateCalendarsShowEventOnce() {
        val h = utcMidnight(day)
        val events = listOf(
            CalEvent(1, "Christmas", h, utcMidnight(day.plusDays(1)), true, 0, "Holidays in Kenya"),
            CalEvent(2, "Christmas ", h, utcMidnight(day.plusDays(1)), true, 0, "Holidays in Kenya"),
            CalEvent(3, "Christmas", at(9), at(10), false, 0, "Work"),
        )
        assertEquals(2, Agenda.forDay(events, day, zone).size)
    }

    @Test fun calendarLabels() {
        assertEquals("", Agenda.calendarLabel("calendar_displayname_xiaomi"))
        assertEquals("", Agenda.calendarLabel("  "))
        assertEquals("Family", Agenda.calendarLabel("Family"))
    }

    @Test fun busyDaysClipToMonth() {
        val e = ev("Trip", utcMidnight(day), utcMidnight(LocalDate.of(2027, 1, 3)), allDay = true)
        val busy = Agenda.busyDays(listOf(e), listOf(LocalDate.of(2026, 12, 1), LocalDate.of(2027, 1, 1)), YearMonth.of(2026, 12), zone)
        assertEquals(setOf(LocalDate.of(2026, 12, 1), day, day.plusDays(1), day.plusDays(2)), busy)
    }

    @Test fun monthCellsMondayStart() {
        // December 2026 starts on a Tuesday.
        val cells = Agenda.monthCells(YearMonth.of(2026, 12), DayOfWeek.MONDAY)
        assertNull(cells[0])
        assertEquals(LocalDate.of(2026, 12, 1), cells[1])
        assertEquals(0, cells.size % 7)
        assertEquals(35, cells.size)
    }

    @Test fun monthCellsSundayStart() {
        val cells = Agenda.monthCells(YearMonth.of(2026, 12), DayOfWeek.SUNDAY)
        assertEquals(LocalDate.of(2026, 12, 1), cells[2])
    }
}
