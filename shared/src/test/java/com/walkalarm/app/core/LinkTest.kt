package com.walkalarm.app.core

import org.junit.Assert.assertEquals
import org.junit.Test

class LinkTest {
    @Test fun focusNameIsTidied() {
        assertEquals("Write the report", Link.focusName("  Write   the\nreport "))
    }

    @Test fun longNamesAreCut() {
        val n = Link.focusName("a".repeat(60))
        assertEquals(Link.MAX_NAME, n.length)
        assertEquals('…', n.last())
    }
}
