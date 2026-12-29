package com.walkalarm.app.core

/** A GeminiDate walk reminder that Walk Clock rings: one occurrence, at [at] (epoch ms). */
data class WalkReminder(val id: Long, val at: Long, val title: String)

/**
 * The walk reminders GeminiDate has handed over. GeminiDate stays in charge:
 * it hands over one occurrence at a time and moves a repeating one on when
 * Walk Clock reports that it rang.
 */
object WalkReminders {

    /** A reminder is walked off sooner than the wake alarm (same as GeminiDate's own). */
    const val METRES = 30.0

    /** One missed while the phone was off still rings within this time. */
    const val MISSED_GRACE_MS = 12 * 60 * 60_000L

    /** How far in the past a handed-over time may be (clock skew, a slow call); older ones are refused. */
    const val PAST_SLACK_MS = 60_000L

    /** One per line: id, time, title, tab-separated. Tabs and line breaks in titles become spaces. */
    fun encode(list: List<WalkReminder>): String =
        list.joinToString("\n") { "${it.id}\t${it.at}\t${it.title.replace(Regex("[\\t\\r\\n]+"), " ")}" }

    fun decode(s: String?): List<WalkReminder> =
        (s ?: "").split('\n').mapNotNull { line ->
            val p = line.split('\t', limit = 3)
            val id = p.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
            val at = p.getOrNull(1)?.toLongOrNull() ?: return@mapNotNull null
            WalkReminder(id, at, p.getOrNull(2) ?: "")
        }

    /** Adds [r], replacing any occurrence with the same id. */
    fun put(list: List<WalkReminder>, r: WalkReminder): List<WalkReminder> =
        list.filter { it.id != r.id } + r

    fun remove(list: List<WalkReminder>, id: Long): List<WalkReminder> = list.filter { it.id != id }

    /** Whether a handed-over time can still be rung. */
    fun accepts(at: Long, now: Long): Boolean = at >= now - PAST_SLACK_MS

    /**
     * After a restart: [ring] were missed while the phone was off and still
     * ring once; [keep] are still ahead; anything older than the grace is dropped.
     */
    data class Split(val ring: List<WalkReminder>, val keep: List<WalkReminder>)

    fun afterRestart(list: List<WalkReminder>, now: Long): Split = Split(
        ring = list.filter { it.at <= now && now - it.at <= MISSED_GRACE_MS }.sortedBy { it.at },
        keep = list.filter { it.at > now },
    )
}
