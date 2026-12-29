package com.walkalarm.app.link

import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import com.walkalarm.app.AlarmScheduler
import com.walkalarm.app.AlarmStore
import com.walkalarm.app.core.Link
import com.walkalarm.app.core.WakeOnce
import com.walkalarm.app.core.WakePlan
import java.time.LocalDate

/**
 * GeminiDate asks here when Walk Clock rings on a date, sets a one-off
 * wake time for one date, and hands over walk reminders to ring. Only callers holding the shared signature
 * permission get through; there are no tables, only [call].
 */
class LinkProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val c = context ?: return null
        if (c.checkCallingPermission(Link.PERMISSION) != PackageManager.PERMISSION_GRANTED) {
            throw SecurityException("needs ${Link.PERMISSION}")
        }
        val store = AlarmStore(c)
        return when (method) {
            Link.METHOD_RINGS_ON -> {
                val date = LocalDate.ofEpochDay(extras?.getLong(Link.EXTRA_DAY) ?: return null)
                val once = store.wakeOnce
                val t = WakePlan.ringsOn(date, store.enabled, store.hour, store.minute, store.days, once)
                Bundle().apply {
                    putBoolean(Link.KEY_ENABLED, store.enabled)
                    putInt(Link.KEY_MINUTE_OF_DAY, t?.let { it.hour * 60 + it.minute } ?: -1)
                    putBoolean(Link.KEY_IS_ONCE, once?.date == date)
                }
            }
            Link.METHOD_SET_WAKE_ONCE -> {
                val e = extras ?: return null
                val hour = e.getInt(Link.EXTRA_HOUR, -1)
                val minute = e.getInt(Link.EXTRA_MINUTE, -1)
                require(hour in 0..23 && minute in 0..59) { "bad time" }
                store.wakeOnce = WakeOnce(LocalDate.ofEpochDay(e.getLong(Link.EXTRA_DAY)), hour, minute)
                next(AlarmScheduler.scheduleDaily(c))
            }
            Link.METHOD_SET_WALK_REMINDER -> {
                val e = extras ?: return null
                val r = com.walkalarm.app.core.WalkReminder(e.getLong(Link.EXTRA_ID, -1), e.getLong(Link.EXTRA_AT, 0), e.getString(Link.EXTRA_TITLE).orEmpty())
                require(r.id > 0) { "bad id" }
                val ok = com.walkalarm.app.core.WalkReminders.accepts(r.at, System.currentTimeMillis())
                if (ok) {
                    store.walkReminders = com.walkalarm.app.core.WalkReminders.put(store.walkReminders, r)
                    AlarmScheduler.scheduleReminders(c)
                }
                Bundle().apply { putBoolean(Link.KEY_OK, ok) }
            }
            Link.METHOD_CANCEL_WALK_REMINDER -> {
                val id = extras?.getLong(Link.EXTRA_ID, -1) ?: return null
                store.walkReminders = com.walkalarm.app.core.WalkReminders.remove(store.walkReminders, id)
                AlarmScheduler.cancelReminder(c, id)
                Bundle().apply { putBoolean(Link.KEY_OK, true) }
            }
            Link.METHOD_CLEAR_WAKE_ONCE -> {
                store.wakeOnce = null
                next(AlarmScheduler.scheduleDaily(c))
            }
            else -> null
        }
    }

    private fun next(at: Long?) = Bundle().apply { putLong(Link.KEY_NEXT, at ?: -1L) }

    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, s: String?, a: Array<out String>?): Int = 0
}
