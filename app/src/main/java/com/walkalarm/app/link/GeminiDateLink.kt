package com.walkalarm.app.link

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.util.Log
import com.walkalarm.app.core.Link

/** Walk Clock's side of the link to GeminiDate. */
object GeminiDateLink {

    private val uri: Uri = Uri.parse("content://${Link.GEMINIDATE_AUTHORITY}")

    private fun briefIntent(): Intent = Intent(Link.ACTION_BRIEF).setPackage(Link.GEMINIDATE)

    /**
     * Opens GeminiDate's morning brief, if it's installed, new enough and
     * signed with the same key. Call from a visible activity.
     */
    fun openBrief(a: Activity): Boolean {
        if (a.checkSelfPermission(Link.PERMISSION) != PackageManager.PERMISSION_GRANTED) return false
        if (a.packageManager.resolveActivity(briefIntent(), 0) == null) return false
        return try {
            a.startActivity(briefIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (e: Exception) {
            Log.w("WalkClock", "GeminiDate link: brief failed", e); false
        }
    }

    /**
     * Adds [ms] of focused time to GeminiDate task [taskId]. Off the main
     * thread. False if GeminiDate isn't there, isn't signed with the same key,
     * or the task was deleted.
     */
    fun addFocus(c: Context, taskId: Long, ms: Long): Boolean {
        if (c.checkSelfPermission(Link.PERMISSION) != PackageManager.PERMISSION_GRANTED) return false
        return try {
            val b = c.contentResolver.call(uri, Link.METHOD_ADD_FOCUS, null, Bundle().apply {
                putLong(Link.EXTRA_TASK_ID, taskId)
                putLong(Link.EXTRA_MS, ms)
            })
            b != null && b.getLong(Link.KEY_TOTAL, -1) >= 0
        } catch (e: Exception) {
            Log.w("WalkClock", "GeminiDate link: addFocus failed", e); false
        }
    }
}
