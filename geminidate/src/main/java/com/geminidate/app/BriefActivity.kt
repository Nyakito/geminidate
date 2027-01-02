package com.geminidate.app

import android.app.Activity
import android.app.KeyguardManager
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.geminidate.app.core.Agenda
import com.geminidate.app.core.DayText
import com.geminidate.app.core.MorningBrief
import com.geminidate.app.data.PhoneCalendar
import com.geminidate.app.data.TaskStore
import com.geminidate.app.reminders.ReminderStore
import com.geminidate.app.ui.Motion
import com.walkalarm.app.ui.DotMatrixView
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.Executors
import com.walkalarm.shared.R as SharedR

/**
 * The morning brief: today's events, tasks and reminders, opened by O'clock
 * once its wake alarm has been stopped. It can show over the lock screen,
 * but only the date until the phone is unlocked.
 */
class BriefActivity : Activity() {

    private val io = Executors.newSingleThreadExecutor()
    private lateinit var list: LinearLayout
    private lateinit var summary: TextView
    private var shown = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_brief)
        list = findViewById(R.id.brief_list)
        summary = findViewById(R.id.brief_summary)

        val today = LocalDate.now()
        findViewById<DotMatrixView>(R.id.heading).text = getString(R.string.brief_heading)
        findViewById<DotMatrixView>(R.id.brief_day).text = DayText.heading(today)
        findViewById<TextView>(R.id.brief_sub).text = DayText.subheading(today, today)

        findViewById<View>(R.id.brief_done).setOnClickListener { finish() }
        findViewById<View>(R.id.brief_open).setOnClickListener {
            unlockThen {
                startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                finish()
            }
        }

        val content = findViewById<View>(R.id.brief_content)
        content.alpha = 0f
        content.translationY = 24 * resources.displayMetrics.density
        content.animate().alpha(1f).translationY(0f).setDuration(260)
            .setInterpolator(android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f)).start()

        if (locked()) {
            // Over the lock screen: no titles until the owner unlocks.
            summary.setText(R.string.brief_unlock)
            findViewById<TextView>(R.id.brief_open).setText(R.string.brief_unlock_button)
            unlockThen { onUnlocked() }
        } else {
            load()
        }
    }

    override fun onResume() {
        super.onResume()
        // Unlocked some other way (or HyperOS didn't let it show over the lock screen).
        if (!shown && !locked()) onUnlocked()
    }

    override fun onDestroy() {
        io.shutdownNow()
        super.onDestroy()
    }

    private fun locked() = getSystemService(KeyguardManager::class.java).isKeyguardLocked

    private fun unlockThen(then: () -> Unit) {
        if (!locked()) { then(); return }
        getSystemService(KeyguardManager::class.java).requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() { then() }
        })
    }

    private fun onUnlocked() {
        findViewById<TextView>(R.id.brief_open).setText(R.string.brief_open)
        load()
    }

    private fun load() {
        if (shown) return
        shown = true
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val hasCalendar = PhoneCalendar.hasAccess(this)
        io.execute {
            val events = if (hasCalendar) runCatching { PhoneCalendar.read(this, today, today, zone) }.getOrDefault(emptyList()) else emptyList()
            val brief = MorningBrief.build(today, zone, events, TaskStore.get(this).all(), ReminderStore.get(this).all())
            runOnUiThread { if (!isDestroyed) render(brief, today, zone, hasCalendar) }
        }
    }

    private fun render(b: MorningBrief, today: LocalDate, zone: ZoneId, hasCalendar: Boolean) {
        Motion.list(list)
        list.removeAllViews()
        val text = b.summary()
        summary.text = when {
            b.isEmpty -> getString(R.string.brief_nothing)
            b.late > 0 -> getString(R.string.brief_late, text, b.late)
            else -> text
        }
        val is24 = DateFormat.is24HourFormat(this)

        if (b.events.isNotEmpty()) {
            group(R.string.brief_events)
            val rs = ArrayList<View>()
            for (e in b.events) {
                val start = Instant.ofEpochMilli(e.begin).atZone(zone)
                // Started yesterday and still going: no start time to show.
                val time = if (e.allDay || start.toLocalDate() != today) null else DayText.clock(start.hour, start.minute, is24)
                rs.add(row(time, e.title, Agenda.calendarLabel(e.calendar), e.color or 0xFF000000.toInt(), late = false))
            }
            com.geminidate.app.ui.Cards.group(rs)
            more(b.moreEvents)
        }
        if (b.tasks.isNotEmpty()) {
            group(R.string.brief_tasks)
            val rs = b.tasks.map { t ->
                val late = t.due != null && t.due < today
                row(null, t.title, if (late) DayText.due(t.due, today) else "", null, late)
            }
            com.geminidate.app.ui.Cards.group(rs)
            more(b.moreTasks)
        }
        if (b.reminders.isNotEmpty()) {
            group(R.string.brief_reminders)
            com.geminidate.app.ui.Cards.group(b.reminders.map { r -> row(DayText.clock(r.time.hour, r.time.minute, is24), r.title, "", null, late = false) })
            more(b.moreReminders)
        }
        if (!hasCalendar) {
            list.addView(TextView(this, null, 0, SharedR.style.Label).apply {
                setText(R.string.brief_no_calendar)
                setPadding(0, (24 * resources.displayMetrics.density).toInt(), 0, 0)
            })
        }
    }

    private fun group(name: Int) {
        val v = LayoutInflater.from(this).inflate(R.layout.group_heading, list, false)
        v.findViewById<TextView>(R.id.group_name).setText(name)
        list.addView(v)
    }

    /** One row in the style of the Day view's event rows. */
    private fun row(time: String?, title: String, meta: String, color: Int?, late: Boolean): View {
        val v = LayoutInflater.from(this).inflate(R.layout.row_event, list, false)
        val t = v.findViewById<DotMatrixView>(R.id.event_time)
        val allDay = v.findViewById<TextView>(R.id.event_allday)
        if (time != null) t.text = time else { t.visibility = View.GONE; allDay.visibility = if (color != null) View.VISIBLE else View.INVISIBLE }
        v.findViewById<TextView>(R.id.event_title).text = title
        v.findViewById<TextView>(R.id.event_meta).apply {
            text = meta
            visibility = if (meta.isEmpty()) View.GONE else View.VISIBLE
            setTextColor(getColor(if (late) SharedR.color.red else R.color.soft))
        }
        val dot = v.findViewById<View>(R.id.event_color)
        dot.backgroundTintList = ColorStateList.valueOf(color ?: getColor(if (late) SharedR.color.red else SharedR.color.white))
        list.addView(v)
        return v
    }

    private fun more(n: Int) {
        if (n <= 0) return
        list.addView(TextView(this, null, 0, SharedR.style.Label).apply {
            text = getString(R.string.brief_more, n)
            setPadding((22 * resources.displayMetrics.density).toInt(), (10 * resources.displayMetrics.density).toInt(), 0, 0)
        })
    }
}
