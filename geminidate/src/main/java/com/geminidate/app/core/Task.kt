package com.geminidate.app.core

import java.time.DayOfWeek
import java.time.LocalDate

/** How a task comes back after it is ticked. */
enum class Repeat {
    NONE, DAILY, WEEKDAYS, WEEKLY, MONTHLY, YEARLY;

    /** The next due date after [due], or null for a one-off task. */
    fun next(due: LocalDate): LocalDate? = when (this) {
        NONE -> null
        DAILY -> due.plusDays(1)
        WEEKDAYS -> {
            var d = due.plusDays(1)
            while (d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY) d = d.plusDays(1)
            d
        }
        WEEKLY -> due.plusWeeks(1)
        // plusMonths clamps the 31st to the month's last day.
        MONTHLY -> due.plusMonths(1)
        // 29 February falls on the 28th in other years; birthday sync puts it back each leap year.
        YEARLY -> due.plusYears(1)
    }
}

data class Task(
    val id: Long = 0,
    val title: String,
    val due: LocalDate? = null,
    val repeat: Repeat = Repeat.NONE,
    val priority: Boolean = false,
    /** When it was ticked (epoch ms), or null while it is open. */
    val doneAt: Long? = null,
    val created: Long = 0,
    /** Focused time from Walk Clock's NovaMode sessions on this task (ms). */
    val focusMs: Long = 0,
) {
    val isDone: Boolean get() = doneAt != null
}

object TaskLogic {

    /** Ticks [task]: the ticked copy, plus the next occurrence for a repeating task. */
    fun complete(task: Task, now: Long): Pair<Task, Task?> {
        val done = task.copy(doneAt = now)
        // The next occurrence starts its own focus count.
        // A repeating task with no date starts from today's position: treat it as one-off.
        val nextDue = task.due?.let { task.repeat.next(it) } ?: return done to null
        return done to task.copy(id = 0, due = nextDue, doneAt = null, created = now, focusMs = 0)
    }

    data class Groups(
        val overdue: List<Task>,
        val today: List<Task>,
        val upcoming: List<Task>,
        val someday: List<Task>,
        val done: List<Task>,
    )

    private val openOrder = compareByDescending<Task> { it.priority }
        .thenBy { it.due ?: LocalDate.MAX }
        .thenBy { it.created }

    fun group(tasks: List<Task>, today: LocalDate): Groups {
        val open = tasks.filter { !it.isDone }.sortedWith(openOrder)
        return Groups(
            overdue = open.filter { it.due != null && it.due < today },
            today = open.filter { it.due == today },
            upcoming = open.filter { it.due != null && it.due > today },
            someday = open.filter { it.due == null },
            done = tasks.filter { it.isDone }.sortedByDescending { it.doneAt },
        )
    }

    /** Open tasks due on [day], plus, when [day] is today, everything overdue. */
    fun forDay(tasks: List<Task>, day: LocalDate, today: LocalDate): List<Task> =
        tasks.filter { t ->
            val due = t.due ?: return@filter false
            if (t.isDone) return@filter false
            due == day || (day == today && due < today)
        }.sortedWith(openOrder)
}
