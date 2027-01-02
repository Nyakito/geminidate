package com.geminidate.app.tabs

import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.geminidate.app.MainActivity
import com.geminidate.app.R
import com.geminidate.app.core.Task
import com.geminidate.app.core.TaskLogic
import com.geminidate.app.data.TaskStore
import com.geminidate.app.ui.Motion
import com.walkalarm.app.ui.DotMatrixView
import com.geminidate.app.core.ReminderLogic
import com.geminidate.app.core.TimeParser
import com.geminidate.app.reminders.Reminders
import java.time.LocalDate
import java.time.LocalDateTime
import com.walkalarm.shared.R as SharedR

/** All tasks, grouped Overdue, Today, Upcoming, Someday and Done, with quick add. */
class TasksTab(private val a: MainActivity, parent: ViewGroup) : Tab {

    override val view: View = LayoutInflater.from(a).inflate(R.layout.tab_tasks, parent, false)

    private val store = TaskStore.get(a)
    private val list: LinearLayout = view.findViewById(R.id.tasks_list)
    private val quick: EditText = view.findViewById(R.id.tasks_quick)
    private val rows = TaskRows(a) { render(animate = true) }
    private val headers = HashMap<String, View>()
    private var showDone = false

    init {
        view.findViewById<DotMatrixView>(R.id.heading).text = a.getString(R.string.tab_tasks)
        quick.setOnEditorActionListener { _, actionId, event ->
            val enter = actionId == EditorInfo.IME_ACTION_DONE ||
                (event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
            if (!enter) return@setOnEditorActionListener false
            val text = quick.text.toString().trim()
            if (text.isNotEmpty()) {
                // "Pay rent 1st jan", "gym every mon": dates and repeats come out of the title.
                val r = TimeParser.parse(text, LocalDateTime.now())
                val title = r.title.ifBlank { text }
                // "3pm" with no day means the next 3pm, which may be tomorrow.
                val due = r.time?.let { ReminderLogic.resolve(r.date, it, r.repeat, LocalDateTime.now()) }
                    ?: r.date ?: LocalDate.now()
                val id = store.save(Task(title = title, due = due, repeat = r.repeat))
                if (r.time != null && Reminders.addFromQuickAdd(a, title, r, taskId = id) != null) a.ensureNotifications()
                quick.setText("")
                Motion.confirm(quick)
                render(animate = true)
            }
            // Keep the keyboard up for the next one.
            true
        }
    }

    override fun onShow() = render(animate = false)

    private fun header(key: String, text: String, red: Boolean = false, action: String? = null, onAction: (() -> Unit)? = null, onTap: (() -> Unit)? = null): View {
        val v = headers.getOrPut(key) { LayoutInflater.from(a).inflate(R.layout.group_heading, list, false) }
        (v.parent as? ViewGroup)?.removeView(v)
        v.findViewById<TextView>(R.id.group_name).apply {
            this.text = text
            setTextColor(a.getColor(if (red) SharedR.color.red else SharedR.color.grey))
        }
        v.findViewById<TextView>(R.id.group_action).apply {
            visibility = if (action != null) View.VISIBLE else View.GONE
            this.text = action
            setOnClickListener { Motion.tick(it); onAction?.invoke() }
        }
        if (onTap != null) v.setOnClickListener { Motion.tick(it); onTap() } else v.setOnClickListener(null)
        v.isClickable = onTap != null
        return v
    }

    private fun render(animate: Boolean) {
        if (animate) Motion.list(list)
        val today = LocalDate.now()
        val g = TaskLogic.group(store.all(), today)
        list.removeAllViews()
        rows.begin()

        fun section(key: String, name: Int, tasks: List<Task>, red: Boolean = false, showDue: Boolean = true) {
            if (tasks.isEmpty()) return
            list.addView(header(key, a.getString(name), red))
            val rs = tasks.map { rows.row(list, it, today, showDue) }
            rs.forEach { list.addView(it) }
            com.geminidate.app.ui.Cards.group(rs)
        }
        section("overdue", R.string.group_overdue, g.overdue, red = true)
        section("today", R.string.group_today, g.today, showDue = false)
        section("upcoming", R.string.group_upcoming, g.upcoming)
        section("someday", R.string.group_someday, g.someday)

        if (g.overdue.isEmpty() && g.today.isEmpty() && g.upcoming.isEmpty() && g.someday.isEmpty()) {
            list.addView(header("empty", a.getString(R.string.no_tasks)))
        }

        if (g.done.isNotEmpty()) {
            list.addView(
                header(
                    "done", (if (showDone) "▾ " else "▸ ") + a.getString(R.string.group_done, g.done.size),
                    action = if (showDone) a.getString(R.string.clear_done) else null,
                    onAction = { store.clearDone(); render(animate = true) },
                    onTap = { showDone = !showDone; render(animate = true) },
                )
            )
            if (showDone) {
                val rs = g.done.map { rows.row(list, it, today, showDue = false) }
                rs.forEach { list.addView(it) }
                com.geminidate.app.ui.Cards.group(rs)
            }
        }
    }
}
