package com.walkalarm.app.core

import org.junit.Assert.assertEquals
import org.junit.Test

class RecentTimersTest {
    private val m = 60_000L

    @Test
    fun newestFirstAndCappedAtFive() {
        var r = emptyList<Long>()
        for (i in 1..7) r = RecentTimers.add(r, i * m)
        assertEquals(listOf(7, 6, 5, 4, 3).map { it * m }, r)
    }

    @Test
    fun reusingMovesToFrontWithoutDuplicate() {
        var r = listOf(5 * m, 10 * m, 3 * m)
        r = RecentTimers.add(r, 3 * m)
        assertEquals(listOf(3 * m, 5 * m, 10 * m), r)
    }

    @Test
    fun zeroIgnoredAndRemoveWorks() {
        val r = RecentTimers.add(listOf(5 * m), 0)
        assertEquals(listOf(5 * m), r)
        assertEquals(emptyList<Long>(), RecentTimers.remove(r, 5 * m))
    }

    @Test
    fun encodeDecodeRoundTripAndJunkTolerated() {
        val r = listOf(90_000L, 300_000L)
        assertEquals(r, RecentTimers.decode(RecentTimers.encode(r)))
        assertEquals(listOf(5L), RecentTimers.decode("x,5,,5,-3"))
        assertEquals(emptyList<Long>(), RecentTimers.decode(null))
    }
}
