package com.geminidate.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class PlanTest {
    private val today = LocalDate.of(2026, 12, 29)
    private val tomorrow = today.plusDays(1)

    @Test fun planningMeansTomorrowFromMidAfternoon() {
        assertEquals(today, Plan.dayFor(today.atTime(14, 59)))
        assertEquals(tomorrow, Plan.dayFor(today.atTime(15, 0)))
        assertEquals(tomorrow, Plan.dayFor(today.atTime(22, 0)))
    }

    @Test fun wakeTaskOncePerDayAhead() {
        assertTrue(Plan.needsWakeTask(emptyList(), tomorrow, today))
        assertFalse(Plan.needsWakeTask(emptyList(), today, today))
        val ticked = Plan.wakeTask(tomorrow, 1).copy(id = 4, doneAt = 9)
        assertFalse(Plan.needsWakeTask(listOf(ticked), tomorrow, today))
        // Written by hand counts too.
        assertFalse(Plan.needsWakeTask(listOf(Task(id = 5, title = " wake up on TIME ", due = tomorrow)), tomorrow, today))
    }

    @Test fun wakeTaskComesFirst() {
        val tasks = listOf(
            Task(id = 1, title = "Gym", due = tomorrow, priority = true, created = 1),
            Plan.wakeTask(tomorrow, 5).copy(id = 2),
            Task(id = 3, title = "Read", due = tomorrow, created = 2),
        )
        assertEquals(listOf("Wake up on time", "Gym", "Read"), Plan.list(tasks, tomorrow, today).map { it.title })
    }

    @Test fun ticksOnlyTodaysOpenWakeTask() {
        val open = Plan.wakeTask(today, 1).copy(id = 7)
        assertEquals(7L, Plan.wakeTaskToTick(listOf(Plan.wakeTask(tomorrow, 1).copy(id = 8), open), today)?.id)
        assertNull(Plan.wakeTaskToTick(listOf(open.copy(doneAt = 3)), today))
    }

    @Test fun nextBedtime() {
        assertEquals(today.atTime(22, 0), Plan.nextBedtime(today.atTime(21, 59), 22 * 60))
        assertEquals(tomorrow.atTime(22, 0), Plan.nextBedtime(today.atTime(22, 0), 22 * 60))
    }
}

class NudgeTest {
    private val day = LocalDate.of(2026, 12, 29)

    @Test fun threeSpreadTimesInTheWindowSameEachTime() {
        val t = Nudge.times(day)
        assertEquals(Nudge.PER_DAY, t.size)
        assertEquals(t, Nudge.times(day))
        assertTrue(t.all { !it.isBefore(Nudge.FROM) && it.isBefore(Nudge.TO) })
        assertEquals(t, t.sorted())
        // One in each third of the day.
        val third = (Nudge.TO.toSecondOfDay() - Nudge.FROM.toSecondOfDay()) / 3
        t.forEachIndexed { i, x -> assertEquals(i, (x.toSecondOfDay() - Nudge.FROM.toSecondOfDay()) / third) }
    }

    @Test fun nextRollsToTomorrow() {
        val last = Nudge.times(day).last()
        val after = Nudge.next(day.atTime(last))
        assertEquals(day.plusDays(1).atTime(Nudge.times(day.plusDays(1)).first()), after)
        assertEquals(day.atTime(Nudge.times(day).first()), Nudge.next(day.atTime(LocalTime.of(6, 0))))
    }

    @Test fun text() {
        assertEquals("1 left today: Gym. Pick one and commit to it.", Nudge.text(listOf("Gym")))
        assertEquals(
            "4 left today: A, B and C (+1 more). Pick one and commit to it.",
            Nudge.text(listOf("A", "B", "C", "D")),
        )
        assertTrue(Nudge.title(LocalDateTime.of(day, LocalTime.of(10, 3))) in Nudge.MESSAGES)
    }
}
