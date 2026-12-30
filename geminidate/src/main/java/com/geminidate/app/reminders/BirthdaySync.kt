package com.geminidate.app.reminders

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.UserManager
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.Data
import com.geminidate.app.core.BirthdayPlan
import com.geminidate.app.core.Born
import com.geminidate.app.core.Reminder
import java.time.LocalDateTime
import kotlin.concurrent.thread

/**
 * Birthdays from the phone's contacts (saved by OhanContacts or any other contacts app)
 * as yearly reminders. Off until you turn it on; it only reads contacts, never writes them.
 */
object BirthdaySync {
    private fun prefs(c: Context) = c.createDeviceProtectedStorageContext().getSharedPreferences("birthdays", Context.MODE_PRIVATE)

    fun on(c: Context) = prefs(c).getBoolean("on", false)
    fun allowed(c: Context) = c.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    /** Turning it on again brings back the ones you deleted; turning it off removes them all. */
    fun turn(c: Context, on: Boolean, done: (() -> Unit)? = null) {
        prefs(c).edit().putBoolean("on", on).apply { if (on) remove("skipped") }.apply()
        later(c, done = done)
    }

    fun skip(c: Context, r: Reminder) {
        val keys = BirthdayPlan.skipKeys(r).takeIf { it.isNotEmpty() } ?: return
        val p = prefs(c)
        p.edit().putStringSet("skipped", p.getStringSet("skipped", emptySet())!! + keys).apply()
    }

    /** Off the main thread, then [done] on it: every time, or with [always] off only when something changed. */
    fun later(c: Context, always: Boolean = true, done: (() -> Unit)? = null) {
        val app = c.applicationContext
        thread {
            val changed = runCatching { sync(app) }.onFailure { android.util.Log.w("GeminiDate", "birthday sync failed", it) }.getOrDefault(0)
            if (done != null && (always || changed > 0)) android.os.Handler(android.os.Looper.getMainLooper()).post(done)
        }
    }

    /** Returns how many reminders changed. Contacts open only after the first unlock. */
    @Synchronized
    fun sync(c: Context): Int {
        if (!c.getSystemService(UserManager::class.java).isUserUnlocked) return 0
        val store = ReminderStore.get(c)
        val people = if (on(c) && allowed(c)) read(c) else emptyList()
        // Off, or contacts no longer allowed: the birthdays it made go.
        val skipped = prefs(c).getStringSet("skipped", emptySet())!!
        val ch = BirthdayPlan.plan(store.all(), people, skipped, LocalDateTime.now())
        if (ch.none) return 0
        ch.remove.forEach { r -> ReminderScheduler.cancel(c, r.id); Notifier.cancel(c, r.id); store.delete(r.id) }
        (ch.add + ch.update).forEach { r ->
            val id = store.save(r)
            ReminderScheduler.schedule(c, r.copy(id = id))
        }
        return ch.add.size + ch.update.size + ch.remove.size
    }

    private fun read(c: Context): List<Born> {
        val out = ArrayList<Born>()
        c.contentResolver.query(
            Data.CONTENT_URI, arrayOf(Data.LOOKUP_KEY, Data.DISPLAY_NAME_PRIMARY, Event.START_DATE, Data.RAW_CONTACT_ID),
            "${Data.MIMETYPE}=? AND ${Event.TYPE}=?", arrayOf(Event.CONTENT_ITEM_TYPE, Event.TYPE_BIRTHDAY.toString()), null,
        )?.use { cur ->
            while (cur.moveToNext()) {
                val key = cur.getString(0) ?: continue
                val name = cur.getString(1)?.takeIf { it.isNotBlank() } ?: continue
                val (m, d, y) = BirthdayPlan.parse(cur.getString(2)) ?: continue
                out += Born(key, name, m, d, y, raw = cur.getLong(3))
            }
        }
        return out
    }
}
