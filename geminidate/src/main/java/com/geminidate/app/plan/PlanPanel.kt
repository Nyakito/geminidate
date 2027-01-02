package com.geminidate.app.plan

import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.geminidate.app.MainActivity
import com.geminidate.app.R
import com.geminidate.app.core.DayText
import com.geminidate.app.core.Plan
import com.geminidate.app.core.Task
import com.geminidate.app.data.TaskStore
import com.geminidate.app.tabs.TaskRows
import com.geminidate.app.ui.Motion
import com.walkalarm.app.ui.DotMatrixView
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * The plan for a day: opened at bedtime (and from the tile) for tomorrow, with
 * "Wake up on time" written in first. Type a task and press Enter to add it.
 * Also where bedtime and the pop-ups are set.
 */
object PlanPanel {

    fun open(a: MainActivity, day: LocalDate = Plan.dayFor(LocalDateTime.now())) {
        val today = LocalDate.now()
        if (day.isAfter(today)) PlanAlarms.ensureWakeTask(a, day)
        val p = a.openPanel(R.layout.panel_plan)
        val store = TaskStore.get(a)
        p.findViewById<DotMatrixView>(R.id.heading).text =
            a.getString(if (day.isAfter(today)) R.string.plan_tomorrow else R.string.plan_today)
        p.findViewById<TextView>(R.id.plan_sub).text = DayText.heading(day) + " · " + DayText.subheading(day, today).substringBefore(" ·")

        val list = p.findViewById<LinearLayout>(R.id.plan_list)
        lateinit var rows: TaskRows
        fun render() {
            Motion.list(list)
            list.removeAllViews()
            rows.begin()
            val tasks = Plan.list(store.all(), day, today)
            if (tasks.isEmpty()) {
                list.addView(TextView(a, null, 0, com.walkalarm.shared.R.style.Label).apply { setText(R.string.plan_empty) })
            }
            val rs = tasks.map { rows.row(list, it, today, showDue = false) }
            rs.forEach { list.addView(it) }
            com.geminidate.app.ui.Cards.group(rs)
        }
        rows = TaskRows(a) { render() }
        render()

        val add = p.findViewById<EditText>(R.id.plan_add)
        add.setOnEditorActionListener { _, _, _ ->
            val text = add.text.toString().trim()
            if (text.isNotEmpty()) {
                store.save(Task(title = text, due = day, created = System.currentTimeMillis()))
                add.setText("")
                Motion.confirm(add)
                render()
            }
            true // keep the keyboard up for the next one
        }

        // Bedtime chips: 21:00 … 23:00, or off.
        val d = a.resources.displayMetrics.density
        val is24 = android.text.format.DateFormat.is24HourFormat(a)
        val row = p.findViewById<LinearLayout>(R.id.plan_bedtimes)
        val chips = LinkedHashMap<Int, TextView>()
        fun mark() { val b = PlanAlarms.bedtime(a); chips.forEach { (m, c) -> c.isSelected = m == b } }
        for (m in Plan.BEDTIMES + -1) {
            val tv = TextView(a, null, 0, R.style.Chip).apply {
                text = if (m < 0) a.getString(R.string.plan_bedtime_off) else DayText.clockLabel(m / 60, m % 60, is24)
                setOnClickListener { Motion.tick(this); PlanAlarms.setBedtime(a, m); mark() }
            }
            Motion.pressable(tv)
            row.addView(tv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, (36 * d).toInt()).apply {
                marginEnd = (8 * d).toInt(); topMargin = (8 * d).toInt()
            })
            chips[m] = tv
        }
        mark()

        val nudges = p.findViewById<TextView>(R.id.plan_nudges)
        fun nudgeText() = nudges.setText(if (PlanAlarms.nudgesOn(a)) R.string.plan_nudges_on else R.string.plan_nudges_off)
        nudgeText()
        nudges.setOnClickListener { Motion.tick(it); PlanAlarms.setNudges(a, !PlanAlarms.nudgesOn(a)); nudgeText() }

        p.findViewById<View>(R.id.plan_done).setOnClickListener { a.closePanel() }
    }
}
