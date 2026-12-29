package com.geminidate.app

import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import com.geminidate.app.data.TaskStore
import com.walkalarm.app.core.Link

/**
 * Walk Clock reports here when a NovaMode session started from a task ends,
 * and its focused time is added to the task. Only callers holding the shared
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
            Link.METHOD_ADD_FOCUS -> {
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
