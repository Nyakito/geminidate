package com.walkalarm.app.core

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/** A wake time for one date only ("tomorrow 7:30"), set from GeminiDate's suggestion. */
data class WakeOnce(val date: LocalDate, val hour: Int, val minute: Int) {
    val time: LocalTime get() = LocalTime.of(hour, minute)
}

/**
 * When Walk Clock rings: the repeating alarm, except that on a [WakeOnce]'s date
 * the one-off replaces it. The one-off rings even if the repeating alarm is off
 * or doesn't ring that weekday; the repeating alarm's settings never change.
 */
object WakePlan {

    /** The next ring strictly after [now], or null. */
    fun next(now: ZonedDateTime, enabled: Boolean, hour: Int, minute: Int, days: Int, once: WakeOnce?): ZonedDateTime? {
        val onceAt = once?.let { it.date.atTime(it.hour, it.minute).atZone(now.zone) }?.takeIf { it.isAfter(now) }
        val daily = if (enabled) nextDaily(now, hour, minute, days, skip = once?.date) else null
        return listOfNotNull(onceAt, daily).minOrNull()
    }

    /** What time Walk Clock rings on [date], or null if it doesn't. */
    fun ringsOn(date: LocalDate, enabled: Boolean, hour: Int, minute: Int, days: Int, once: WakeOnce?): LocalTime? = when {
        once?.date == date -> once.time
        enabled && AlarmDays.isOn(days, date.dayOfWeek) -> LocalTime.of(hour, minute)
        else -> null
    }

    /** A one-off is kept for its whole day (so the repeating alarm stays skipped), then dropped. */
    fun isOver(once: WakeOnce, today: LocalDate): Boolean = once.date.isBefore(today)

    private fun nextDaily(now: ZonedDateTime, hour: Int, minute: Int, days: Int, skip: LocalDate?): ZonedDateTime? {
        if (days and AlarmDays.EVERY_DAY == 0) return null
        val today = now.toLocalDate()
        for (i in 0..8) {
            val date = today.plusDays(i.toLong())
            if (date == skip || !AlarmDays.isOn(days, date.dayOfWeek)) continue
            val at = date.atTime(hour, minute).atZone(now.zone)
            if (at.isAfter(now)) return at
        }
        return null
    }
}
