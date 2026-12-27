package com.walkalarm.app.tabs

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
import com.walkalarm.app.core.KeypadEntry
import com.walkalarm.app.core.TimeText
import com.walkalarm.app.ui.DotMatrixView
import com.walkalarm.app.ui.KeypadView
import java.util.Locale

/** The wake alarm: time, "Ring every day", test, and phone setup. */
class AlarmTab(private val a: MainActivity, parent: ViewGroup) : Tab {

    override val view: View = LayoutInflater.from(a).inflate(R.layout.tab_alarm, parent, false)

    private val store = AlarmStore(a)
    private val timeView: DotMatrixView = view.findViewById(R.id.time)
    private val amPm: DotMatrixView = view.findViewById(R.id.am_pm)
    private val untilView: TextView = view.findViewById(R.id.until)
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

        // Make sure the stored alarm is actually scheduled.
        AlarmScheduler.scheduleDaily(a)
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

        fun currentText(): String {
            val h = if (twelve) (if (store.hour % 12 == 0) 12 else store.hour % 12) else store.hour
            return String.format(Locale.US, "%02d:%02d", h, store.minute)
        }

        fun render() {
            if (entry.isEmpty) {
                display.text = currentText()
                display.litColor = a.getColor(R.color.grey) // showing the current time, not typed yet
            } else {
                display.text = TimeText.entryHm(entry.padded)
                display.litColor = a.getColor(R.color.white)
            }
            am.isSelected = !isPm
            pm.isSelected = isPm
            amLabel.litColor = a.getColor(if (!isPm) R.color.black else R.color.white)
            pmLabel.litColor = a.getColor(if (isPm) R.color.black else R.color.white)
            error.visibility = View.INVISIBLE
        }

        p.findViewById<KeypadView>(R.id.set_keypad).onKey = { k ->
            if (k == "CLEAR") entry.clear() else entry.press(k)
            render()
        }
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
        timeView.contentDescription = a.getString(
            R.string.cd_time,
            DateFormat.getTimeFormat(a).format(AlarmScheduler.nextTrigger(h, m)),
        )
    }

    private fun updateUntil() {
        if (!store.enabled) {
            untilView.setText(R.string.alarm_off)
            return
        }
        val ms = AlarmScheduler.nextTrigger(store.hour, store.minute) - System.currentTimeMillis()
        val totalMin = (ms + 59_999) / 60_000
        val h = totalMin / 60
        val m = totalMin % 60
        untilView.text = if (h == 0L) a.getString(R.string.rings_in_m, m) else a.getString(R.string.rings_in_hm, h, m)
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
