package com.geminidate.app.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.random.Random

/**
 * Encouraging pop-ups while today's tasks are still open: a few a day, at
 * random times spread across the day (one in each part of it), each with a
 * positive line. The same day always gets the same times, so rescheduling
 * after a restart doesn't add extra ones.
 */
object Nudge {
    const val PER_DAY = 3
    val FROM: LocalTime = LocalTime.of(9, 0)
    val TO: LocalTime = LocalTime.of(20, 0)

    val MESSAGES = listOf(
        "You've got this.",
        "Small steps still count.",
        "One task at a time. Start with the easiest.",
        "Future you will thank you.",
        "Five focused minutes is a great start.",
        "You planned this day. Now own it.",
        "Progress, not perfection.",
        "Keep your promise to yourself.",
        "You're closer than you think.",
        "Tick one off and feel the difference.",
    )

    fun times(day: LocalDate): List<LocalTime> {
        val rnd = Random(day.toEpochDay() * 31 + 7)
        val span = (TO.toSecondOfDay() - FROM.toSecondOfDay()) / 60
        val slot = span / PER_DAY
        return (0 until PER_DAY).map { i -> FROM.plusMinutes((i * slot + rnd.nextInt(slot)).toLong()) }
    }

    /** The next nudge time strictly after [now]. */
    fun next(now: LocalDateTime): LocalDateTime {
        val today = now.toLocalDate()
        times(today).map { today.atTime(it) }.firstOrNull { it.isAfter(now) }?.let { return it }
        val tomorrow = today.plusDays(1)
        return tomorrow.atTime(times(tomorrow).first())
    }

    /** The positive line for the nudge at [at]. */
    fun title(at: LocalDateTime): String =
        MESSAGES[Random(at.toLocalDate().toEpochDay() * 1440 + at.hour * 60 + at.minute).nextInt(MESSAGES.size)]

    /** "3 left today: Report, Gym and Call mum. Pick one and commit to it." */
    fun text(open: List<String>): String {
        val names = open.take(3)
        val list = when (names.size) {
            0 -> ""
            1 -> names[0]
            else -> names.dropLast(1).joinToString(", ") + " and " + names.last()
        }
        val more = if (open.size > names.size) " (+${open.size - names.size} more)" else ""
        val left = if (open.size == 1) "1 left today" else "${open.size} left today"
        return "$left: $list$more. Pick one and commit to it."
    }
}
