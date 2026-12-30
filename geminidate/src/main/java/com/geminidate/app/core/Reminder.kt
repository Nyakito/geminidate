package com.geminidate.app.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** What a reminder is about. Each one has its own sound. */
enum class Category { GENERAL, WORK, HEALTH, SOCIAL, ERRAND, EVENT }

data class Reminder(
    val id: Long = 0,
    val title: String,
    /** Next time it rings, in local time (kept as date + time so DST and zone moves stay right). */
    val date: LocalDate,
    val time: LocalTime,
    val repeat: Repeat = Repeat.NONE,
    val category: Category = Category.GENERAL,
    /** Rings until you walk, like Walk Clock's alarm. Only for reminders about walking. */
    val walk: Boolean = false,
    /** When a one-off reminder rang (epoch ms); null until then. */
    val firedAt: Long? = null,
    /** Snoozed: rings again at this time (epoch ms). */
    val snoozeUntil: Long? = null,
    /** The task this reminder was made for (quick add "dentist fri 3pm"), if any. */
    val taskId: Long? = null,
    val created: Long = 0,
    /** Where it came from when GeminiDate made it itself: "contact:<lookup key>" for a contact's birthday. */
    val source: String? = null,
) {
    val at: LocalDateTime get() = date.atTime(time)
}

object ReminderLogic {

    /** Distance a walk reminder needs: shorter than the wake alarm's 50 m. */
    const val WALK_METRES = 30.0

    /** How long after a missed one-off (phone off) it still rings once it can. */
    const val MISSED_GRACE_MINUTES = 12 * 60L

    /** Whether the main alarm for [r] should still be set at [now]. */
    fun pending(r: Reminder, now: LocalDateTime): Boolean =
        r.firedAt == null && r.at.isAfter(now)

    /**
     * After [r] rings: a repeating reminder moves to its next occurrence after
     * [now] (skipping any missed ones); a one-off is marked as rung.
     */
    fun afterFiring(r: Reminder, now: LocalDateTime, nowMs: Long): Reminder {
        if (r.repeat == Repeat.NONE) return r.copy(firedAt = nowMs)
        var d = r.date
        while (!d.atTime(r.time).isAfter(now)) d = r.repeat.next(d) ?: break
        return r.copy(date = d)
    }

    /**
     * A one-off that should have rung while the phone was off or the app was
     * stopped, and is recent enough to ring now.
     */
    fun missed(r: Reminder, now: LocalDateTime): Boolean =
        r.firedAt == null && !r.at.isAfter(now) && r.at.isAfter(now.minusMinutes(MISSED_GRACE_MINUTES))

    /** A repeating reminder whose time passed while nothing was running: move it on, silently. */
    fun catchUp(r: Reminder, now: LocalDateTime): Reminder? {
        if (r.repeat == Repeat.NONE || r.at.isAfter(now)) return null
        var d = r.date
        while (!d.atTime(r.time).isAfter(now)) d = r.repeat.next(d) ?: return null
        return r.copy(date = d)
    }

    /**
     * When a reminder typed as [date] + [time] should ring. With no date, the
     * time is today if it's still ahead, else tomorrow. Null when a one-off
     * would already be in the past: it would ring at once as "missed".
     */
    fun resolve(date: LocalDate?, time: LocalTime, repeat: Repeat, now: LocalDateTime): LocalDate? {
        if (date == null) {
            val today = now.toLocalDate()
            return if (today.atTime(time).isAfter(now)) today else today.plusDays(1)
        }
        if (date.atTime(time).isAfter(now)) return date
        if (repeat == Repeat.NONE) return null
        var d: LocalDate = date
        while (!d.atTime(time).isAfter(now)) d = repeat.next(d) ?: return null
        return d
    }

    /** After a snooze rings: only the snooze is cleared, the main time already moved on. */
    fun afterSnooze(r: Reminder): Reminder = r.copy(snoozeUntil = null)

    data class Groups(val upcoming: List<Reminder>, val earlier: List<Reminder>)

    /** Upcoming (soonest first) and Earlier: one-offs that have rung but weren't marked done. */
    fun group(list: List<Reminder>, now: LocalDateTime): Groups {
        val earlier = list.filter { it.repeat == Repeat.NONE && (it.firedAt != null || !it.at.isAfter(now)) && it.snoozeUntil == null }
            .sortedByDescending { it.at }
        val upcoming = (list - earlier.toSet()).sortedBy { it.at }
        return Groups(upcoming, earlier)
    }

    /** Reminders that ring on [day] (their next time). */
    fun forDay(list: List<Reminder>, day: LocalDate): List<Reminder> =
        list.filter { it.date == day }.sortedBy { it.time }

    private val walkWords = Regex("""\b(walk|walking|run|running|jog|jogging|hike|steps|stroll)\b""", RegexOption.IGNORE_CASE)

    fun suggestsWalk(title: String): Boolean = walkWords.containsMatchIn(title)

    private val guesses = listOf(
        Category.HEALTH to Regex("""\b(meds?|medicine|pills?|tablets?|doctor|dentist|clinic|hospital|vitamins?|inhaler|insulin|physio|gym|workout)\b"""),
        Category.WORK to Regex("""\b(meeting|standup|call|email|report|deadline|client|interview|presentation|submit|invoice|project)\b"""),
        Category.SOCIAL to Regex("""\b(birthday|party|dinner|lunch|drinks|date|wedding|visit|mum|mom|dad|friends?|church)\b"""),
        Category.ERRAND to Regex("""\b(buy|shop|shopping|groceries|pick up|collect|pay|bills?|rent|bank|post|laundry|bins?)\b"""),
    )

    /** A first guess at the category from the title; the user can change it. */
    fun guessCategory(title: String): Category {
        val t = title.lowercase()
        return guesses.firstOrNull { it.second.containsMatchIn(t) }?.first ?: Category.GENERAL
    }
}
