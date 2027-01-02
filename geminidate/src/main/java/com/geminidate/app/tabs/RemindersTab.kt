package com.geminidate.app.tabs

import android.app.NotificationManager
import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.geminidate.app.MainActivity
import com.geminidate.app.PhoneSetup
import com.geminidate.app.R
import com.geminidate.app.core.DayText
import com.geminidate.app.core.Reminder
import com.geminidate.app.core.ReminderLogic
import com.geminidate.app.core.Repeat
import com.geminidate.app.reminders.BirthdaySync
import com.geminidate.app.reminders.Notifier
import com.geminidate.app.reminders.ReminderStore
import com.geminidate.app.reminders.Reminders
import com.geminidate.app.ui.Motion
import com.walkalarm.app.ui.DotMatrixView
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import com.walkalarm.shared.R as SharedR

/** All reminders: Upcoming (soonest first) and Earlier (rang, not marked done). */
class RemindersTab(private val a: MainActivity, parent: ViewGroup) : Tab {

    override val view: View = LayoutInflater.from(a).inflate(R.layout.tab_reminders, parent, false)

    private val store = ReminderStore.get(a)
    private val list: LinearLayout = view.findViewById(R.id.reminders_list)
    private val setup: LinearLayout = view.findViewById(R.id.reminders_setup)

    init {
        view.findViewById<DotMatrixView>(R.id.heading).text = a.getString(R.string.heading_reminders)
        view.findViewById<View>(R.id.reminders_add).apply {
            Motion.pressable(this)
            setOnClickListener { Motion.tick(it); ReminderPanel.open(a, null) }
        }
    }

    override fun onShow() = render(animate = false)

    private fun header(text: String): View =
        LayoutInflater.from(a).inflate(R.layout.group_heading, list, false).apply {
            findViewById<TextView>(R.id.group_name).text = text
            findViewById<TextView>(R.id.group_action).visibility = View.GONE
            isClickable = false
        }

    /** Birthdays from contacts: a line with its switch, under the list. */
    private fun birthdays(): View =
        LayoutInflater.from(a).inflate(R.layout.row_switch, list, false).apply {
            val on = BirthdaySync.on(a) && BirthdaySync.allowed(a)
            findViewById<TextView>(R.id.switch_title).setText(R.string.birthdays_title)
            findViewById<TextView>(R.id.switch_sub).text = a.getString(if (on) R.string.birthdays_on else R.string.birthdays_off)
            findViewById<TextView>(R.id.switch_action).apply {
                text = a.getString(if (on) R.string.birthdays_turn_off else R.string.birthdays_turn_on)
                isSelected = !on // "Add" stands out in white; "Turn off" stays grey
                Motion.pressable(this)
                setOnClickListener { Motion.tick(it); a.turnBirthdays(!on) }
            }
            com.geminidate.app.ui.Cards.style(this)
            (layoutParams as android.view.ViewGroup.MarginLayoutParams).topMargin = (24 * resources.displayMetrics.density).toInt()
        }

    private fun render(animate: Boolean) {
        if (animate) Motion.list(list)
        renderNotice()
        val now = LocalDateTime.now()
        val g = ReminderLogic.group(store.all(), now)
        list.removeAllViews()
        if (g.upcoming.isEmpty() && g.earlier.isEmpty()) {
            list.addView(header(a.getString(R.string.no_reminders)))
            list.addView(birthdays())
            return
        }
        if (g.upcoming.isNotEmpty()) {
            list.addView(header(a.getString(R.string.group_upcoming)))
            val rs = g.upcoming.map { row(it, now, earlier = false) }
            rs.forEach { list.addView(it) }
            com.geminidate.app.ui.Cards.group(rs)
        }
        if (g.earlier.isNotEmpty()) {
            list.addView(header(a.getString(R.string.group_earlier)))
            val rs = g.earlier.map { row(it, now, earlier = true) }
            rs.forEach { list.addView(it) }
            com.geminidate.app.ui.Cards.group(rs)
        }
        list.addView(birthdays())
    }

    /**
     * Phone setup: what reminders still need, one tappable line each. The
     * ones that stop reminders ringing are red; suggestions are optional, grey.
     */
    private fun renderNotice() {
        setup.removeAllViews()
        val missing = PhoneSetup.missing(a)
        setup.visibility = if (missing.isEmpty()) View.GONE else View.VISIBLE
        if (missing.isEmpty()) return
        val d = a.resources.displayMetrics.density
        setup.addView(TextView(a, null, 0, SharedR.style.Label).apply { setText(R.string.setup_heading) })
        for (item in missing) {
            val optional = item == PhoneSetup.Item.SUGGESTIONS
            setup.addView(TextView(a, null, 0, SharedR.style.Label).apply {
                setText(
                    when (item) {
                        PhoneSetup.Item.NOTIFICATIONS -> R.string.notifications_off
                        PhoneSetup.Item.FULL_SCREEN -> R.string.setup_full_screen
                        PhoneSetup.Item.BATTERY -> R.string.setup_battery
                        PhoneSetup.Item.AUTOSTART -> R.string.setup_autostart
                        PhoneSetup.Item.XIAOMI_LOCK_SCREEN -> R.string.setup_xiaomi_lock
                        PhoneSetup.Item.SUGGESTIONS -> R.string.setup_suggestions
                    }
                )
                setTextColor(a.getColor(if (optional) SharedR.color.grey else SharedR.color.red))
                setPadding(0, (10 * d).toInt(), 0, (6 * d).toInt())
                val tv = android.util.TypedValue()
                a.theme.resolveAttribute(android.R.attr.selectableItemBackground, tv, true)
                setBackgroundResource(tv.resourceId)
                setOnClickListener { Motion.tick(it); PhoneSetup.open(a, item) }
            })
            if (optional) setup.addView(TextView(a, null, 0, SharedR.style.Label).apply {
                setText(R.string.setup_suggestions_hint)
                isAllCaps = false
                letterSpacing = 0.04f
                textSize = 11f
            })
        }
    }

    private fun row(r: Reminder, now: LocalDateTime, earlier: Boolean): View {
        val v = LayoutInflater.from(a).inflate(R.layout.row_reminder, list, false)
        val is24 = DateFormat.is24HourFormat(a)
        val today = now.toLocalDate()
        // A snoozed reminder shows when it rings again.
        val snooze = r.snoozeUntil?.let { LocalDateTime.ofInstant(Instant.ofEpochMilli(it), ZoneId.systemDefault()) }
        val shown = snooze ?: r.at
        v.findViewById<DotMatrixView>(R.id.rem_time).apply {
            text = DayText.clock(shown.hour, shown.minute, is24)
            litColor = a.getColor(if (earlier) SharedR.color.grey else if (snooze != null) SharedR.color.red else SharedR.color.white)
        }
        v.findViewById<TextView>(R.id.rem_title).apply {
            text = r.title
            setTextColor(a.getColor(if (earlier) SharedR.color.grey else SharedR.color.white))
        }
        v.findViewById<TextView>(R.id.rem_meta).text = meta(r, shown.toLocalDate(), today, snooze != null)
        v.setOnClickListener { Motion.tick(it); ReminderPanel.open(a, r) }
        if (earlier) {
            v.findViewById<TextView>(R.id.rem_done).apply {
                visibility = View.VISIBLE
                Motion.pressable(this)
                setOnClickListener { Motion.confirm(it); Reminders.done(a, r.id); render(animate = true) }
            }
        }
        return v
    }

    private fun meta(r: Reminder, day: LocalDate, today: LocalDate, snoozed: Boolean): String {
        val parts = ArrayList<String>()
        if (snoozed) parts.add(a.getString(R.string.snoozed))
        parts.add(DayText.due(day, today))
        parts.add(Notifier.nameFor(a, r.category))
        if (r.repeat != Repeat.NONE) parts.add(a.getString(repeatName(r.repeat)))
        if (r.walk) parts.add(a.getString(R.string.walk_meta, ReminderLogic.WALK_METRES.toInt()))
        return parts.joinToString(" · ").replaceFirstChar { it.titlecase() }
    }

    private fun repeatName(rep: Repeat) = when (rep) {
        Repeat.NONE -> R.string.repeat_none
        Repeat.DAILY -> R.string.repeat_daily
        Repeat.WEEKDAYS -> R.string.repeat_weekdays
        Repeat.WEEKLY -> R.string.repeat_weekly
        Repeat.MONTHLY -> R.string.repeat_monthly
        Repeat.YEARLY -> R.string.repeat_yearly
    }
}
