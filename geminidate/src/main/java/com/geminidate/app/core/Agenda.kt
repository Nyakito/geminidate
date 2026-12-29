package com.geminidate.app.core

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset

/** One occurrence of a calendar event, as read from the phone's calendar. */
data class CalEvent(
    val eventId: Long,
    val title: String,
    val begin: Long,
    val end: Long,
    val allDay: Boolean,
    val color: Int,
    val calendar: String,
    /** Shown as free (availability), e.g. a reminder-style event. */
    val free: Boolean = false,
    /** You declined it. */
    val declined: Boolean = false,
)

object Agenda {

    /**
     * The dates [e] covers. All-day events are stored in UTC midnights by
     * Android's calendar, so they are read in UTC whatever the phone's zone;
     * their end is exclusive.
     */
    fun days(e: CalEvent, zone: ZoneId): ClosedRange<LocalDate> {
        if (e.allDay) {
            val start = Instant.ofEpochMilli(e.begin).atZone(ZoneOffset.UTC).toLocalDate()
            val endEx = Instant.ofEpochMilli(e.end).atZone(ZoneOffset.UTC).toLocalDate()
            return start..maxOf(start, endEx.minusDays(1))
        }
        val start = Instant.ofEpochMilli(e.begin).atZone(zone).toLocalDate()
        // An event ending exactly at midnight doesn't spill into the next day.
        val last = Instant.ofEpochMilli(maxOf(e.begin, e.end - 1)).atZone(zone).toLocalDate()
        return start..last
    }

    /**
     * Events on [day]: all-day ones first, then by start time. The same event
     * from two subscribed copies of a calendar (e.g. two "Holidays in Kenya")
     * is shown once.
     */
    fun forDay(events: List<CalEvent>, day: LocalDate, zone: ZoneId): List<CalEvent> =
        events.filter { day in days(it, zone) }
            .distinctBy { listOf(it.title.trim().lowercase(), it.begin, it.end, it.allDay) }
            .sortedWith(compareByDescending<CalEvent> { it.allDay }.thenBy { it.begin }.thenBy { it.title })

    /**
     * A calendar's name fit to show, or "" to hide it. Some phones store an
     * untranslated resource key (Xiaomi: "calendar_displayname_xiaomi").
     */
    fun calendarLabel(name: String): String {
        val n = name.trim()
        if (n.isEmpty() || n.startsWith("calendar_displayname")) return ""
        return n
    }

    /** Days of [month] that have anything on, for the dots under the month grid. */
    fun busyDays(events: List<CalEvent>, taskDays: Collection<LocalDate>, month: YearMonth, zone: ZoneId): Set<LocalDate> {
        val out = HashSet<LocalDate>()
        for (e in events) {
            val r = days(e, zone)
            var d = maxOf(r.start, month.atDay(1))
            val last = minOf(r.endInclusive, month.atEndOfMonth())
            while (d <= last) { out.add(d); d = d.plusDays(1) }
        }
        taskDays.filterTo(out) { YearMonth.from(it) == month }
        return out
    }

    /** Cells of a month grid in rows of 7, starting on [firstDay]; null pads the edges. */
    fun monthCells(month: YearMonth, firstDay: DayOfWeek): List<LocalDate?> {
        val first = month.atDay(1)
        val lead = (first.dayOfWeek.value - firstDay.value + 7) % 7
        val cells = ArrayList<LocalDate?>()
        repeat(lead) { cells.add(null) }
        for (d in 1..month.lengthOfMonth()) cells.add(month.atDay(d))
        while (cells.size % 7 != 0) cells.add(null)
        return cells
    }
}
