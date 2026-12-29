package com.geminidate.app

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import com.walkalarm.app.core.Link

/**
 * GeminiDate's side of the link to Walk Clock. Every feature checks that Walk
 * Clock is installed, new enough to have the entry point, and signed with the
 * same key (the permission is granted) before offering it.
 */
object WalkClockLink {

    private fun granted(c: Context): Boolean =
        c.checkSelfPermission(Link.PERMISSION) == PackageManager.PERMISSION_GRANTED

    private fun focusIntent(name: String, taskId: Long = -1): Intent =
        Intent(Link.ACTION_FOCUS).setPackage(Link.WALK_CLOCK)
            .putExtra(Link.EXTRA_NAME, Link.focusName(name))
            .putExtra(Link.EXTRA_TASK_ID, taskId)

    /** Walk Clock is here and can start a focus timer. */
    fun canFocus(c: Context): Boolean =
        granted(c) && c.packageManager.resolveActivity(focusIntent(""), 0) != null

    /** When Walk Clock rings on a date: [ringsAt] null if it doesn't. [isOnce] if that's a one-off from here. */
    data class Wake(val enabled: Boolean, val ringsAt: java.time.LocalTime?, val isOnce: Boolean)

    private val linkUri: android.net.Uri = android.net.Uri.parse("content://${Link.AUTHORITY}")

    private fun call(c: Context, method: String, extras: android.os.Bundle): android.os.Bundle? {
        if (!granted(c)) return null
        return try {
            c.contentResolver.call(linkUri, method, null, extras)
        } catch (e: Exception) {
            // Not installed, too old to have the provider, or not signed with the same key.
            Log.w("GeminiDate", "Walk Clock link: $method failed", e); null
        }
    }

    /** Off the main thread: it can start Walk Clock's process. Null if Walk Clock can't answer. */
    fun wakeOn(c: Context, date: java.time.LocalDate): Wake? {
        val b = call(c, Link.METHOD_RINGS_ON, android.os.Bundle().apply { putLong(Link.EXTRA_DAY, date.toEpochDay()) }) ?: return null
        val m = b.getInt(Link.KEY_MINUTE_OF_DAY, -1)
        return Wake(b.getBoolean(Link.KEY_ENABLED), if (m >= 0) java.time.LocalTime.of(m / 60, m % 60) else null, b.getBoolean(Link.KEY_IS_ONCE))
    }

    /** Walk Clock rings at [time] on [date] only; its daily alarm is untouched. */
    fun setWakeOnce(c: Context, date: java.time.LocalDate, time: java.time.LocalTime): Boolean =
        call(c, Link.METHOD_SET_WAKE_ONCE, android.os.Bundle().apply {
            putLong(Link.EXTRA_DAY, date.toEpochDay()); putInt(Link.EXTRA_HOUR, time.hour); putInt(Link.EXTRA_MINUTE, time.minute)
        }) != null

    fun clearWakeOnce(c: Context): Boolean = call(c, Link.METHOD_CLEAR_WAKE_ONCE, android.os.Bundle()) != null

    /**
     * Walk Clock rings this occurrence of walk reminder [id] at [at] on its own
     * walking screen. False if it can't (not installed, too old, not signed
     * with the same key, or the time is past): then GeminiDate rings it itself.
     */
    fun setWalkReminder(c: Context, id: Long, at: Long, title: String): Boolean =
        call(c, Link.METHOD_SET_WALK_REMINDER, android.os.Bundle().apply {
            putLong(Link.EXTRA_ID, id); putLong(Link.EXTRA_AT, at); putString(Link.EXTRA_TITLE, title)
        })?.getBoolean(Link.KEY_OK) == true

    /** False if Walk Clock couldn't be reached, so it may still ring it. */
    fun cancelWalkReminder(c: Context, id: Long): Boolean =
        call(c, Link.METHOD_CANCEL_WALK_REMINDER, android.os.Bundle().apply { putLong(Link.EXTRA_ID, id) })
            ?.getBoolean(Link.KEY_OK) == true

    /** Opens NovaMode's setup in Walk Clock, named after [title]; the focused time comes back to task [taskId]. */
    fun focus(a: Activity, title: String, taskId: Long = -1): Boolean = try {
        a.startActivity(focusIntent(title, taskId))
        true
    } catch (e: ActivityNotFoundException) {
        Log.w("GeminiDate", "Walk Clock can't start a focus timer", e); false
    } catch (e: SecurityException) {
        Log.w("GeminiDate", "Walk Clock isn't signed with the same key", e); false
    }
}
