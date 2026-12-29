package com.geminidate.app.core

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * "First event 9:00. Set Walk Clock to 7:30?": the evening-before suggestion.
 * Only ever earlier: a wake alarm that's already early enough is left alone.
 */
object WakeSuggest {

    data class Suggestion(val date: LocalDate, val event: CalEvent, val eventAt: LocalTime, val wakeAt: LocalTime, val ringsAt: LocalTime?)

    const val DEFAULT_LEAD_MINUTES = 90
    val LEADS = listOf(60, 90, 120)

    /**
     * For [date] (tomorrow): its earliest timed event that you're going to
     * (not all-day, not shown as free, not declined), and a wake time [leadMinutes]
     * before it, rounded down to 5 minutes. Null if Walk Clock's alarm is off, if it
     * already rings by then on [date] ([ringsAt], which includes a one-off), or if
     * the wake time would fall on the day before.
     */
    fun suggest(
        date: LocalDate, events: List<CalEvent>, zone: ZoneId,
        alarmEnabled: Boolean, ringsAt: LocalTime?, leadMinutes: Int = DEFAULT_LEAD_MINUTES,
    ): Suggestion? {
        if (!alarmEnabled) return null
        val first = events
            .filter { !it.allDay && !it.free && !it.declined }
            .map { it to Instant.ofEpochMilli(it.begin).atZone(zone) }
            .filter { it.second.toLocalDate() == date }
            .minByOrNull { it.second }
            ?: return null
        val start = first.second.toLocalTime()
        val startMin = start.hour * 60 + start.minute
        val wakeMin = ((startMin - leadMinutes) / 5) * 5
        if (startMin - leadMinutes < 0) return null
        val wake = LocalTime.of(wakeMin / 60, wakeMin % 60)
        if (ringsAt != null && !ringsAt.isAfter(wake)) return null
        return Suggestion(date, first.first, start.withSecond(0).withNano(0), wake, ringsAt)
    }
}
