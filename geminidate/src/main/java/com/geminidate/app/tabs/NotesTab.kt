package com.geminidate.app.tabs

import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.geminidate.app.MainActivity
import com.geminidate.app.R
import com.geminidate.app.core.DayText
import com.geminidate.app.core.Note
import com.geminidate.app.core.NoteLogic
import com.geminidate.app.data.TaskStore
import com.geminidate.app.ui.Motion
import com.walkalarm.app.ui.DotMatrixView
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Every note, newest edit first, with search. Day and task notes are marked. */
class NotesTab(private val a: MainActivity, parent: ViewGroup) : Tab {

    override val view: View = LayoutInflater.from(a).inflate(R.layout.tab_notes, parent, false)

    private val store = TaskStore.get(a)
    private val list: LinearLayout = view.findViewById(R.id.notes_list)
    private val search: EditText = view.findViewById(R.id.notes_search)

    init {
        view.findViewById<DotMatrixView>(R.id.heading).text = a.getString(R.string.heading_notes)
        view.findViewById<View>(R.id.notes_add).apply {
            Motion.pressable(this)
            setOnClickListener { Motion.tick(it); NotePanel.open(a, null) }
        }
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, before: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) = render(animate = true)
        })
    }

    override fun onShow() = render(animate = false)

    override fun onBack(): Boolean {
        if (search.text.isNotEmpty()) { search.setText(""); return true }
        return false
    }

    private fun render(animate: Boolean) {
        if (animate) Motion.list(list)
        list.removeAllViews()
        val all = NoteLogic.sorted(store.notes())
        val shown = NoteLogic.search(all, search.text.toString())
        if (shown.isEmpty()) {
            list.addView(TextView(a, null, 0, com.walkalarm.shared.R.style.Label).apply {
                setText(if (all.isEmpty()) R.string.no_notes else R.string.no_notes_found)
                setPadding(0, (16 * a.resources.displayMetrics.density).toInt(), 0, 0)
            })
            return
        }
        val tasks = store.all().associateBy { it.id }
        val today = LocalDate.now()
        val rs = shown.map { row(it, today, tasks[it.taskId]?.title) }
        rs.forEach { list.addView(it) }
        com.geminidate.app.ui.Cards.group(rs)
    }

    private fun row(n: Note, today: LocalDate, taskTitle: String?): View {
        val v = LayoutInflater.from(a).inflate(R.layout.row_note, list, false)
        v.findViewById<TextView>(R.id.note_title).text = NoteLogic.title(n)
        v.findViewById<TextView>(R.id.note_preview).apply {
            text = NoteLogic.preview(n)
            visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
        }
        val edited = Instant.ofEpochMilli(n.updated).atZone(ZoneId.systemDefault()).toLocalDate()
        val meta = buildList {
            n.day?.let { add(a.getString(R.string.note_meta_day, DayText.due(it, today))) }
            taskTitle?.let { add(a.getString(R.string.note_meta_task, it)) }
            add(a.getString(R.string.note_meta_edited, DayText.ago(edited, today)))
        }
        v.findViewById<TextView>(R.id.note_meta).text = meta.joinToString(" · ")
        Motion.pressable(v)
        v.setOnClickListener { Motion.tick(it); NotePanel.open(a, n) }
        return v
    }
}
