package com.geminidate.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class BirthdayTest {
    private val now = LocalDateTime.of(2026, 12, 30, 14, 0)

    @Test fun parsesWhatContactsStore() {
        assertEquals(Triple(3, 14, 1990), BirthdayPlan.parse("1990-03-14"))
        assertEquals(Triple(3, 14, null), BirthdayPlan.parse("--03-14"))
        assertEquals(Triple(3, 14, null), BirthdayPlan.parse("--0314"))
        assertEquals(Triple(3, 14, 1990), BirthdayPlan.parse("19900314"))
        assertEquals(Triple(2, 29, 2000), BirthdayPlan.parse("2000-02-29T00:00:00Z"))
        assertNull(BirthdayPlan.parse("14 March"))
        assertNull(BirthdayPlan.parse("1990-13-01"))
    }

    @Test fun nextDay() {
        assertEquals(LocalDate.of(2026, 12, 31), BirthdayPlan.next(12, 31, BirthdayPlan.AT, now))
        // Today at 9:00 has passed at 14:00: next year.
        assertEquals(LocalDate.of(2027, 12, 30), BirthdayPlan.next(12, 30, BirthdayPlan.AT, now))
        assertEquals(LocalDate.of(2026, 12, 30), BirthdayPlan.next(12, 30, LocalTime.of(18, 0), now))
        // 29 February: the 28th in 2027, the 29th in 2028.
        assertEquals(LocalDate.of(2027, 2, 28), BirthdayPlan.next(2, 29, BirthdayPlan.AT, now))
        assertEquals(LocalDate.of(2028, 2, 29), BirthdayPlan.next(2, 29, BirthdayPlan.AT, LocalDateTime.of(2027, 3, 1, 9, 0)))
    }

    @Test fun addsUpdatesAndRemoves() {
        val amina = Born("a1", "Amina Otieno", 3, 14, 1990)
        val first = BirthdayPlan.plan(emptyList(), listOf(amina), emptySet(), now)
        assertEquals(1, first.add.size)
        val r = first.add.single().copy(id = 7)
        assertEquals("Amina Otieno's birthday", r.title)
        assertEquals(Repeat.YEARLY, r.repeat)
        assertEquals(LocalDate.of(2027, 3, 14), r.date)
        assertTrue(BirthdayPlan.plan(listOf(r), listOf(amina), emptySet(), now).none)

        // Renamed, and you moved it to 8:00: the name follows, your time stays.
        val mine = r.copy(time = LocalTime.of(8, 0))
        val renamed = BirthdayPlan.plan(listOf(mine), listOf(amina.copy(name = "Amina O.")), emptySet(), now)
        assertEquals("Amina O.'s birthday", renamed.update.single().title)
        assertEquals(LocalTime.of(8, 0), renamed.update.single().time)

        // Gone from contacts.
        assertEquals(listOf(r), BirthdayPlan.plan(listOf(r), emptyList(), emptySet(), now).remove)
        // Deleted here: not made again.
        assertTrue(BirthdayPlan.plan(emptyList(), listOf(amina), setOf("a1"), now).add.isEmpty())
    }

    @Test fun followsTheContactWhenItsLookupKeyChanges() {
        // Made on the phone, then synced to an account: same raw contact, new lookup key.
        val local = Born("3455r2423-5D5D", "Amina Otieno", 3, 14, raw = 2423)
        val synced = local.copy(key = "3455i4724e9b")
        val r = BirthdayPlan.plan(emptyList(), listOf(local), emptySet(), now).add.single().copy(id = 7, time = LocalTime.of(8, 0))
        assertEquals("contact:3455r2423-5D5D 2423", r.source)

        // Kept, not doubled: the same reminder takes the new key and keeps your time.
        val moved = BirthdayPlan.plan(listOf(r), listOf(synced), emptySet(), now)
        assertTrue(moved.add.isEmpty() && moved.remove.isEmpty())
        assertEquals(7L, moved.update.single().id)
        assertEquals("contact:3455i4724e9b 2423", moved.update.single().source)
        assertEquals(LocalTime.of(8, 0), moved.update.single().time)

        // Deleted under the old key: still gone under the new one.
        val skipped = BirthdayPlan.skipKeys(r)
        assertEquals(setOf("3455r2423-5D5D", "raw:2423"), skipped)
        assertTrue(BirthdayPlan.plan(emptyList(), listOf(synced), skipped, now).add.isEmpty())
    }

    @Test fun readsRemindersMadeBeforeRawIds() {
        val old = Reminder(id = 2, title = "Amina Otieno's birthday", date = LocalDate.of(2027, 3, 14), time = BirthdayPlan.AT,
            repeat = Repeat.YEARLY, source = "contact:a1")
        assertEquals("a1", BirthdayPlan.keyOf(old))
        assertNull(BirthdayPlan.rawOf(old))
        // Matched by key; it gains the raw id.
        val ch = BirthdayPlan.plan(listOf(old), listOf(Born("a1", "Amina Otieno", 3, 14, raw = 9)), emptySet(), now)
        assertEquals("contact:a1 9", ch.update.single().source)
        assertEquals(setOf("a1"), BirthdayPlan.skipKeys(old))
    }

    @Test fun leavesOtherRemindersAlone() {
        val own = Reminder(id = 3, title = "Mum's birthday", date = LocalDate.of(2027, 5, 1), time = BirthdayPlan.AT, repeat = Repeat.YEARLY)
        assertTrue(BirthdayPlan.plan(listOf(own), emptyList(), emptySet(), now).none)
    }

    @Test fun yearlyRepeatAndWords() {
        assertEquals(LocalDate.of(2027, 3, 14), Repeat.YEARLY.next(LocalDate.of(2026, 3, 14)))
    }
}
