package com.geminidate.app.core

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.Month

/**
 * Finds dates, times and repeats in plain English, offline:
 * "dentist fri 3pm", "call mum tomorrow at 6", "pay rent 1st jan",
 * "gym every mon 7:30", "check oven in 20 min".
 *
 * Used by quick add (title + when) and by the notification scanner, which only
 * offers a reminder when an explicit time is found and it lies in the future.
 */
object TimeParser {

    data class Result(
        /** The text with the date/time words taken out. */
        val title: String,
        val date: LocalDate?,
        /** Null when no time of day was given (a whole-day task). */
        val time: LocalTime?,
        val repeat: Repeat,
        /** False when only a time was written and the day was filled in (today, or tomorrow if passed). */
        val dayGiven: Boolean = true,
    ) {
        val at: LocalDateTime? get() = if (date != null && time != null) date.atTime(time) else null
    }

    private const val DAY_RE =
        "monday|mon|tuesday|tues|tue|wednesday|wed|thursday|thurs|thur|thu|friday|fri|saturday|sat|sunday|sun"
    private const val MONTH_RE =
        "january|jan|february|feb|march|mar|april|apr|may|june|jun|july|jul|august|aug|september|sept|sep|october|oct|november|nov|december|dec"

    private val relative = Regex(
        """\bin\s+(\d{1,3}|an?|one|two|three|four|five|ten|fifteen|twenty|thirty|half\s+an?)\s*(minutes?|mins?|m|hours?|hrs?|h|days?|weeks?)\b"""
    )
    private val repeatRe = Regex(
        """\bevery\s+(day|weekday|week|month|year|$DAY_RE)\b|\b(daily|weekly|monthly|yearly|annually|weekdays)\b"""
    )
    private val dayWord = Regex("""\b(today|tonight|tomorrow|tmrw|tmr)\b""")
    // Short "sat"/"sun" are only days after on/next/this/by (not "I sat in the sun").
    private val weekday = Regex(
        """\b(?:(on|next|this|by)\s+)?(monday|mon|tuesday|tues|tue|wednesday|wed|thursday|thurs|thur|thu|friday|fri|saturday|sunday|(?<=(?:on|next|this|by)\s)(?:sat|sun))\b"""
    )
    private val dayMonth = Regex("""\b(?:on\s+)?(\d{1,2})(?:st|nd|rd|th)?\s+($MONTH_RE)\b""")
    private val monthDay = Regex("""\b(?:on\s+)?($MONTH_RE)\s+(\d{1,2})(?:st|nd|rd|th)?\b""")
    private val ampm = Regex("""(?<![\d:.$])(?:\bat\s+)?\b(\d{1,2})(?:[:.](\d{2}))?\s*(a\.?m\.?|p\.?m\.?)(?![a-z])""")
    private val clock24 = Regex("""(?<![\d:.$£€])(?:\bat\s+)?\b([01]?\d|2[0-3]):([0-5]\d)\b(?![:\d]|\s*(?:am|pm))""")
    private val named = Regex("""(?:\bat\s+)?\b(noon|midday|midnight)\b""")
    private val atHour = Regex("""\bat\s+(\d{1,2})\b(?![:.\d]|\s*(?:%|percent|am|pm|a\.m|p\.m))""")

    /** Messages that carry codes, not plans. */
    private val codeLike = Regex("""\b(otp|one[- ]time|verification|verify|passcode|password|security code|login code|pin)\b""")

    fun parse(text: String, now: LocalDateTime): Result {
        val low = text.lowercase()
        val cut = ArrayList<IntRange>()
        fun take(m: MatchResult) { cut.add(m.range) }
        fun free(r: IntRange) = cut.none { it.first <= r.last && r.first <= it.last }
        fun first(re: Regex): MatchResult? = re.findAll(low).firstOrNull { free(it.range) }

        val today = now.toLocalDate()
        var date: LocalDate? = null
        var time: LocalTime? = null
        var repeat = Repeat.NONE
        var tonight = false
        var weekdayTarget: Pair<DayOfWeek, Boolean>? = null // day, "next"

        relative.find(low)?.let { m ->
            take(m)
            val n = when (val q = m.groupValues[1].replace(Regex("\\s+"), " ")) {
                "a", "an", "one" -> 1L; "two" -> 2L; "three" -> 3L; "four" -> 4L; "five" -> 5L
                "ten" -> 10L; "fifteen" -> 15L; "twenty" -> 20L; "thirty" -> 30L
                "half a", "half an" -> 30L
                else -> q.toLong()
            }
            val unit = m.groupValues[2]
            val halfHour = m.groupValues[1].startsWith("half")
            when {
                unit.startsWith("m") || halfHour -> now.plusMinutes(n).let { date = it.toLocalDate(); time = it.toLocalTime().withSecond(0).withNano(0) }
                unit.startsWith("h") -> now.plusHours(n).let { date = it.toLocalDate(); time = it.toLocalTime().withSecond(0).withNano(0) }
                unit.startsWith("d") -> date = today.plusDays(n)
                unit.startsWith("w") -> date = today.plusWeeks(n)
            }
        }

        first(repeatRe)?.let { m ->
            take(m)
            val w = m.groupValues[1].ifEmpty { m.groupValues[2] }
            repeat = when (w) {
                "day", "daily" -> Repeat.DAILY
                "weekday", "weekdays" -> Repeat.WEEKDAYS
                "week", "weekly" -> Repeat.WEEKLY
                "month", "monthly" -> Repeat.MONTHLY
                "year", "yearly", "annually" -> Repeat.YEARLY
                else -> { weekdayTarget = dayOf(w) to false; Repeat.WEEKLY }
            }
        }

        if (date == null) first(dayWord)?.let { m ->
            take(m)
            when (m.value) {
                "today" -> date = today
                "tonight" -> { date = today; tonight = true }
                else -> date = today.plusDays(1)
            }
        }

        if (date == null && weekdayTarget == null) first(weekday)?.let { m ->
            take(m)
            weekdayTarget = dayOf(m.groupValues[2]) to (m.groupValues[1] == "next")
        }

        if (date == null && weekdayTarget == null) {
            val dm = first(dayMonth)
            val md = first(monthDay)
            val pick = listOfNotNull(dm, md).minByOrNull { it.range.first }
            if (pick != null) {
                val (d, mon) = if (pick === dm) pick.groupValues[1] to pick.groupValues[2] else pick.groupValues[2] to pick.groupValues[1]
                val month = monthOf(mon)
                val day = d.toInt()
                if (day in 1..month.maxLength()) {
                    take(pick)
                    var c = runCatching { LocalDate.of(today.year, month, day) }.getOrNull()
                    if (c != null && c < today) c = runCatching { LocalDate.of(today.year + 1, month, day) }.getOrNull()
                    date = c
                }
            }
        }

        // Time of day, if none came from "in N hours".
        var ambiguousHour: Int? = null
        if (time == null) {
            val m1 = first(ampm)
            val m2 = first(clock24)
            val m3 = first(named)
            val m4 = first(atHour)
            val hit = listOfNotNull(m1, m2, m3, m4).minByOrNull { it.range.first }
            when {
                hit == null -> Unit
                hit === m1 -> {
                    val h = hit.groupValues[1].toInt()
                    val min = hit.groupValues[2].ifEmpty { "0" }.toInt()
                    if (h in 1..12 && min in 0..59) {
                        take(hit)
                        val pm = hit.groupValues[3].startsWith("p")
                        time = LocalTime.of((h % 12) + if (pm) 12 else 0, min)
                    }
                }
                hit === m2 -> { take(hit); time = LocalTime.of(hit.groupValues[1].toInt(), hit.groupValues[2].toInt()) }
                hit === m3 -> { take(hit); time = if (hit.groupValues[1] == "midnight") LocalTime.MIDNIGHT else LocalTime.NOON }
                hit === m4 -> {
                    val h = hit.groupValues[1].toInt()
                    if (h in 0..23) {
                        take(hit)
                        if (h in 1..12) ambiguousHour = h else time = LocalTime.of(h, 0)
                    }
                }
            }
        }

        // Settle the weekday now that we know whether a time was given.
        weekdayTarget?.let { (dow, next) ->
            var d = today
            while (d.dayOfWeek != dow) d = d.plusDays(1)
            if (next && d == today) d = d.plusDays(7)
            if (!next && d == today) {
                val t = time ?: ambiguousHour?.let { pickHour(it, false) }
                if (t != null && !today.atTime(t).isAfter(now)) d = d.plusDays(7)
            }
            date = d
        }

        val dayGiven = date != null || repeat != Repeat.NONE
        ambiguousHour?.let { h ->
            if (date == null || date == today) {
                // Earliest of h:00 and (h+12):00 still ahead today, else tomorrow morning-style guess.
                val cands = listOf(h % 12, (h % 12) + 12).distinct().map { LocalTime.of(it, 0) }.sorted()
                val ahead = cands.firstOrNull { today.atTime(it).isAfter(now) }
                if (tonight) {
                    time = LocalTime.of((h % 12) + 12, 0)
                } else if (ahead != null) {
                    time = ahead
                    if (date == null) date = today
                } else {
                    time = pickHour(h, false)
                    if (date == null) date = today.plusDays(1)
                }
            } else {
                time = pickHour(h, tonight)
            }
        }

        if (tonight && time == null) time = LocalTime.of(20, 0)
        if (time != null && date == null) {
            date = if (today.atTime(time).isAfter(now)) today else today.plusDays(1)
        }
        if (repeat != Repeat.NONE && date == null) date = today

        return Result(titleWithout(text, cut), date, time, repeat, dayGiven)
    }

    /** "at 3" with no am/pm: 1–7 mean afternoon/evening, 8–11 morning, 12 noon. */
    private fun pickHour(h: Int, evening: Boolean): LocalTime = when {
        evening -> LocalTime.of((h % 12) + 12, 0)
        h == 12 -> LocalTime.NOON
        h in 1..7 -> LocalTime.of(h + 12, 0)
        else -> LocalTime.of(h, 0)
    }

    /** One-time codes and passwords mention times ("valid till 10:30") but are never reminders. */
    fun looksLikeCode(text: String): Boolean = codeLike.containsMatchIn(text.lowercase())

    /**
     * A reminder worth offering for a notification, or null. Needs an explicit
     * time, in the future and within [horizon]; skips one-time codes.
     */
    fun reminderIn(text: String, now: LocalDateTime, horizon: Duration = Duration.ofDays(60)): Result? {
        val low = text.lowercase()
        if (codeLike.containsMatchIn(low)) return null
        val r = parse(text, now)
        val at = r.at ?: return null
        if (!at.isAfter(now) || at.isAfter(now.plus(horizon))) return null
        return r
    }

    private fun titleWithout(text: String, cut: List<IntRange>): String {
        val sb = StringBuilder()
        text.forEachIndexed { i, ch -> if (cut.none { i in it }) sb.append(ch) else sb.append(' ') }
        var t = sb.toString().replace(Regex("\\s+"), " ").trim()
        // Drop little words left hanging at either end, and stray punctuation.
        val dangling = Regex("""^(?:at|on|by|every|in|for|,|-|–|·)\s+|\s+(?:at|on|by|every|in|for|,|-|–|·)$""", RegexOption.IGNORE_CASE)
        repeat(3) { t = t.replace(dangling, "").trim() }
        t = t.trim(' ', ',', '-', '–', '·', ':')
        return t.replaceFirstChar { it.uppercaseChar() }
    }

    private fun dayOf(w: String): DayOfWeek = when (w.take(3)) {
        "mon" -> DayOfWeek.MONDAY
        "tue" -> DayOfWeek.TUESDAY
        "wed" -> DayOfWeek.WEDNESDAY
        "thu" -> DayOfWeek.THURSDAY
        "fri" -> DayOfWeek.FRIDAY
        "sat" -> DayOfWeek.SATURDAY
        else -> DayOfWeek.SUNDAY
    }

    private fun monthOf(w: String): Month = when (w.take(3)) {
        "jan" -> Month.JANUARY; "feb" -> Month.FEBRUARY; "mar" -> Month.MARCH; "apr" -> Month.APRIL
        "may" -> Month.MAY; "jun" -> Month.JUNE; "jul" -> Month.JULY; "aug" -> Month.AUGUST
        "sep" -> Month.SEPTEMBER; "oct" -> Month.OCTOBER; "nov" -> Month.NOVEMBER
        else -> Month.DECEMBER
    }
}
