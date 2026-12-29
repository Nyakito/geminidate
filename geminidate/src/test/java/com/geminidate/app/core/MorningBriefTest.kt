package com.geminidate.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class MorningBriefTest {
    private val zone = ZoneId.of("Africa/Nairobi")
    private val today = LocalDate.of(2026, 12, 30)

    private fun at(d: LocalDate, h: Int, m: Int = 0) = d.atTime(h, m).atZone(zone).toInstant().toEpochMilli()
    private fun event(title: String, d: LocalDate, h: Int, declined: Boolean = false) =
        CalEvent(1, title, at(d, h), at(d, h + 1), false, 0, "", declined = declined)

    @Test fun todayOnlyAndNotDeclined() {
        val b = MorningBrief.build(
            today, zone,
            listOf(event("Standup", today, 9), event("Skipped", today, 10, declined = true), event("Tomorrow", today.plusDays(1), 9)),
            emptyList(), emptyList(),
        )
        assertEquals(listOf("Standup"), b.events.map { it.title })
    }

    @Test fun lateTasksCountAndDoneOnesDont() {
        val b = MorningBrief.build(
            today, zone, emptyList(),
            listOf(
                Task(id = 1, title = "Late", due = today.minusDays(2)),
                Task(id = 2, title = "Today", due = today),
                Task(id = 3, title = "Done", due = today, doneAt = 5),
                Task(id = 4, title = "Later", due = today.plusDays(3)),
                Task(id = 5, title = "Someday"),
            ),
            emptyList(),
        )
        assertEquals(setOf("Late", "Today"), b.tasks.map { it.title }.toSet())
        assertEquals(1, b.late)
    }

    @Test fun remindersStillToRing() {
        val b = MorningBrief.build(
            today, zone, emptyList(), emptyList(),
            listOf(
                Reminder(id = 1, title = "Pills", date = today, time = LocalTime.of(5, 0), firedAt = 1),
                Reminder(id = 2, title = "Call", date = today, time = LocalTime.of(15, 0)),
                Reminder(id = 3, title = "Next week", date = today.plusDays(7), time = LocalTime.of(9, 0)),
            ),
        )
        assertEquals(listOf("Call"), b.reminders.map { it.title })
    }

    @Test fun capsRowsAndCountsTheRest() {
        val tasks = (1..8).map { Task(id = it.toLong(), title = "T$it", due = today) }
        val b = MorningBrief.build(today, zone, emptyList(), tasks, emptyList())
        assertEquals(MorningBrief.MAX_ROWS, b.tasks.size)
        assertEquals(3, b.moreTasks)
        assertEquals("8 tasks", b.summary())
    }

    @Test fun summaryWording() {
        val b = MorningBrief.build(
            today, zone, listOf(event("A", today, 9), event("B", today, 11)),
            listOf(Task(id = 1, title = "x", due = today)),
            emptyList(),
        )
        assertEquals("2 events · 1 task", b.summary())
        val empty = MorningBrief.build(today, zone, emptyList(), emptyList(), emptyList())
        assertTrue(empty.isEmpty)
        assertEquals("", empty.summary())
    }
}
