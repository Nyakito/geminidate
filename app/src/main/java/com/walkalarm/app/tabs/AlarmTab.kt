package com.walkalarm.app.tabs

import com.walkalarm.shared.R as SharedR
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.Switch
import android.widget.TextView
import com.walkalarm.app.AlarmScheduler
import com.walkalarm.app.AlarmStore
import com.walkalarm.app.MainActivity
import com.walkalarm.app.PhoneSetup
import com.walkalarm.app.R
import com.walkalarm.app.core.AlarmDays
import com.walkalarm.app.core.KeypadEntry
import com.walkalarm.app.core.TimeText
import com.walkalarm.app.ui.DotMatrixView
import com.walkalarm.app.ui.KeypadView
import android.widget.FrameLayout
import android.widget.LinearLayout
import java.time.format.TextStyle
import java.util.Locale

/** The wake alarm: time, "Ring every day", test, and phone setup. */
class AlarmTab(private val a: MainActivity, parent: ViewGroup) : Tab {

    override val view: View = LayoutInflater.from(a).inflate(R.layout.tab_alarm, parent, false)

    private val store = AlarmStore(a)
    private val timeView: DotMatrixView = view.findViewById(R.id.time)
    private val amPm: DotMatrixView = view.findViewById(R.id.am_pm)
    private val untilView: TextView = view.findViewById(R.id.until)
    private val onceView: TextView = view.findViewById(R.id.wake_once)
    private val daysSummary: DotMatrixView = view.findViewById(R.id.days_summary)
    private val dailySwitch: Switch = view.findViewById(R.id.daily)
    private val testNote: View = view.findViewById(R.id.test_note)

    private val btnNotifications: Button = view.findViewById(R.id.setup_notifications)
    private val btnFullScreen: Button = view.findViewById(R.id.setup_fullscreen)
    private val btnAutostart: Button = view.findViewById(R.id.setup_autostart)
    private val btnXiaomi: Button = view.findViewById(R.id.setup_xiaomi)
    private val btnBattery: Button = view.findViewById(R.id.setup_battery)
    private val setupHeader: TextView = view.findViewById(R.id.setup_header)
    private val setupItems: View = view.findViewById(R.id.setup_items)
    private val setupHint: View = view.findViewById(R.id.setup_hint)

    private val handler = Handler(Looper.getMainLooper())
    private val refresher = object : Runnable {
        override fun run() {
            updateUntil()
            handler.postDelayed(this, 15_000)
        }
    }

    init {
        onceView.setOnClickListener {
            // Cancel the one-off from GeminiDate; the daily alarm is untouched.
            it.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
            store.wakeOnce = null
            AlarmScheduler.scheduleDaily(a)
            updateUntil()
        }
        view.findViewById<DotMatrixView>(R.id.heading).text = a.getString(R.string.tab_alarm)
        view.findViewById<View>(R.id.time_box).setOnClickListener { openSetTime() }

        dailySwitch.isChecked = store.enabled
        dailySwitch.setOnCheckedChangeListener { _, on ->
            store.enabled = on
            AlarmScheduler.scheduleDaily(a)
            updateUntil()
        }

        view.findViewById<Button>(R.id.test).setOnClickListener {
            AlarmScheduler.scheduleTest(a)
            testNote.visibility = View.VISIBLE
            handler.postDelayed({ testNote.visibility = View.INVISIBLE }, 10_000)
        }

        btnNotifications.setOnClickListener { requestNotifications() }
        btnFullScreen.setOnClickListener { PhoneSetup.openFullScreenSettings(a) }
        btnAutostart.setOnClickListener {
            store.autostartOpened = true
            PhoneSetup.openAutostart(a)
        }
        btnXiaomi.setOnClickListener {
            store.xiaomiPermsOpened = true
            PhoneSetup.openXiaomiPermissions(a)
        }
        btnBattery.setOnClickListener { PhoneSetup.openBattery(a) }

        // Make sure the stored alarm, and GeminiDate's walk reminders, are actually scheduled.
        AlarmScheduler.scheduleDaily(a)
        AlarmScheduler.scheduleReminders(a)
    }

    override fun onShow() {
        dailySwitch.isChecked = store.enabled
        showTime()
        updateSetupStatus()
        handler.removeCallbacks(refresher)
        handler.post(refresher)
    }

    override fun onHide() {
        handler.removeCallbacks(refresher)
    }

    // ---------------------------------------------------------------- set-time panel

    private fun openSetTime() {
        val twelve = !DateFormat.is24HourFormat(a)
        val p = a.overlay.show(R.layout.panel_set_time)
        p.findViewById<DotMatrixView>(R.id.heading).text = a.getString(R.string.heading_set_alarm)
        val display = p.findViewById<DotMatrixView>(R.id.set_display)
        val error = p.findViewById<TextView>(R.id.set_error)
        val am = p.findViewById<View>(R.id.set_am)
        val pm = p.findViewById<View>(R.id.set_pm)
        val amLabel = p.findViewById<DotMatrixView>(R.id.set_am_label)
        val pmLabel = p.findViewById<DotMatrixView>(R.id.set_pm_label)
        p.findViewById<View>(R.id.set_ampm).visibility = if (twelve) View.VISIBLE else View.GONE

        val entry = KeypadEntry(4)
        var isPm = store.hour >= 12
        var days = store.days.takeIf { it != 0 } ?: AlarmDays.EVERY_DAY

        // Day toggles: filled white = rings, outline = skipped.
        val dayRow = p.findViewById<LinearLayout>(R.id.set_days)
        val d = a.resources.displayMetrics.density
        val dayCells = AlarmDays.ORDER.mapIndexed { i, day ->
            val cell = FrameLayout(a).apply {
                setBackgroundResource(SharedR.drawable.pill_toggle)
                isClickable = true
                isFocusable = true
            }
            val label = DotMatrixView(a).apply {
                text = day.getDisplayName(TextStyle.NARROW, Locale.US)
                showDim = false
            }
            cell.addView(label, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, (12 * d).toInt(), android.view.Gravity.CENTER))
            dayRow.addView(cell, LinearLayout.LayoutParams((40 * d).toInt(), (40 * d).toInt()).apply {
                if (i > 0) marginStart = (6 * d).toInt()
            })
            Triple(day, cell, label)
        }

        fun renderDays() {
            for ((day, cell, label) in dayCells) {
                val on = AlarmDays.isOn(days, day)
                cell.isSelected = on
                label.litColor = a.getColor(if (on) SharedR.color.black else SharedR.color.grey)
                cell.contentDescription = a.getString(
                    R.string.cd_day,
                    day.getDisplayName(TextStyle.FULL, Locale.getDefault()),
                    a.getString(if (on) R.string.day_on else R.string.day_off),
                )
            }
        }

        fun currentText(): String {
            val h = if (twelve) (if (store.hour % 12 == 0) 12 else store.hour % 12) else store.hour
            return String.format(Locale.US, "%02d:%02d", h, store.minute)
        }

        fun render() {
            if (entry.isEmpty) {
                display.text = currentText()
                display.litColor = a.getColor(SharedR.color.grey) // showing the current time, not typed yet
            } else {
                display.text = TimeText.entryHm(entry.padded)
                display.litColor = a.getColor(SharedR.color.white)
            }
            am.isSelected = !isPm
            pm.isSelected = isPm
            amLabel.litColor = a.getColor(if (!isPm) SharedR.color.black else SharedR.color.white)
            pmLabel.litColor = a.getColor(if (isPm) SharedR.color.black else SharedR.color.white)
            error.visibility = View.INVISIBLE
        }

        p.findViewById<KeypadView>(R.id.set_keypad).onKey = { k ->
            if (k == "CLEAR") entry.clear() else entry.press(k)
            render()
        }
        for ((day, cell, _) in dayCells) {
            cell.setOnClickListener {
                days = AlarmDays.toggle(days, day)
                renderDays()
                error.visibility = View.INVISIBLE
            }
        }
        renderDays()
        am.setOnClickListener { isPm = false; render() }
        pm.setOnClickListener { isPm = true; render() }
        p.findViewById<View>(R.id.set_cancel).setOnClickListener { a.overlay.hide() }
        p.findViewById<View>(R.id.set_ok).setOnClickListener {
            val result: Pair<Int, Int>? = if (entry.isEmpty) {
                // Nothing typed: keep the time, apply an AM/PM change.
                val h12 = store.hour % 12
                (if (twelve) h12 + (if (isPm) 12 else 0) else store.hour) to store.minute
            } else {
                KeypadEntry.alarmTime(entry, twelve, isPm)
            }
            if (result == null) {
                error.setText(R.string.err_time)
                error.visibility = View.VISIBLE
                return@setOnClickListener
            }
            if (days == 0) {
                error.setText(R.string.err_no_days)
                error.visibility = View.VISIBLE
                return@setOnClickListener
            }
            store.days = days
            store.hour = result.first
            store.minute = result.second
            store.enabled = true
            dailySwitch.isChecked = true
            AlarmScheduler.scheduleDaily(a)
            a.overlay.hide()
            showTime()
            updateUntil()
        }
        render()
    }

    // ---------------------------------------------------------------- display

    private fun showTime() {
        val h = store.hour
        val m = store.minute
        if (DateFormat.is24HourFormat(a)) {
            timeView.text = String.format(Locale.US, "%02d:%02d", h, m)
            amPm.visibility = View.GONE
        } else {
            val h12 = if (h % 12 == 0) 12 else h % 12
            timeView.text = String.format(Locale.US, "%d:%02d", h12, m)
            amPm.text = if (h < 12) "AM" else "PM"
            amPm.visibility = View.VISIBLE
        }
        daysSummary.text = AlarmDays.summary(store.days) { it.getDisplayName(TextStyle.SHORT, Locale.US) }
        timeView.contentDescription = a.getString(
            R.string.cd_time,
            String.format(Locale.US, "%02d:%02d", h, m),
        )
    }

    /** "07:30", or "7:30 AM" when the phone uses 12-hour time. */
    private fun clockText(h: Int, m: Int): String =
        if (android.text.format.DateFormat.is24HourFormat(a)) String.format(Locale.US, "%02d:%02d", h, m)
        else String.format(Locale.US, "%d:%02d %s", if (h % 12 == 0) 12 else h % 12, m, if (h < 12) "AM" else "PM")

    private fun updateUntil() {
        val once = store.wakeOnce
        onceView.visibility = if (once != null) View.VISIBLE else View.GONE
        if (once != null) {
            val today = java.time.LocalDate.now()
            val day = when (once.date) {
                today -> a.getString(R.string.today)
                today.plusDays(1) -> a.getString(R.string.tomorrow)
                else -> once.date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
            }
            onceView.text = a.getString(R.string.wake_once_line, day, clockText(once.hour, once.minute))
        }
        val next = AlarmScheduler.nextRing(a)
        if (next == null) {
            untilView.setText(R.string.alarm_off)
            return
        }
        val ms = next - System.currentTimeMillis()
        val totalMin = (ms + 59_999) / 60_000
        val h = totalMin / 60
        val m = totalMin % 60
        untilView.text = when {
            h >= 24 -> a.getString(R.string.rings_in_dh, h / 24, h % 24)
            h == 0L -> a.getString(R.string.rings_in_m, m)
            else -> a.getString(R.string.rings_in_hm, h, m)
        }
    }

    // ---------------------------------------------------------------- phone setup

    private fun updateSetupStatus() {
        val fullScreenApplies = Build.VERSION.SDK_INT >= 34
        val items = listOf(
            Triple(btnNotifications, R.string.setup_notifications, PhoneSetup.notificationsOk(a)),
            Triple(btnFullScreen, R.string.setup_fullscreen, !fullScreenApplies || PhoneSetup.fullScreenOk(a) == true),
            Triple(btnAutostart, R.string.setup_autostart, store.autostartOpened),
            Triple(btnXiaomi, R.string.setup_xiaomi, store.xiaomiPermsOpened),
            Triple(btnBattery, R.string.setup_battery, PhoneSetup.batteryOk(a)),
        )
        val allDone = items.all { it.third }

        // Only pending items show; with nothing pending the whole section is hidden.
        for ((button, label, done) in items) {
            val applies = button !== btnFullScreen || fullScreenApplies
            button.visibility = if (applies && !done) View.VISIBLE else View.GONE
            button.text = a.getString(R.string.setup_item, a.getString(label), a.getString(if (done) R.string.status_ok else R.string.status_needed))
            button.isActivated = !done
        }
        val section = if (allDone) View.GONE else View.VISIBLE
        setupHeader.visibility = section
        setupItems.visibility = section
        setupHint.visibility = if (store.xiaomiPermsOpened) View.GONE else View.VISIBLE
    }

    private fun requestNotifications() {
        if (Build.VERSION.SDK_INT >= 33 &&
            a.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            a.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIFY)
        } else {
            PhoneSetup.openNotificationSettings(a)
        }
    }

    fun onPermissionResult(requestCode: Int, grantResults: IntArray) {
        if (requestCode != REQ_NOTIFY) return
        if (grantResults.firstOrNull() != PackageManager.PERMISSION_GRANTED) {
            // Denied before, so Android won't ask again: open the settings page.
            PhoneSetup.openNotificationSettings(a)
        }
        updateSetupStatus()
    }

    private companion object {
        const val REQ_NOTIFY = 10
    }
}
