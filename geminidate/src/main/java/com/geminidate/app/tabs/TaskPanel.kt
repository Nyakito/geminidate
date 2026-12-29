package com.geminidate.app.tabs

import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.geminidate.app.MainActivity
import com.geminidate.app.R
import com.geminidate.app.core.DayText
import com.geminidate.app.core.Repeat
import com.geminidate.app.core.Task
import com.geminidate.app.data.TaskStore
import com.geminidate.app.ui.MonthGridView
import com.geminidate.app.ui.Motion
import com.walkalarm.app.ui.DotMatrixView
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The in-app panel for adding or editing a task. */
object TaskPanel {

    private enum class DueChoice { TODAY, TOMORROW, NEXT_WEEK, PICK, NONE }

    fun open(a: MainActivity, existing: Task?, defaultDue: LocalDate?) {
        val store = TaskStore.get(a)
        val today = LocalDate.now()
        val p = a.openPanel(R.layout.panel_task)
        val root = p.findViewById<ViewGroup>(R.id.task_month).parent as ViewGroup

        p.findViewById<DotMatrixView>(R.id.heading).text =
            a.getString(if (existing == null) R.string.heading_new_task else R.string.heading_task)
        val title = p.findViewById<EditText>(R.id.task_edit_title)
        title.setText(existing?.title ?: "")
        title.setSelection(title.text.length)

        var due: LocalDate? = existing?.due ?: defaultDue
        var repeat = existing?.repeat ?: Repeat.NONE
        var priority = existing?.priority ?: false

        val dueValue = p.findViewById<TextView>(R.id.task_due_value)
        val month = p.findViewById<View>(R.id.task_month)
        val grid = p.findViewById<MonthGridView>(R.id.task_month_grid)
        val monthTitle = p.findViewById<DotMatrixView>(R.id.task_month_title)
        grid.today = today

        fun choiceOf(d: LocalDate?): DueChoice = when (d) {
            null -> DueChoice.NONE
            today -> DueChoice.TODAY
            today.plusDays(1) -> DueChoice.TOMORROW
            today.plusWeeks(1) -> DueChoice.NEXT_WEEK
            else -> DueChoice.PICK
        }

        val dueChips = LinkedHashMap<DueChoice, TextView>()
        val repeatChips = LinkedHashMap<Repeat, TextView>()

        var shown = YearMonth.now()
        fun showMonth(ym: YearMonth, dir: Int = 0) {
            shown = ym
            monthTitle.text = DayText.month(ym.atDay(1))
            if (dir == 0) { grid.month = ym; grid.selected = due; return }
            Motion.slideSwap(grid, dir) { grid.month = shown; grid.selected = due }
        }
        grid.onSwipe = { dir -> Motion.tick(grid); showMonth(shown.plusMonths(dir.toLong()), dir) }

        fun refresh() {
            val c = if (month.visibility == View.VISIBLE) DueChoice.PICK else choiceOf(due)
            dueChips.forEach { (k, chip) -> chip.isSelected = k == c }
            repeatChips.forEach { (k, chip) -> chip.isSelected = k == repeat }
            dueValue.text = due?.format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.getDefault()))?.uppercase()
                ?: a.getString(R.string.due_none).uppercase()
            p.findViewById<TextView>(R.id.task_priority).isSelected = priority
        }

        fun chip(row: LinearLayout, text: Int, onTap: () -> Unit): TextView {
            val tv = TextView(a, null, 0, R.style.Chip).apply {
                setText(text)
                setOnClickListener { Motion.tick(this); onTap() }
            }
            Motion.pressable(tv)
            val d = a.resources.displayMetrics.density
            row.addView(tv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, (36 * d).toInt()).apply {
                marginEnd = (8 * d).toInt()
                topMargin = (8 * d).toInt()
            })
            return tv
        }

        fun setDue(d: LocalDate?) {
            Motion.list(root)
            due = d
            month.visibility = View.GONE
            refresh()
        }

        val r1 = p.findViewById<LinearLayout>(R.id.task_due_chips)
        val r2 = p.findViewById<LinearLayout>(R.id.task_due_chips2)
        dueChips[DueChoice.TODAY] = chip(r1, R.string.due_today) { setDue(today) }
        dueChips[DueChoice.TOMORROW] = chip(r1, R.string.due_tomorrow) { setDue(today.plusDays(1)) }
        dueChips[DueChoice.NEXT_WEEK] = chip(r1, R.string.due_next_week) { setDue(today.plusWeeks(1)) }
        dueChips[DueChoice.PICK] = chip(r2, R.string.due_pick) {
            Motion.list(root)
            month.visibility = if (month.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            showMonth(YearMonth.from(due ?: today))
            refresh()
        }
        dueChips[DueChoice.NONE] = chip(r2, R.string.due_none) { setDue(null) }

        grid.onPick = { d -> due = d; refresh() }
        p.findViewById<View>(R.id.task_month_prev).setOnClickListener { Motion.tick(it); showMonth(shown.minusMonths(1), -1) }
        p.findViewById<View>(R.id.task_month_next).setOnClickListener { Motion.tick(it); showMonth(shown.plusMonths(1), 1) }

        val q1 = p.findViewById<LinearLayout>(R.id.task_repeat_chips)
        val q2 = p.findViewById<LinearLayout>(R.id.task_repeat_chips2)
        repeatChips[Repeat.NONE] = chip(q1, R.string.repeat_none) { repeat = Repeat.NONE; refresh() }
        repeatChips[Repeat.DAILY] = chip(q1, R.string.repeat_daily) { repeat = Repeat.DAILY; refresh() }
        repeatChips[Repeat.WEEKDAYS] = chip(q1, R.string.repeat_weekdays) { repeat = Repeat.WEEKDAYS; refresh() }
        repeatChips[Repeat.WEEKLY] = chip(q2, R.string.repeat_weekly) { repeat = Repeat.WEEKLY; refresh() }
        repeatChips[Repeat.MONTHLY] = chip(q2, R.string.repeat_monthly) { repeat = Repeat.MONTHLY; refresh() }

        p.findViewById<TextView>(R.id.task_priority).apply {
            Motion.pressable(this)
            setOnClickListener { Motion.tick(it); priority = !priority; refresh() }
        }

        p.findViewById<View>(R.id.task_save).setOnClickListener {
            val text = title.text.toString().trim()
            if (text.isEmpty()) {
                // Nudge the empty field instead of a toast.
                title.animate().translationX(12f).setDuration(50).withEndAction {
                    title.animate().translationX(0f).setDuration(120).setInterpolator(Motion.ease).start()
                }.start()
                title.requestFocus()
                return@setOnClickListener
            }
            // A repeating task needs a date to repeat from.
            val d = if (repeat != Repeat.NONE && due == null) today else due
            val base = existing ?: Task(title = text)
            store.save(base.copy(title = text, due = d, repeat = repeat, priority = priority))
            Motion.confirm(it)
            a.closePanel()
        }
        p.findViewById<View>(R.id.task_cancel).setOnClickListener { a.closePanel() }

        if (existing != null) {
            p.findViewById<android.widget.Button>(R.id.task_note).apply {
                visibility = View.VISIBLE
                setText(if (store.noteForTask(existing.id) != null) R.string.task_note_open else R.string.task_note_add)
                // Closing this panel first; the note opens in its place.
                setOnClickListener { a.closePanel { NotePanel.open(a, null, task = existing) } }
            }
            p.findViewById<View>(R.id.task_delete).apply {
                visibility = View.VISIBLE
                setOnClickListener {
                    Motion.confirm(it)
                    store.delete(existing.id)
                    // Its reminder (from quick add) goes with it.
                    com.geminidate.app.reminders.Reminders.forTask(a, existing.id)
                        .forEach { r -> com.geminidate.app.reminders.Reminders.delete(a, r.id) }
                    a.closePanel()
                }
            }
            if (existing.isDone) {
                p.findViewById<View>(R.id.task_reopen).apply {
                    visibility = View.VISIBLE
                    setOnClickListener { store.reopen(existing); a.closePanel() }
                }
            }
        } else {
            title.requestFocus()
            title.post {
                a.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                    .showSoftInput(title, 0)
            }
        }
        refresh()
    }
}
