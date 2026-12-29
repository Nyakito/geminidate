package com.geminidate.app.core

import java.time.LocalDate

/**
 * A plain-text note. A note can belong to a day (the Day tab's note for that
 * date) or to a task; otherwise it stands alone in the Notes tab.
 */
data class Note(
    val id: Long = 0,
    val body: String,
    /** The day this is the note for, or null. One note per day. */
    val day: LocalDate? = null,
    val taskId: Long? = null,
    /** Last edit (epoch ms). */
    val updated: Long = 0,
    val created: Long = 0,
)

object NoteLogic {

    /** The first non-blank line, trimmed: the note's title in lists. */
    fun title(n: Note): String =
        n.body.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: ""

    /** What follows the title, on one line, for a list preview. */
    fun preview(n: Note, max: Int = 80): String {
        val lines = n.body.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val rest = lines.drop(1).joinToString(" ")
        return if (rest.length <= max) rest else rest.take(max - 1).trimEnd() + "…"
    }

    /** Nothing worth keeping: an emptied note is deleted rather than saved. */
    fun isEmpty(body: String): Boolean = body.isBlank()

    /** Newest edit first. */
    fun sorted(notes: List<Note>): List<Note> = notes.sortedByDescending { it.updated }

    /** Notes containing every word of [query], case ignored. */
    fun search(notes: List<Note>, query: String): List<Note> {
        val words = query.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return notes
        return notes.filter { n -> val b = n.body.lowercase(); words.all { it in b } }
    }
}
