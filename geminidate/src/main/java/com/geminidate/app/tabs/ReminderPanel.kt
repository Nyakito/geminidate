package com.geminidate.app.tabs

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.text.Editable
import android.text.TextWatcher
import android.text.format.DateFormat
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.geminidate.app.MainActivity
import com.geminidate.app.R
import com.geminidate.app.core.Category
import com.geminidate.app.core.DayText
import com.geminidate.app.core.Reminder
import com.geminidate.app.core.ReminderLogic
import com.geminidate.app.core.Repeat
import com.geminidate.app.reminders.Notifier
import com.geminidate.app.reminders.Reminders
import com.geminidate.app.ui.MonthGridView
import com.geminidate.app.ui.Motion
import com.walkalarm.app.core.KeypadEntry
import com.walkalarm.app.ui.DotMatrixView
import com.walkalarm.app.ui.KeypadView
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import com.walkalarm.shared.R as SharedR

/** The in-app panel for adding or editing a reminder. */
object ReminderPanel {

    /** What a new reminder starts with, e.g. from a notification that mentioned a time. */
    data class Prefill(
        val title: String = "",
        val date: LocalDate? = null,
        val time: LocalTime? = null,
        val repeat: Repeat = Repeat.NONE,
    )

    private enum class DayChoice { TODAY, TOMORROW, PICK }

    private var preview: MediaPlayer? = null

    fun open(a: MainActivity, existing: Reminder?, prefill: Prefill? = null) {
        val now = LocalDateTime.now()
        val today = now.toLocalDate()
        val is24 = DateFormat.is24HourFormat(a)
        val p = a.openPanel(R.layout.panel_reminder) { stopPreview() }
        val root = p.findViewById<ViewGroup>(R.id.rem_root)

        p.findViewById<DotMatrixView>(R.id.heading).text =
            a.getString(if (existing == null) R.string.heading_new_reminder else R.string.heading_reminder)
        val title = p.findViewById<EditText>(R.id.rem_edit_title)
        title.setText(existing?.title ?: prefill?.title ?: "")
        title.setSelection(title.text.length)

        // Next whole hour by default.
        val defaultTime = LocalTime.of((now.hour + 1) % 24, 0)
        var time: LocalTime = existing?.time ?: prefill?.time ?: defaultTime
        var date: LocalDate? = existing?.date ?: prefill?.date
        var repeat = existing?.repeat ?: prefill?.repeat ?: Repeat.NONE
        var category = existing?.category ?: ReminderLogic.guessCategory(title.text.toString())
        var walk = existing?.walk ?: ReminderLogic.suggestsWalk(title.text.toString())
        // Until the user picks, the sound and walk follow the title as it's typed.
        var categoryTouched = existing != null
        var walkTouched = existing != null

        val display = p.findViewById<DotMatrixView>(R.id.rem_time_display)
        val entryBox = p.findViewById<View>(R.id.rem_time_entry)
        val error = p.findViewById<TextView>(R.id.rem_error)
        val am = p.findViewById<TextView>(R.id.rem_am)
        val pm = p.findViewById<TextView>(R.id.rem_pm)
        p.findViewById<View>(R.id.rem_ampm).visibility = if (is24) View.GONE else View.VISIBLE
        val entry = KeypadEntry(4)
        var isPm = time.hour >= 12

        val dayValue = p.findViewById<TextView>(R.id.rem_day_value)
        val month = p.findViewById<View>(R.id.rem_month)
        val grid = p.findViewById<MonthGridView>(R.id.rem_month_grid)
        val monthTitle = p.findViewById<DotMatrixView>(R.id.rem_month_title)
        grid.today = today

        val dayChips = LinkedHashMap<DayChoice, TextView>()
        val repeatChips = LinkedHashMap<Repeat, TextView>()
        val catChips = LinkedHashMap<Category, TextView>()
        val walkChip = p.findViewById<TextView>(R.id.rem_walk)
        val walkHint = p.findViewById<TextView>(R.id.rem_walk_hint)

        /** The typed time, or null if what's typed isn't a time. */
        fun typedTime(): LocalTime? {
            if (entry.isEmpty) return time
            val hm = KeypadEntry.alarmTime(entry, !is24, isPm) ?: return null
            return LocalTime.of(hm.first, hm.second)
        }

        /** The day it would ring, when no day is chosen: today if still ahead, else tomorrow. */
        fun effectiveDate(t: LocalTime): LocalDate =
            date ?: ReminderLogic.resolve(null, t, Repeat.NONE, LocalDateTime.now())!!

        fun renderTime() {
            if (entry.isEmpty) {
                display.text = DayText.clock(time.hour, time.minute, is24)
                display.litColor = a.getColor(SharedR.color.white)
            } else {
                val s = entry.padded
                display.text = s.substring(0, 2) + ":" + s.substring(2)
                display.litColor = a.getColor(if (typedTime() == null) SharedR.color.red else SharedR.color.white)
            }
            am.isSelected = !isPm
            pm.isSelected = isPm
        }

        fun showMonth(ym: YearMonth) {
            grid.month = ym
            grid.selected = date
            monthTitle.text = DayText.month(ym.atDay(1))
        }

        fun refresh() {
            renderTime()
            val t = typedTime() ?: time
            val d = effectiveDate(t)
            val c = when {
                month.visibility == View.VISIBLE -> DayChoice.PICK
                d == today -> DayChoice.TODAY
                d == today.plusDays(1) -> DayChoice.TOMORROW
                else -> DayChoice.PICK
            }
            dayChips.forEach { (k, chip) -> chip.isSelected = k == c }
            repeatChips.forEach { (k, chip) -> chip.isSelected = k == repeat }
            catChips.forEach { (k, chip) -> chip.isSelected = k == category }
            dayValue.text = d.format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.getDefault())).uppercase()
            walkChip.isSelected = walk
            walkHint.text = a.getString(
                if (walk) R.string.walk_hint_on else R.string.walk_hint_off,
                ReminderLogic.WALK_METRES.toInt(),
            )
        }

        fun chip(row: LinearLayout, text: String, onTap: () -> Unit): TextView {
            val tv = TextView(a, null, 0, R.style.Chip).apply {
                this.text = text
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

        // Time: tap the big time to type a new one.
        display.setOnClickListener {
            Motion.tick(it)
            Motion.list(root)
            entryBox.visibility = if (entryBox.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }
        p.findViewById<KeypadView>(R.id.rem_keypad).onKey = { k ->
            if (k == "CLEAR") entry.clear() else entry.press(k)
            error.visibility = View.GONE
            refresh()
        }
        Motion.pressable(am); Motion.pressable(pm)
        am.setOnClickListener { Motion.tick(it); isPm = false; if (entry.isEmpty && time.hour >= 12) time = time.minusHours(12); refresh() }
        pm.setOnClickListener { Motion.tick(it); isPm = true; if (entry.isEmpty && time.hour < 12) time = time.plusHours(12); refresh() }

        // Day.
        val dr = p.findViewById<LinearLayout>(R.id.rem_day_chips)
        fun setDate(d: LocalDate?) { Motion.list(root); date = d; month.visibility = View.GONE; refresh() }
        dayChips[DayChoice.TODAY] = chip(dr, a.getString(R.string.due_today)) { setDate(today) }
        dayChips[DayChoice.TOMORROW] = chip(dr, a.getString(R.string.due_tomorrow)) { setDate(today.plusDays(1)) }
        dayChips[DayChoice.PICK] = chip(dr, a.getString(R.string.due_pick)) {
            Motion.list(root)
            month.visibility = if (month.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            showMonth(YearMonth.from(effectiveDate(typedTime() ?: time)))
            refresh()
        }
        grid.onPick = { d -> date = d; grid.selected = d; refresh() }
        p.findViewById<View>(R.id.rem_month_prev).setOnClickListener { Motion.tick(it); showMonth(grid.month.minusMonths(1)) }
        p.findViewById<View>(R.id.rem_month_next).setOnClickListener { Motion.tick(it); showMonth(grid.month.plusMonths(1)) }

        // Repeat.
        val q1 = p.findViewById<LinearLayout>(R.id.rem_repeat_chips)
        val q2 = p.findViewById<LinearLayout>(R.id.rem_repeat_chips2)
        repeatChips[Repeat.NONE] = chip(q1, a.getString(R.string.repeat_none)) { repeat = Repeat.NONE; refresh() }
        repeatChips[Repeat.DAILY] = chip(q1, a.getString(R.string.repeat_daily)) { repeat = Repeat.DAILY; refresh() }
        repeatChips[Repeat.WEEKDAYS] = chip(q1, a.getString(R.string.repeat_weekdays)) { repeat = Repeat.WEEKDAYS; refresh() }
        repeatChips[Repeat.WEEKLY] = chip(q2, a.getString(R.string.repeat_weekly)) { repeat = Repeat.WEEKLY; refresh() }
        repeatChips[Repeat.MONTHLY] = chip(q2, a.getString(R.string.repeat_monthly)) { repeat = Repeat.MONTHLY; refresh() }
        repeatChips[Repeat.YEARLY] = chip(q2, a.getString(R.string.repeat_yearly)) { repeat = Repeat.YEARLY; refresh() }

        // Sound: each category has its own; tapping one plays it.
        val c1 = p.findViewById<LinearLayout>(R.id.rem_cat_chips)
        val c2 = p.findViewById<LinearLayout>(R.id.rem_cat_chips2)
        Category.entries.forEachIndexed { i, cat ->
            catChips[cat] = chip(if (i < 3) c1 else c2, Notifier.nameFor(a, cat)) {
                category = cat
                categoryTouched = true
                playPreview(a, Notifier.soundFor(cat))
                refresh()
            }
        }

        Motion.pressable(walkChip)
        walkChip.setOnClickListener { Motion.tick(it); walk = !walk; walkTouched = true; refresh() }

        title.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val t = s?.toString() ?: ""
                if (!categoryTouched) category = ReminderLogic.guessCategory(t)
                if (!walkTouched) walk = ReminderLogic.suggestsWalk(t)
                refresh()
            }
        })

        fun fail(msg: Int) {
            error.setText(msg)
            error.visibility = View.VISIBLE
            Motion.list(root)
        }

        p.findViewById<View>(R.id.rem_save).setOnClickListener {
            val text = title.text.toString().trim()
            if (text.isEmpty()) {
                title.animate().translationX(12f).setDuration(50).withEndAction {
                    title.animate().translationX(0f).setDuration(120).setInterpolator(Motion.ease).start()
                }.start()
                title.requestFocus()
                return@setOnClickListener
            }
            val t = typedTime() ?: return@setOnClickListener fail(R.string.err_time)
            // A one-off in the past would ring at once; a repeating one moves to its next time.
            val d = ReminderLogic.resolve(date, t, repeat, LocalDateTime.now())
                ?: return@setOnClickListener fail(R.string.err_time_passed)
            val base = existing ?: Reminder(title = text, date = d, time = t)
            Reminders.save(
                a,
                base.copy(
                    title = text, date = d, time = t, repeat = repeat, category = category, walk = walk,
                    firedAt = null, snoozeUntil = null,
                ),
            )
            Motion.confirm(it)
            a.closePanel { a.ensureNotifications() }
        }
        p.findViewById<View>(R.id.rem_cancel).setOnClickListener { a.closePanel() }

        if (existing != null) {
            p.findViewById<View>(R.id.rem_delete).apply {
                visibility = View.VISIBLE
                setOnClickListener { Motion.confirm(it); Reminders.delete(a, existing.id); a.closePanel() }
            }
        } else if (title.text.isEmpty()) {
            title.requestFocus()
            title.post {
                a.getSystemService(android.view.inputmethod.InputMethodManager::class.java).showSoftInput(title, 0)
            }
        }
        refresh()
    }

    private fun playPreview(a: MainActivity, res: Int) {
        stopPreview()
        try {
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            a.resources.openRawResourceFd(res).use { fd -> mp.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length) }
            mp.setOnCompletionListener { stopPreview() }
            mp.prepare()
            mp.start()
            preview = mp
        } catch (e: Exception) {
            stopPreview()
        }
    }

    private fun stopPreview() {
        preview?.run { try { stop() } catch (_: IllegalStateException) {}; release() }
        preview = null
    }
}
