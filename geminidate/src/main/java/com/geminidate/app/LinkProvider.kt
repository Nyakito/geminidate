package com.geminidate.app

import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import com.geminidate.app.data.TaskStore
import com.geminidate.app.reminders.Reminders
import com.walkalarm.app.core.Link

/**
 * O'clock reports here when a NovaMode session started from a task ends
 * (its focused time is added to the task), and when a walk reminder it was
 * handed rings and is walked off. Only callers holding the shared
 * signature permission get through; there are no tables, only [call].
 */
class LinkProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val c = context ?: return null
        if (c.checkCallingPermission(Link.PERMISSION) != PackageManager.PERMISSION_GRANTED) {
            throw SecurityException("needs ${Link.PERMISSION}")
        }
        return when (method) {
            Link.METHOD_WALK_RANG -> {
                val e = extras ?: return null
                Reminders.rangInWalkClock(c, e.getLong(Link.EXTRA_ID, -1), e.getLong(Link.EXTRA_AT, 0))
                Bundle()
            }
            Link.METHOD_WOKE_UP -> {
                // O'clock's wake alarm was stopped (walk, sums or gentle): tick today's "Wake up on time".
                if (!c.getSystemService(android.os.UserManager::class.java).isUserUnlocked) return null
                val store = TaskStore.get(c)
                val t = com.geminidate.app.core.Plan.wakeTaskToTick(store.all(), java.time.LocalDate.now()) ?: return Bundle()
                Reminders.onTaskCompleted(c, t.id, store.complete(t))
                Bundle()
            }
            Link.METHOD_WALK_DONE -> {
                Reminders.done(c, extras?.getLong(Link.EXTRA_ID, -1) ?: return null)
                Bundle()
            }
            Link.METHOD_ADD_FOCUS -> {
                // Tasks are in normal storage, closed until the first unlock after a restart.
                if (!c.getSystemService(android.os.UserManager::class.java).isUserUnlocked) return null
                val e = extras ?: return null
                val id = e.getLong(Link.EXTRA_TASK_ID, -1)
                val ms = e.getLong(Link.EXTRA_MS, 0)
                if (id <= 0 || ms <= 0) return null
                val total = TaskStore.get(c).addFocus(id, ms) ?: return null
                Bundle().apply { putLong(Link.KEY_TOTAL, total) }
            }
            else -> null
        }
    }

    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, s: String?, a: Array<out String>?): Int = 0
}
