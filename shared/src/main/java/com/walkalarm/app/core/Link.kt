package com.walkalarm.app.core

/**
 * How Walk Clock and GeminiDate talk to each other. Both apps declare
 * [PERMISSION] with protectionLevel="signature", so only apps signed with the
 * same key can use the entry points below, whichever app was installed first.
 */
object Link {
    const val WALK_CLOCK = "com.walkalarm.app"
    const val GEMINIDATE = "com.geminidate.app"
    const val PERMISSION = "com.walkalarm.permission.LINK"

    /** Walk Clock: open NovaMode's setup with [EXTRA_NAME] filled in ("Write report"). */
    const val ACTION_FOCUS = "com.walkalarm.app.action.FOCUS"
    const val EXTRA_NAME = "name"
    /** With [ACTION_FOCUS]: the GeminiDate task the session is for; its focused time goes back there. */
    const val EXTRA_TASK_ID = "taskId"

    /**
     * Walk Clock's provider, for GeminiDate's wake-time suggestion. Methods go
     * through ContentResolver.call(); each checks [PERMISSION] itself.
     */
    const val AUTHORITY = "com.walkalarm.app.link"
    /** Extras [EXTRA_DAY] (epoch day). Returns [KEY_ENABLED] and [KEY_MINUTE_OF_DAY] (-1 if it doesn't ring that day). */
    const val METHOD_RINGS_ON = "ringsOn"
    /** Extras [EXTRA_DAY], [EXTRA_HOUR], [EXTRA_MINUTE]: ring at that time on that date only. Returns [KEY_NEXT]. */
    const val METHOD_SET_WAKE_ONCE = "setWakeOnce"
    /** Drops the one-off; the daily alarm is untouched. Returns [KEY_NEXT]. */
    const val METHOD_CLEAR_WAKE_ONCE = "clearWakeOnce"
    /**
     * Extras [EXTRA_ID], [EXTRA_AT] (epoch ms), [EXTRA_TITLE]: ring this walk
     * reminder occurrence on Walk Clock's walking screen, replacing any with the
     * same id. Returns [KEY_OK]; false if the time is already past.
     */
    const val METHOD_SET_WALK_REMINDER = "setWalkReminder"
    /** Extra [EXTRA_ID]: don't ring it after all. One already ringing goes on. */
    const val METHOD_CANCEL_WALK_REMINDER = "cancelWalkReminder"
    const val EXTRA_ID = "id"
    const val EXTRA_AT = "at"
    const val EXTRA_TITLE = "title"
    const val KEY_OK = "ok"
    const val EXTRA_DAY = "day"
    const val EXTRA_HOUR = "hour"
    const val EXTRA_MINUTE = "minute"
    const val KEY_ENABLED = "enabled"
    const val KEY_MINUTE_OF_DAY = "minuteOfDay"
    /** Set when the time on that date is a one-off rather than the daily alarm. */
    const val KEY_IS_ONCE = "isOnce"
    /** Next ring in epoch ms, or -1. */
    const val KEY_NEXT = "next"

    /**
     * GeminiDate's provider, for Walk Clock. [METHOD_ADD_FOCUS] adds [EXTRA_MS]
     * of focused time to task [EXTRA_TASK_ID] and returns [KEY_TOTAL], or null
     * if the task is gone.
     */
    /** GeminiDate: the morning brief, opened by Walk Clock once the wake alarm is walked off. */
    const val ACTION_BRIEF = "com.geminidate.app.action.BRIEF"

    const val GEMINIDATE_AUTHORITY = "com.geminidate.app.link"
    const val METHOD_ADD_FOCUS = "addFocus"
    const val EXTRA_MS = "ms"
    /** Extras [EXTRA_ID], [EXTRA_AT]: Walk Clock started ringing that walk reminder; GeminiDate moves it on. */
    const val METHOD_WALK_RANG = "walkRang"
    /** Extra [EXTRA_ID]: its walk was done; GeminiDate finishes it (and ticks its task). */
    const val METHOD_WALK_DONE = "walkDone"
    /** Walk Clock's wake alarm was walked off: GeminiDate ticks today's "Wake up on time". */
    const val METHOD_WOKE_UP = "wokeUp"
    const val KEY_TOTAL = "total"

    /** Longest name passed to NovaMode; it heads the Nova screen and the notification. */
    const val MAX_NAME = 40

    fun focusName(title: String): String {
        val t = title.trim().replace(Regex("\\s+"), " ")
        return if (t.length <= MAX_NAME) t else t.take(MAX_NAME - 1).trimEnd() + "…"
    }
}
