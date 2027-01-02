package com.geminidate.app.tabs

import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.TextView
import com.geminidate.app.MainActivity
import com.geminidate.app.R
import com.geminidate.app.core.Note
import com.geminidate.app.core.Task
import com.geminidate.app.data.TaskStore
import com.geminidate.app.ui.Motion
import com.walkalarm.app.ui.DotMatrixView
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Writing a note: a title, then the body. There is no Save: it saves a moment after you stop typing
 * and again when the panel closes, so nothing is lost if the app is closed.
 * An emptied note is deleted.
 */
object NotePanel {

    private const val SAVE_DELAY_MS = 600L

    /** Opens [existing], or a new note for [day] or [task] (or a plain one). */
    fun open(a: MainActivity, existing: Note?, day: LocalDate? = null, task: Task? = null) {
        val store = TaskStore.get(a)
        // A day or a task has one note: open that one if it's there.
        val start = existing
            ?: day?.let { store.noteForDay(it) }
            ?: task?.let { store.noteForTask(it.id) }
        val noteDay = start?.day ?: day
        val noteTask = start?.taskId ?: task?.id
        var id = start?.id ?: 0L
        var deleted = false
        val handler = Handler(Looper.getMainLooper())

        lateinit var title: EditText
        lateinit var body: EditText
        // What's saved, so a note that was only read keeps its "Edited" date.
        var savedHead = start?.title ?: ""
        var savedText = start?.body ?: ""
        fun save() {
            handler.removeCallbacksAndMessages(null)
            if (deleted) return
            val head = title.text.toString()
            val text = body.text.toString()
            if (head == savedHead && text == savedText) return
            if (id == 0L && head.isBlank() && text.isBlank()) return
            savedHead = head
            savedText = text
            id = store.saveNote(Note(id = id, title = head, body = text, day = noteDay, taskId = noteTask, created = start?.created ?: 0))
        }

        val p = a.openPanel(R.layout.panel_note) { save() }
        title = p.findViewById(R.id.note_title)
        body = p.findViewById(R.id.note_body)
        p.findViewById<DotMatrixView>(R.id.heading).text = when {
            noteDay != null -> com.geminidate.app.core.DayText.heading(noteDay)
            else -> a.getString(R.string.heading_note)
        }
        val context = p.findViewById<TextView>(R.id.note_context)
        val taskTitle = noteTask?.let { store.byId(it)?.title }
        context.text = when {
            noteDay != null -> a.getString(
                R.string.note_for_day,
                noteDay.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault())),
            )
            taskTitle != null -> a.getString(R.string.note_for_task, taskTitle)
            else -> ""
        }
        context.visibility = if (context.text.isEmpty()) View.GONE else View.VISIBLE

        title.setText(start?.title ?: "")
        body.setText(start?.body ?: "")
        body.setSelection(body.text.length)
        val saveSoon = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, before: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                handler.removeCallbacksAndMessages(null)
                handler.postDelayed({ save() }, SAVE_DELAY_MS)
            }
        }
        title.addTextChangedListener(saveSoon)
        body.addTextChangedListener(saveSoon)
        // One line to type (Enter goes on to the body), but a long title wraps instead of scrolling.
        title.setHorizontallyScrolling(false)
        title.maxLines = 3
        // Enter in the title goes on to the body.
        title.setOnEditorActionListener { _, _, _ -> body.requestFocus(); body.setSelection(body.text.length); true }

        p.findViewById<View>(R.id.note_done).setOnClickListener { Motion.confirm(it); a.closePanel() }
        p.findViewById<View>(R.id.note_delete).apply {
            visibility = if (start != null) View.VISIBLE else View.INVISIBLE
            setOnClickListener {
                Motion.confirm(it)
                deleted = true
                handler.removeCallbacksAndMessages(null)
                if (id != 0L) store.deleteNote(id)
                a.closePanel()
            }
        }
        // A new note starts at its title; an existing one where you left off, at the end of the body.
        val first = if (title.text.isEmpty() && body.text.isEmpty()) title else body
        first.requestFocus()
        first.post {
            a.getSystemService(android.view.inputmethod.InputMethodManager::class.java).showSoftInput(first, 0)
        }
    }
}
