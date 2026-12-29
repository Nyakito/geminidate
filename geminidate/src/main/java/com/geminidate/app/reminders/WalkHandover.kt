package com.geminidate.app.reminders

import android.content.Context

/**
 * Which walk reminders Walk Clock rings for us (on its own walking screen).
 * In device-protected storage, because the ring path runs before the first
 * unlock after a restart.
 */
object WalkHandover {

    private fun prefs(c: Context) = c.createDeviceProtectedStorageContext()
        .getSharedPreferences("walk_handover", Context.MODE_PRIVATE)

    fun isHanded(c: Context, id: Long): Boolean = prefs(c).getBoolean(id.toString(), false)

    fun mark(c: Context, id: Long, handed: Boolean) {
        val e = prefs(c).edit()
        if (handed) e.putBoolean(id.toString(), true) else e.remove(id.toString())
        e.commit()
    }

    /** Walk Clock was removed or reset: nothing is handed over any more. */
    fun clear(c: Context) { prefs(c).edit().clear().commit() }
}
