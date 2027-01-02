package com.geminidate.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteTest {
    private fun n(body: String, updated: Long = 0, id: Long = 0, title: String = "") =
        Note(id = id, title = title, body = body, updated = updated)

    @Test fun ownTitleComesFirst() {
        assertEquals("Shopping", NoteLogic.title(n("milk\neggs", title = " Shopping ")))
        assertEquals("milk eggs", NoteLogic.preview(n("milk\neggs", title = "Shopping")))
    }

    @Test fun oldNotesSplitIntoTitleAndBody() {
        assertEquals("Shopping" to "milk\n\neggs", NoteLogic.split("\n  Shopping \nmilk\n\neggs\n"))
        assertEquals("I like the idea" to "", NoteLogic.split("I like the idea"))
        assertEquals("" to "", NoteLogic.split("  \n "))
    }

    @Test fun searchLooksInTheTitleToo() {
        assertEquals(1, NoteLogic.search(listOf(n("milk", title = "Shopping")), "shopping").size)
    }

    @Test fun titleIsFirstNonBlankLine() {
        assertEquals("Shopping", NoteLogic.title(n("\n  Shopping \nmilk\neggs")))
        assertEquals("", NoteLogic.title(n("  \n ")))
    }

    @Test fun previewJoinsTheRest() {
        assertEquals("milk eggs", NoteLogic.preview(n("Shopping\nmilk\n\neggs")))
        assertEquals("", NoteLogic.preview(n("Only a title")))
        val long = NoteLogic.preview(n("T\n" + "word ".repeat(40)), max = 20)
        assertEquals(20, long.length)
        assertTrue(long.endsWith("…"))
    }

    @Test fun emptyNotes() {
        assertTrue(NoteLogic.isEmpty(" ", "  \n\t"))
        assertFalse(NoteLogic.isEmpty("", "x"))
        assertFalse(NoteLogic.isEmpty("Title", ""))
    }

    @Test fun newestFirst() {
        val list = listOf(n("a", 1, 1), n("b", 3, 2), n("c", 2, 3))
        assertEquals(listOf(2L, 3L, 1L), NoteLogic.sorted(list).map { it.id })
    }

    @Test fun searchMatchesAllWords() {
        val list = listOf(n("Dentist on Friday", id = 1), n("Friday shopping", id = 2), n("Gym", id = 3))
        assertEquals(listOf(1L, 2L), NoteLogic.search(list, "friday").map { it.id })
        assertEquals(listOf(1L), NoteLogic.search(list, "FRIDAY dentist").map { it.id })
        assertEquals(3, NoteLogic.search(list, "  ").size)
    }
}
