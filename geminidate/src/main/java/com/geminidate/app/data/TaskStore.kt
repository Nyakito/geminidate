package com.geminidate.app.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.geminidate.app.core.Repeat
import com.geminidate.app.core.Task
import com.geminidate.app.core.TaskLogic
import java.time.LocalDate

/** Tasks in SQLite. Small enough to read whole on the main thread. */
class TaskStore private constructor(context: Context) :
    SQLiteOpenHelper(context, "geminidate.db", null, 1) {

    companion object {
        @Volatile private var instance: TaskStore? = null
        fun get(context: Context): TaskStore =
            instance ?: synchronized(this) {
                instance ?: TaskStore(context.applicationContext).also { instance = it }
            }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE tasks (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                due INTEGER,
                repeat TEXT NOT NULL DEFAULT 'NONE',
                priority INTEGER NOT NULL DEFAULT 0,
                done_at INTEGER,
                created INTEGER NOT NULL
            )"""
        )
        db.execSQL("CREATE INDEX tasks_due ON tasks(due)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    fun all(): List<Task> = readableDatabase.query("tasks", null, null, null, null, null, null).use { c ->
        val out = ArrayList<Task>(c.count)
        while (c.moveToNext()) out.add(c.toTask())
        out
    }

    fun byId(id: Long): Task? =
        readableDatabase.query("tasks", null, "id=?", arrayOf(id.toString()), null, null, null).use { c ->
            if (c.moveToFirst()) c.toTask() else null
        }

    /** Inserts when id is 0, otherwise updates. Returns the id. */
    fun save(t: Task): Long {
        val v = ContentValues().apply {
            put("title", t.title)
            if (t.due != null) put("due", t.due.toEpochDay()) else putNull("due")
            put("repeat", t.repeat.name)
            put("priority", if (t.priority) 1 else 0)
            if (t.doneAt != null) put("done_at", t.doneAt) else putNull("done_at")
            put("created", if (t.created != 0L) t.created else System.currentTimeMillis())
        }
        return if (t.id == 0L) {
            writableDatabase.insert("tasks", null, v)
        } else {
            writableDatabase.update("tasks", v, "id=?", arrayOf(t.id.toString()))
            t.id
        }
    }

    /** Ticks a task; a repeating one gets its next occurrence, in one transaction. */
    fun complete(t: Task) {
        val (done, next) = TaskLogic.complete(t, System.currentTimeMillis())
        val db = writableDatabase
        db.beginTransaction()
        try {
            save(done)
            next?.let { save(it) }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun reopen(t: Task) { save(t.copy(doneAt = null)) }

    fun delete(id: Long) { writableDatabase.delete("tasks", "id=?", arrayOf(id.toString())) }

    fun clearDone() { writableDatabase.delete("tasks", "done_at IS NOT NULL", null) }

    private fun Cursor.toTask(): Task {
        val dueIdx = getColumnIndexOrThrow("due")
        val doneIdx = getColumnIndexOrThrow("done_at")
        return Task(
            id = getLong(getColumnIndexOrThrow("id")),
            title = getString(getColumnIndexOrThrow("title")),
            due = if (isNull(dueIdx)) null else LocalDate.ofEpochDay(getLong(dueIdx)),
            repeat = runCatching { Repeat.valueOf(getString(getColumnIndexOrThrow("repeat"))) }.getOrDefault(Repeat.NONE),
            priority = getInt(getColumnIndexOrThrow("priority")) != 0,
            doneAt = if (isNull(doneIdx)) null else getLong(doneIdx),
            created = getLong(getColumnIndexOrThrow("created")),
        )
    }
}
