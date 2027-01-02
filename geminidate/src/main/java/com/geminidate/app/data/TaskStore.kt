package com.geminidate.app.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.geminidate.app.core.Note
import com.geminidate.app.core.NoteLogic
import com.geminidate.app.core.Repeat
import com.geminidate.app.core.Task
import com.geminidate.app.core.TaskLogic
import java.time.LocalDate

/**
 * Tasks and notes in SQLite. Small enough to read whole on the main thread.
 *
 * Versions: 1 tasks; 2 adds notes; 3 adds tasks.focus_ms; 4 adds notes.title.
 */
class TaskStore private constructor(context: Context) :
    SQLiteOpenHelper(context, "geminidate.db", null, 4) {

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
                created INTEGER NOT NULL,
                focus_ms INTEGER NOT NULL DEFAULT 0
            )"""
        )
        db.execSQL("CREATE INDEX tasks_due ON tasks(due)")
        createNotes(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Each step brings one version up to the next; tasks are never touched.
        if (oldVersion < 2) createNotes(db)
        if (oldVersion < 3) db.execSQL("ALTER TABLE tasks ADD COLUMN focus_ms INTEGER NOT NULL DEFAULT 0")
        if (oldVersion in 2..3) addNoteTitles(db)
    }

    /** Version 4: notes get a title. Each old note's first line becomes its title. */
    private fun addNoteTitles(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE notes ADD COLUMN title TEXT NOT NULL DEFAULT ''")
        val old = db.query("notes", arrayOf("id", "body"), null, null, null, null, null).use { c ->
            buildList { while (c.moveToNext()) add(c.getLong(0) to c.getString(1)) }
        }
        for ((id, body) in old) {
            val (title, rest) = NoteLogic.split(body)
            db.update("notes", ContentValues().apply { put("title", title); put("body", rest) }, "id=?", arrayOf(id.toString()))
        }
    }

    private fun createNotes(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE notes (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL DEFAULT '',
                body TEXT NOT NULL,
                day INTEGER,
                task_id INTEGER,
                updated INTEGER NOT NULL,
                created INTEGER NOT NULL
            )"""
        )
        db.execSQL("CREATE UNIQUE INDEX notes_day ON notes(day) WHERE day IS NOT NULL")
    }

    // ---------------------------------------------------------------- notes

    fun notes(): List<Note> = readableDatabase.query("notes", null, null, null, null, null, null).use { c ->
        val out = ArrayList<Note>(c.count)
        while (c.moveToNext()) out.add(c.toNote())
        out
    }

    fun noteForDay(d: LocalDate): Note? = noteWhere("day=?", d.toEpochDay().toString())
    fun noteForTask(taskId: Long): Note? = noteWhere("task_id=?", taskId.toString())

    private fun noteWhere(where: String, arg: String): Note? =
        readableDatabase.query("notes", null, where, arrayOf(arg), null, null, null).use { c ->
            if (c.moveToFirst()) c.toNote() else null
        }

    /** Saves [n]; an emptied note is deleted instead. Returns its id, or 0 if deleted. */
    fun saveNote(n: Note): Long {
        if (NoteLogic.isEmpty(n.title, n.body)) {
            if (n.id != 0L) deleteNote(n.id)
            return 0
        }
        val now = System.currentTimeMillis()
        val v = ContentValues().apply {
            put("title", n.title.trim())
            put("body", n.body)
            if (n.day != null) put("day", n.day.toEpochDay()) else putNull("day")
            if (n.taskId != null) put("task_id", n.taskId) else putNull("task_id")
            put("updated", now)
            put("created", if (n.created != 0L) n.created else now)
        }
        return if (n.id == 0L) writableDatabase.insert("notes", null, v)
        else { writableDatabase.update("notes", v, "id=?", arrayOf(n.id.toString())); n.id }
    }

    fun deleteNote(id: Long) { writableDatabase.delete("notes", "id=?", arrayOf(id.toString())) }

    private fun Cursor.toNote(): Note {
        val day = getColumnIndexOrThrow("day")
        val task = getColumnIndexOrThrow("task_id")
        return Note(
            id = getLong(getColumnIndexOrThrow("id")),
            title = getString(getColumnIndexOrThrow("title")),
            body = getString(getColumnIndexOrThrow("body")),
            day = if (isNull(day)) null else LocalDate.ofEpochDay(getLong(day)),
            taskId = if (isNull(task)) null else getLong(task),
            updated = getLong(getColumnIndexOrThrow("updated")),
            created = getLong(getColumnIndexOrThrow("created")),
        )
    }

    // ---------------------------------------------------------------- tasks

    fun all(): List<Task> = readableDatabase.query("tasks", null, null, null, null, null, null).use { c ->
        val out = ArrayList<Task>(c.count)
        while (c.moveToNext()) out.add(c.toTask())
        out
    }

    fun byId(id: Long): Task? =
        readableDatabase.query("tasks", null, "id=?", arrayOf(id.toString()), null, null, null).use { c ->
            if (c.moveToFirst()) c.toTask() else null
        }

    /**
     * Adds [ms] of focused time to task [id], from O'clock. Returns the new
     * total, or null if there's no such task. save() never writes focus_ms, so
     * an open panel can't overwrite time added meanwhile.
     */
    fun addFocus(id: Long, ms: Long): Long? {
        writableDatabase.execSQL("UPDATE tasks SET focus_ms = focus_ms + ? WHERE id = ?", arrayOf<Any>(ms.coerceAtLeast(0), id))
        return byId(id)?.focusMs
    }

    /** Inserts when id is 0, otherwise updates (focus time aside). Returns the id. */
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
    /** Ticks [t]. Returns the id of the next occurrence for a repeating task, else null. */
    fun complete(t: Task): Long? {
        val (done, next) = TaskLogic.complete(t, System.currentTimeMillis())
        val db = writableDatabase
        db.beginTransaction()
        try {
            save(done)
            val nextId = next?.let { save(it) }
            // The task's note follows it to the next occurrence.
            if (nextId != null) {
                db.execSQL("UPDATE notes SET task_id=? WHERE task_id=?", arrayOf<Any>(nextId, t.id))
            }
            db.setTransactionSuccessful()
            return nextId
        } finally {
            db.endTransaction()
        }
    }

    fun reopen(t: Task) { save(t.copy(doneAt = null)) }

    /** Deletes the task and its note. */
    fun delete(id: Long) {
        writableDatabase.delete("tasks", "id=?", arrayOf(id.toString()))
        writableDatabase.delete("notes", "task_id=?", arrayOf(id.toString()))
    }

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
            focusMs = getLong(getColumnIndexOrThrow("focus_ms")),
        )
    }
}
