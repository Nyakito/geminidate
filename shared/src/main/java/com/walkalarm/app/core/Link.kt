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

    /** Longest name passed to NovaMode; it heads the Nova screen and the notification. */
    const val MAX_NAME = 40

    fun focusName(title: String): String {
        val t = title.trim().replace(Regex("\\s+"), " ")
        return if (t.length <= MAX_NAME) t else t.take(MAX_NAME - 1).trimEnd() + "…"
    }
}
