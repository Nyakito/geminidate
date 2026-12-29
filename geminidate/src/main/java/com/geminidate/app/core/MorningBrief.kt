package com.geminidate.app.core

import java.time.LocalDate
import java.time.ZoneId

/**
 * What the morning brief shows after Walk Clock's wake alarm is walked off:
 * today's events, the tasks due today or late, and today's reminders still to ring.
 */
data class MorningBrief(
    val events: List<CalEvent>,
    val tasks: List<Task>,
    val reminders: List<Reminder>,
    /** Rows left out of each list by [MAX_ROWS]. */
    val moreEvents: Int,
    val moreTasks: Int,
    val moreReminders: Int,
    /** Of [tasks] plus [moreTasks], how many are late. */
    val late: Int,
) {
    val isEmpty: Boolean get() = events.isEmpty() && tasks.isEmpty() && reminders.isEmpty()

    /** "2 events · 3 tasks · 1 reminder"; empty when there's nothing. */
    fun summary(): String = listOfNotNull(
        count(events.size + moreEvents, "event"),
        count(tasks.size + moreTasks, "task"),
        count(reminders.size + moreReminders, "reminder"),
    ).joinToString(" · ")

    companion object {
        const val MAX_ROWS = 5

        private fun count(n: Int, word: String): String? = when (n) {
            0 -> null
            1 -> "1 $word"
            else -> "$n ${word}s"
        }

        fun build(
            today: LocalDate,
            zone: ZoneId,
            events: List<CalEvent>,
            tasks: List<Task>,
            reminders: List<Reminder>,
        ): MorningBrief {
            val ev = Agenda.forDay(events, today, zone).filter { !it.declined }
            val ts = TaskLogic.forDay(tasks, today, today)
            // A one-off that already rang (before the alarm) isn't still to come.
            val rs = ReminderLogic.forDay(reminders, today).filter { it.firedAt == null }
            return MorningBrief(
                events = ev.take(MAX_ROWS),
                tasks = ts.take(MAX_ROWS),
                reminders = rs.take(MAX_ROWS),
                moreEvents = (ev.size - MAX_ROWS).coerceAtLeast(0),
                moreTasks = (ts.size - MAX_ROWS).coerceAtLeast(0),
                moreReminders = (rs.size - MAX_ROWS).coerceAtLeast(0),
                late = ts.count { it.due != null && it.due < today },
            )
        }
    }
}
