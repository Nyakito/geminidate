package com.geminidate.app.core

import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Labels for dates: capitals for the dot-matrix headings, sentence case everywhere else.
 * English by default; pass a locale to localise.
 */
object DayText {

    /** Dot-matrix day heading, e.g. "TUE 29". */
    fun heading(d: LocalDate, locale: Locale = Locale.US): String =
        "${d.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)} ${d.dayOfMonth}".uppercase(locale)

    /** Line under the heading, e.g. "December 2026 · Today". */
    fun subheading(d: LocalDate, today: LocalDate, locale: Locale = Locale.US): String {
        val month = "${d.month.getDisplayName(TextStyle.FULL, locale)} ${d.year}"
        val rel = relative(d, today)
        return if (rel != null) "$month · $rel" else month
    }

    fun relative(d: LocalDate, today: LocalDate): String? = when (ChronoUnit.DAYS.between(today, d)) {
        0L -> "Today"
        1L -> "Tomorrow"
        -1L -> "Yesterday"
        else -> null
    }

    /**
     * Short due label for a task row: Today, Tomorrow, 3 days late, Fri, 2 Jan,
     * and 2 Jan 2028 only when it's far enough off for the year to matter.
     */
    fun due(d: LocalDate?, today: LocalDate, locale: Locale = Locale.US): String {
        if (d == null) return ""
        val days = ChronoUnit.DAYS.between(today, d)
        relative(d, today)?.let { return it }
        if (days < 0) return "${-days} days late"
        if (days < 7) return d.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
        val short = "${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.SHORT, locale)}"
        return if (d.year == today.year || days < 180) short else "$short ${d.year}"
    }

    /** When something happened, to follow "Edited": today, yesterday, 3 days ago, or 2 Jan. */
    fun ago(d: LocalDate, today: LocalDate, locale: Locale = Locale.US): String {
        val days = ChronoUnit.DAYS.between(d, today)
        return when {
            days <= 0L -> "today"
            days == 1L -> "yesterday"
            days < 7 -> "$days days ago"
            else -> "${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.SHORT, locale)}" + if (d.year == today.year) "" else " ${d.year}"
        }
    }

    /** "weekly" or "WEEKLY" to "Weekly", for labels built from names. */
    fun sentence(s: String): String = s.lowercase().replaceFirstChar { it.titlecase() }

    /** Month title for the grid, e.g. "DEC 2026". */
    fun month(d: LocalDate, locale: Locale = Locale.US): String =
        "${d.month.getDisplayName(TextStyle.SHORT, locale)} ${d.year}".uppercase(locale)

    /** Clock time for dot matrix: "09:30" in 24-hour mode, "9:30" in 12-hour mode. */
    fun clock(hour: Int, minute: Int, is24: Boolean): String =
        if (is24) String.format(Locale.US, "%02d:%02d", hour, minute)
        else String.format(Locale.US, "%d:%02d", if (hour % 12 == 0) 12 else hour % 12, minute)

    /** Time with AM/PM in 12-hour mode, for labels: "9:30 PM", "21:30". */
    fun clockLabel(hour: Int, minute: Int, is24: Boolean): String =
        if (is24) clock(hour, minute, true) else clock(hour, minute, false) + if (hour < 12) " AM" else " PM"

    /** Focused time on a task row: "25 min", "1 h 5 min"; null under a minute. */
    fun focused(ms: Long): String? = if (ms < 60_000) null else duration((ms / 60_000).toInt())

    /** "45 min", "1 h", "1 h 30 min". */
    fun duration(minutes: Int): String {
        val h = minutes / 60
        val m = minutes % 60
        return when {
            h > 0 && m > 0 -> "$h h $m min"
            h > 0 -> "$h h"
            else -> "$m min"
        }
    }
}
