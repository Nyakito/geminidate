package com.walkalarm.app.core

import java.time.DayOfWeek
import java.time.ZonedDateTime

/**
 * Which weekdays the wake alarm rings on, as a bit mask: Monday is bit 0, Sunday bit 6.
 * 127 = every day.
 */
object AlarmDays {
    const val EVERY_DAY = 0b1111111
    const val WEEKDAYS = 0b0011111
    const val WEEKEND = 0b1100000

    /** Monday first. */
    val ORDER: List<DayOfWeek> = DayOfWeek.values().toList()

    fun bit(d: DayOfWeek): Int = 1 shl (d.value - 1)

    fun isOn(mask: Int, d: DayOfWeek): Boolean = mask and bit(d) != 0

    fun toggle(mask: Int, d: DayOfWeek): Int = mask xor bit(d)

    /**
     * Next time [hour]:[minute] falls on an allowed day, strictly after [now], in [now]'s zone
     * (so daylight-saving changes don't shift it). Null if no day is allowed.
     */
    fun next(now: ZonedDateTime, hour: Int, minute: Int, mask: Int): ZonedDateTime? {
        if (mask and EVERY_DAY == 0) return null
        val today = now.toLocalDate()
        for (i in 0..7) {
            val date = today.plusDays(i.toLong())
            if (!isOn(mask, date.dayOfWeek)) continue
            val at = date.atTime(hour, minute).atZone(now.zone)
            if (at.isAfter(now)) return at
        }
        return null
    }

    /** "EVERY DAY", "WEEKDAYS", "WEEKENDS", "MON WED FRI", or "NO DAYS". */
    fun summary(mask: Int, shortName: (DayOfWeek) -> String): String = when (mask and EVERY_DAY) {
        EVERY_DAY -> "EVERY DAY"
        WEEKDAYS -> "WEEKDAYS"
        WEEKEND -> "WEEKENDS"
        0 -> "NO DAYS"
        else -> ORDER.filter { isOn(mask, it) }.joinToString(" ") { shortName(it).uppercase() }
    }
}
