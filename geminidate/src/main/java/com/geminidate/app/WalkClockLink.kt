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

    private fun focusIntent(name: String): Intent =
        Intent(Link.ACTION_FOCUS).setPackage(Link.WALK_CLOCK).putExtra(Link.EXTRA_NAME, Link.focusName(name))

    /** Walk Clock is here and can start a focus timer. */
    fun canFocus(c: Context): Boolean =
        granted(c) && c.packageManager.resolveActivity(focusIntent(""), 0) != null

    /** Opens NovaMode's setup in Walk Clock, named after [title]. */
    fun focus(a: Activity, title: String): Boolean = try {
        a.startActivity(focusIntent(title))
        true
    } catch (e: ActivityNotFoundException) {
        Log.w("GeminiDate", "Walk Clock can't start a focus timer", e); false
    } catch (e: SecurityException) {
        Log.w("GeminiDate", "Walk Clock isn't signed with the same key", e); false
    }
}
