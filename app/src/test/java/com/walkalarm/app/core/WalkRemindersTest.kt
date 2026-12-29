package com.walkalarm.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WalkRemindersTest {

    @Test fun roundTrip() {
        val list = listOf(WalkReminder(1, 1000, "Walk the dog"), WalkReminder(22, 5000, "Evening\trun\nnow"))
        val back = WalkReminders.decode(WalkReminders.encode(list))
        assertEquals(listOf(WalkReminder(1, 1000, "Walk the dog"), WalkReminder(22, 5000, "Evening run now")), back)
    }

    @Test fun decodeSkipsJunk() {
        assertEquals(emptyList<WalkReminder>(), WalkReminders.decode(null))
        assertEquals(emptyList<WalkReminder>(), WalkReminders.decode(""))
        assertEquals(listOf(WalkReminder(3, 9, "")), WalkReminders.decode("x\t1\ta\n3\t9"))
    }

    @Test fun putReplacesSameId() {
        val list = WalkReminders.put(listOf(WalkReminder(1, 1000, "a"), WalkReminder(2, 2000, "b")), WalkReminder(1, 3000, "a"))
        assertEquals(listOf(WalkReminder(2, 2000, "b"), WalkReminder(1, 3000, "a")), list)
        assertEquals(listOf(WalkReminder(1, 3000, "a")), WalkReminders.remove(list, 2))
    }

    @Test fun refusesTimesLongPast() {
        assertTrue(WalkReminders.accepts(10_000, 10_000 + 30_000))
        assertFalse(WalkReminders.accepts(10_000, 10_000 + 120_000))
    }

    @Test fun afterRestartRingsRecentMissesOnly() {
        val now = 100 * 60 * 60_000L
        val recent = WalkReminder(1, now - 60_000, "recent")
        val old = WalkReminder(2, now - WalkReminders.MISSED_GRACE_MS - 1, "old")
        val ahead = WalkReminder(3, now + 60_000, "ahead")
        val s = WalkReminders.afterRestart(listOf(ahead, old, recent), now)
        assertEquals(listOf(recent), s.ring)
        assertEquals(listOf(ahead), s.keep)
    }
}
