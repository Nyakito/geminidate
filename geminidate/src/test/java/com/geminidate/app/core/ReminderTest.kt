package com.geminidate.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class ReminderTest {
    private val now = LocalDateTime.of(2026, 12, 29, 10, 0)
    private val today = now.toLocalDate()
    private fun r(h: Int, d: LocalDate = today, repeat: Repeat = Repeat.NONE, fired: Long? = null, snooze: Long? = null) =
        Reminder(id = 1, title = "x", date = d, time = LocalTime.of(h, 0), repeat = repeat, firedAt = fired, snoozeUntil = snooze)

    @Test fun pendingOnlyWhenAheadAndNotRung() {
        assertTrue(ReminderLogic.pending(r(11), now))
        assertFalse(ReminderLogic.pending(r(9), now))
        assertFalse(ReminderLogic.pending(r(11, fired = 5), now))
    }

    @Test fun oneOffIsMarkedRung() {
        val after = ReminderLogic.afterFiring(r(10), now, 1234)
        assertEquals(1234L, after.firedAt)
        assertEquals(today, after.date)
    }

    @Test fun repeatingMovesToNextOccurrence() {
        val after = ReminderLogic.afterFiring(r(10, repeat = Repeat.DAILY), now, 1)
        assertEquals(today.plusDays(1), after.date)
        assertNull(after.firedAt)
    }

    @Test fun repeatingSkipsMissedOccurrences() {
        // Weekly, last due three weeks ago: next is the first one after now.
        val after = ReminderLogic.afterFiring(r(9, d = today.minusWeeks(3), repeat = Repeat.WEEKLY), now, 1)
        assertEquals(today.plusWeeks(1), after.date)
    }

    @Test fun missedOneOffRingsIfRecent() {
        assertTrue(ReminderLogic.missed(r(9), now))
        assertFalse(ReminderLogic.missed(r(9, d = today.minusDays(1)), now))
        assertFalse(ReminderLogic.missed(r(9, fired = 1), now))
        assertFalse(ReminderLogic.missed(r(11), now))
    }

    @Test fun catchUpOnlyForPastRepeating() {
        assertEquals(today.plusDays(1), ReminderLogic.catchUp(r(9, repeat = Repeat.DAILY), now)!!.date)
        assertNull(ReminderLogic.catchUp(r(11, repeat = Repeat.DAILY), now))
        assertNull(ReminderLogic.catchUp(r(9), now))
    }

    @Test fun groups() {
        val a = r(11).copy(id = 1)
        val b = r(9, fired = 1).copy(id = 2)
        val c = r(8, repeat = Repeat.DAILY, d = today.plusDays(1)).copy(id = 3)
        val d = r(9, fired = 1, snooze = 99).copy(id = 4)
        val g = ReminderLogic.group(listOf(a, b, c, d), now)
        assertEquals(listOf(4L, 1L, 3L), g.upcoming.map { it.id })
        assertEquals(listOf(2L), g.earlier.map { it.id })
    }

    @Test fun walkSuggestion() {
        assertTrue(ReminderLogic.suggestsWalk("Evening walk"))
        assertTrue(ReminderLogic.suggestsWalk("Go for a run"))
        assertFalse(ReminderLogic.suggestsWalk("Call Walker"))
        assertFalse(ReminderLogic.suggestsWalk("Dentist"))
    }

    @Test fun categoryGuess() {
        assertEquals(Category.HEALTH, ReminderLogic.guessCategory("Take meds"))
        assertEquals(Category.WORK, ReminderLogic.guessCategory("Team meeting"))
        assertEquals(Category.SOCIAL, ReminderLogic.guessCategory("Mum's birthday"))
        assertEquals(Category.ERRAND, ReminderLogic.guessCategory("Buy groceries"))
        assertEquals(Category.GENERAL, ReminderLogic.guessCategory("Think"))
    }

    @Test fun resolveNoDate() {
        assertEquals(today, ReminderLogic.resolve(null, LocalTime.of(15, 0), Repeat.NONE, now))
        assertEquals(today.plusDays(1), ReminderLogic.resolve(null, LocalTime.of(9, 0), Repeat.NONE, now))
    }

    @Test fun resolveNeverInThePast() {
        assertNull(ReminderLogic.resolve(today.minusDays(2), LocalTime.of(9, 0), Repeat.NONE, now))
        assertNull(ReminderLogic.resolve(today, LocalTime.of(9, 0), Repeat.NONE, now))
        assertEquals(today.plusDays(3), ReminderLogic.resolve(today.plusDays(3), LocalTime.of(9, 0), Repeat.NONE, now))
        // A repeating one moves on to its next time.
        assertEquals(today.plusWeeks(1), ReminderLogic.resolve(today, LocalTime.of(9, 0), Repeat.WEEKLY, now))
    }

    @Test fun snoozeDoesNotSkipAnOccurrence() {
        val rung = ReminderLogic.afterFiring(r(10, repeat = Repeat.DAILY), now, 1).copy(snoozeUntil = 99)
        val after = ReminderLogic.afterSnooze(rung)
        assertNull(after.snoozeUntil)
        assertEquals(today.plusDays(1), after.date)
    }
}
