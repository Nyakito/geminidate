package com.geminidate.app.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Turns another app's notification into a reminder to offer ("Dentist · Fri
 * 15:00?"), or null. Nothing is ever added without the user saying yes.
 */
object Suggest {

    data class Offer(val title: String, val date: LocalDate, val time: LocalTime, val repeat: Repeat)

    private const val MAX_TITLE = 60

    /**
     * [from] is the notification's title (often the sender), [text] its body.
     * A day and a time: offered if ahead and within two months. A time with no
     * day: offered only for later today, since "at 5" sent at 6 pm is about a
     * time already gone.
     */
    fun offer(from: String?, text: String, now: LocalDateTime): Offer? {
        if (text.isBlank() || TimeParser.looksLikeCode(text)) return null
        val r = TimeParser.reminderIn(text, now) ?: return null
        val time = r.time ?: return null
        val date = r.date ?: return null
        // No day written: the parser moves a passed time to tomorrow, but here that's a guess.
        if (!r.dayGiven && date != now.toLocalDate()) return null
        return Offer(titleFor(r.title, from), date, time, r.repeat)
    }

    /** What's left of the message; the sender if that's too little to go on. */
    private fun titleFor(rest: String, from: String?): String {
        val t = rest.trim()
        val pick = if (t.length >= 3) t else from?.trim().orEmpty().ifEmpty { t }
        return if (pick.length <= MAX_TITLE) pick else pick.take(MAX_TITLE - 1).trimEnd() + "…"
    }

    /** The same message (by app and text) is offered once, even if the app posts it again. */
    fun key(pkg: String, text: String): String = pkg + ":" + text.trim().lowercase().hashCode()
}
