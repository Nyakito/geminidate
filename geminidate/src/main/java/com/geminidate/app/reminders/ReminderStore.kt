package com.geminidate.app.reminders

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.geminidate.app.core.Category
import com.geminidate.app.core.Reminder
import com.geminidate.app.core.Repeat
import java.time.LocalDate
import java.time.LocalTime

/**
 * Reminders, in device-protected storage so they can be read and rung after
 * a reboot before the phone is first unlocked. Kept apart from tasks and notes,
 * which stay in normal (credential-encrypted) storage.
 */
class ReminderStore private constructor(context: Context) :
    SQLiteOpenHelper(context.createDeviceProtectedStorageContext(), "reminders.db", null, 2) {

    companion object {
        @Volatile private var instance: ReminderStore? = null
        fun get(context: Context): ReminderStore =
            instance ?: synchronized(this) {
                instance ?: ReminderStore(context.applicationContext).also { instance = it }
            }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE reminders (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                day INTEGER NOT NULL,
                minute INTEGER NOT NULL,
                repeat TEXT NOT NULL DEFAULT 'NONE',
                category TEXT NOT NULL DEFAULT 'GENERAL',
                walk INTEGER NOT NULL DEFAULT 0,
                fired_at INTEGER,
                snooze_until INTEGER,
                task_id INTEGER,
                created INTEGER NOT NULL,
                source TEXT
            )"""
        )
    }

    /** 2: where a reminder came from, for birthdays made from contacts. Existing rows keep everything. */
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) db.execSQL("ALTER TABLE reminders ADD COLUMN source TEXT")
    }

    fun all(): List<Reminder> = readableDatabase.query("reminders", null, null, null, null, null, null).use { c ->
        val out = ArrayList<Reminder>(c.count)
        while (c.moveToNext()) out.add(c.toReminder())
        out
    }

    fun byId(id: Long): Reminder? =
        readableDatabase.query("reminders", null, "id=?", arrayOf(id.toString()), null, null, null).use { c ->
            if (c.moveToFirst()) c.toReminder() else null
        }

    fun save(r: Reminder): Long {
        val v = ContentValues().apply {
            put("title", r.title)
            put("day", r.date.toEpochDay())
            put("minute", r.time.hour * 60 + r.time.minute)
            put("repeat", r.repeat.name)
            put("category", r.category.name)
            put("walk", if (r.walk) 1 else 0)
            if (r.firedAt != null) put("fired_at", r.firedAt) else putNull("fired_at")
            if (r.snoozeUntil != null) put("snooze_until", r.snoozeUntil) else putNull("snooze_until")
            if (r.taskId != null) put("task_id", r.taskId) else putNull("task_id")
            put("created", if (r.created != 0L) r.created else System.currentTimeMillis())
            if (r.source != null) put("source", r.source) else putNull("source")
        }
        return if (r.id == 0L) {
            writableDatabase.insert("reminders", null, v)
        } else {
            writableDatabase.update("reminders", v, "id=?", arrayOf(r.id.toString()))
            r.id
        }
    }

    fun delete(id: Long) { writableDatabase.delete("reminders", "id=?", arrayOf(id.toString())) }

    private fun Cursor.toReminder(): Reminder {
        val fired = getColumnIndexOrThrow("fired_at")
        val snooze = getColumnIndexOrThrow("snooze_until")
        val task = getColumnIndexOrThrow("task_id")
        val source = getColumnIndex("source")
        val minute = getInt(getColumnIndexOrThrow("minute"))
        return Reminder(
            id = getLong(getColumnIndexOrThrow("id")),
            title = getString(getColumnIndexOrThrow("title")),
            date = LocalDate.ofEpochDay(getLong(getColumnIndexOrThrow("day"))),
            time = LocalTime.of(minute / 60, minute % 60),
            repeat = runCatching { Repeat.valueOf(getString(getColumnIndexOrThrow("repeat"))) }.getOrDefault(Repeat.NONE),
            category = runCatching { Category.valueOf(getString(getColumnIndexOrThrow("category"))) }.getOrDefault(Category.GENERAL),
            walk = getInt(getColumnIndexOrThrow("walk")) != 0,
            firedAt = if (isNull(fired)) null else getLong(fired),
            snoozeUntil = if (isNull(snooze)) null else getLong(snooze),
            taskId = if (isNull(task)) null else getLong(task),
            created = getLong(getColumnIndexOrThrow("created")),
            source = if (source < 0 || isNull(source)) null else getString(source),
        )
    }
}
