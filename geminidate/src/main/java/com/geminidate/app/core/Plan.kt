package com.geminidate.app.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Planning the next day at bedtime. The list always starts with "Wake up on
 * time", written in for you; Walk Clock ticks it when its wake alarm is walked off.
 */
object Plan {
    const val WAKE_TASK = "Wake up on time"

    /** Bedtimes offered, as minutes of the day; 22:00 by default. */
    val BEDTIMES = listOf(21 * 60, 21 * 60 + 30, 22 * 60, 22 * 60 + 30, 23 * 60)
    const val DEFAULT_BEDTIME = 22 * 60

    /** From this hour on, planning means tomorrow. */
    const val TOMORROW_FROM_HOUR = 15

    fun isWakeTask(t: Task): Boolean = t.title.trim().equals(WAKE_TASK, ignoreCase = true)

    /** The day being planned at [now]: tomorrow from mid-afternoon on, else today. */
    fun dayFor(now: LocalDateTime): LocalDate =
        if (now.hour >= TOMORROW_FROM_HOUR) now.toLocalDate().plusDays(1) else now.toLocalDate()

    /** A day ahead with no wake task yet (open or ticked) gets one. */
    fun needsWakeTask(tasks: List<Task>, day: LocalDate, today: LocalDate): Boolean =
        day.isAfter(today) && tasks.none { isWakeTask(it) && it.due == day }

    fun wakeTask(day: LocalDate, now: Long): Task =
        Task(title = WAKE_TASK, due = day, priority = true, created = now)

    /** The list for [day]: the wake task first, then the rest in the usual order. */
    fun list(tasks: List<Task>, day: LocalDate, today: LocalDate): List<Task> =
        TaskLogic.forDay(tasks, day, today).sortedBy { if (isWakeTask(it)) 0 else 1 }

    /** Today's wake task, if it's still open. */
    fun wakeTaskToTick(tasks: List<Task>, today: LocalDate): Task? =
        tasks.firstOrNull { isWakeTask(it) && it.due == today && !it.isDone }

    /** The next bedtime strictly after [now]. */
    fun nextBedtime(now: LocalDateTime, minuteOfDay: Int): LocalDateTime {
        val t = now.toLocalDate().atTime(LocalTime.of(minuteOfDay / 60, minuteOfDay % 60))
        return if (t.isAfter(now)) t else t.plusDays(1)
    }
}
