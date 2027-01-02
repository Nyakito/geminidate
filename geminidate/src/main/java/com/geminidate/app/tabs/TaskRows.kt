package com.geminidate.app.tabs

import android.graphics.Paint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.geminidate.app.MainActivity
import com.geminidate.app.R
import com.geminidate.app.core.DayText
import com.geminidate.app.core.Repeat
import com.geminidate.app.core.Task
import com.geminidate.app.data.TaskStore
import com.geminidate.app.ui.Motion
import com.geminidate.app.ui.TickDot
import java.time.LocalDate
import com.walkalarm.shared.R as SharedR

/**
 * Builds task rows and keeps one view per task, so a rebuilt list reuses the
 * same views and the list transition can move them instead of re-fading them.
 */
class TaskRows(private val a: MainActivity, private val onChanged: () -> Unit) {

    private val store = TaskStore.get(a)
    private val cache = HashMap<Long, View>()
    private var used = HashSet<Long>()

    /** Reminder times for tasks made with a time ("dentist fri 3pm"), shown first on the row. */
    var reminderTimes: Map<Long, java.time.LocalTime> = emptyMap()

    /** Call before adding rows for a fresh build; drops views not used last time. */
    fun begin() {
        cache.keys.retainAll(used)
        used = HashSet()
    }

    fun row(parent: ViewGroup, t: Task, today: LocalDate, showDue: Boolean): View {
        used.add(t.id)
        val v = cache.getOrPut(t.id) {
            LayoutInflater.from(a).inflate(R.layout.row_task, parent, false).also { Motion.pressable(it) }
        }
        (v.parent as? ViewGroup)?.removeView(v)
        bind(v, t, today, showDue)
        return v
    }

    private fun bind(v: View, t: Task, today: LocalDate, showDue: Boolean) {
        val title = v.findViewById<TextView>(R.id.task_title)
        val meta = v.findViewById<TextView>(R.id.task_meta)
        val tick = v.findViewById<TickDot>(R.id.task_tick)

        title.text = t.title
        title.setTextColor(a.getColor(if (t.isDone) SharedR.color.grey else SharedR.color.white))
        title.paintFlags = if (t.isDone) title.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
        else title.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()

        val parts = ArrayList<String>()
        reminderTimes[t.id]?.let {
            parts.add(DayText.clock(it.hour, it.minute, android.text.format.DateFormat.is24HourFormat(a)))
        }
        if (showDue && t.due != null) parts.add(DayText.due(t.due, today))
        if (t.repeat != Repeat.NONE) parts.add("↻ " + DayText.sentence(t.repeat.name))
        DayText.focused(t.focusMs)?.let { parts.add(a.getString(R.string.task_focused, it)) }
        meta.text = parts.joinToString(" · ")
        meta.visibility = if (parts.isEmpty()) View.GONE else View.VISIBLE
        val late = !t.isDone && t.due != null && t.due < today
        meta.setTextColor(a.getColor(if (late) SharedR.color.red else R.color.soft))

        tick.priority = t.priority && !t.isDone
        if (tick.checked != t.isDone) tick.setChecked(t.isDone, animate = false)
        tick.isEnabled = true
        tick.setOnClickListener {
            tick.isEnabled = false
            if (!t.isDone) {
                Motion.confirm(tick)
                tick.setChecked(true, animate = true)
                // Let the dot fill before the row moves to Done.
                tick.postDelayed({
                    val next = store.complete(t)
                    com.geminidate.app.reminders.Reminders.onTaskCompleted(a, t.id, next)
                    onChanged()
                }, 280)
            } else {
                Motion.tick(tick)
                tick.setChecked(false, animate = true)
                tick.postDelayed({ store.reopen(t); onChanged() }, 200)
            }
        }
        v.setOnClickListener { TaskPanel.open(a, t, t.due) }
        // With O'clock installed, long-press starts a focus timer (NovaMode) named after the task.
        if (!t.isDone && com.geminidate.app.WalkClockLink.canFocus(a)) {
            v.setOnLongClickListener {
                it.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                com.geminidate.app.WalkClockLink.focus(a, t.title, t.id)
            }
        } else {
            v.setOnLongClickListener(null)
            v.isLongClickable = false
        }
    }
}
