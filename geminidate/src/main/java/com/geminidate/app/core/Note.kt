package com.geminidate.app.core

import java.time.LocalDate

/**
 * A plain-text note with a title and a body. A note can belong to a day (the Day tab's
 * note for that date) or to a task; otherwise it stands alone in the Notes tab.
 */
data class Note(
    val id: Long = 0,
    /** Its title; may be empty, and then lists use the body's first line. */
    val title: String = "",
    val body: String,
    /** The day this is the note for, or null. One note per day. */
    val day: LocalDate? = null,
    val taskId: Long? = null,
    /** Last edit (epoch ms). */
    val updated: Long = 0,
    val created: Long = 0,
)

object NoteLogic {

    /** The note's title in lists: its own title, or else the body's first non-blank line. */
    fun title(n: Note): String =
        n.title.trim().ifEmpty { n.body.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: "" }

    /** The body on one line, for a list preview (without the line used as the title, if any). */
    fun preview(n: Note, max: Int = 80): String {
        val lines = n.body.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val rest = (if (n.title.isBlank()) lines.drop(1) else lines).joinToString(" ")
        return if (rest.length <= max) rest else rest.take(max - 1).trimEnd() + "…"
    }

    /** Nothing worth keeping: an emptied note is deleted rather than saved. */
    fun isEmpty(title: String, body: String): Boolean = title.isBlank() && body.isBlank()

    /**
     * For notes written before titles: the first non-blank line becomes the title and the
     * lines after it the body, so nothing is lost.
     */
    fun split(old: String): Pair<String, String> {
        val lines = old.lines()
        val i = lines.indexOfFirst { it.isNotBlank() }
        if (i < 0) return "" to ""
        val rest = lines.drop(i + 1).joinToString("\n").trim { it == '\n' || it == '\r' }
        return lines[i].trim() to rest
    }

    /** Newest edit first. */
    fun sorted(notes: List<Note>): List<Note> = notes.sortedByDescending { it.updated }

    /** Notes containing every word of [query], case ignored. */
    fun search(notes: List<Note>, query: String): List<Note> {
        val words = query.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return notes
        return notes.filter { n -> val b = (n.title + "\n" + n.body).lowercase(); words.all { it in b } }
    }
}
