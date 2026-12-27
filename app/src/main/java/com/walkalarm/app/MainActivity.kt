package com.walkalarm.app

import android.Manifest
import android.app.Activity
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.format.DateFormat
import android.view.View
import android.widget.Button
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.walkalarm.app.ui.DotMatrixView
import java.util.Locale

class MainActivity : Activity() {

    private lateinit var store: AlarmStore
    private lateinit var timeView: DotMatrixView
    private lateinit var amPm: TextView
    private lateinit var untilView: TextView
    private lateinit var dailySwitch: Switch

    private lateinit var btnNotifications: Button
    private lateinit var btnFullScreen: Button
    private lateinit var btnAutostart: Button
    private lateinit var btnXiaomi: Button
    private lateinit var btnBattery: Button
    private lateinit var setupHeader: TextView
    private lateinit var setupItems: View
    private lateinit var setupHint: View
    private var setupExpanded = false

    private val handler = Handler(Looper.getMainLooper())
    private val refresher = object : Runnable {
        override fun run() {
            updateUntil()
            handler.postDelayed(this, 15_000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        store = AlarmStore(this)

        timeView = findViewById(R.id.time)
        amPm = findViewById(R.id.am_pm)
        untilView = findViewById(R.id.until)
        dailySwitch = findViewById(R.id.daily)

        findViewById<View>(R.id.time_box).setOnClickListener { pickTime() }

        dailySwitch.isChecked = store.enabled
        dailySwitch.setOnCheckedChangeListener { _, on ->
            store.enabled = on
            AlarmScheduler.scheduleDaily(this)
            updateUntil()
        }

        findViewById<Button>(R.id.test).setOnClickListener {
            AlarmScheduler.scheduleTest(this)
            Toast.makeText(this, R.string.test_scheduled, Toast.LENGTH_SHORT).show()
        }

        btnNotifications = findViewById(R.id.setup_notifications)
        btnFullScreen = findViewById(R.id.setup_fullscreen)
        btnAutostart = findViewById(R.id.setup_autostart)
        btnXiaomi = findViewById(R.id.setup_xiaomi)
        btnBattery = findViewById(R.id.setup_battery)

        btnNotifications.setOnClickListener { requestNotifications() }
        btnFullScreen.setOnClickListener { PhoneSetup.openFullScreenSettings(this) }
        btnAutostart.setOnClickListener {
            store.autostartOpened = true
            PhoneSetup.openAutostart(this)
        }
        btnXiaomi.setOnClickListener {
            store.xiaomiPermsOpened = true
            PhoneSetup.openXiaomiPermissions(this)
        }
        setupHeader = findViewById(R.id.setup_header)
        setupItems = findViewById(R.id.setup_items)
        setupHint = findViewById(R.id.setup_hint)
        setupHeader.setOnClickListener {
            setupExpanded = !setupExpanded
            updateSetupStatus()
        }
        btnBattery.setOnClickListener { PhoneSetup.openBattery(this) }

        // Make sure the stored alarm is actually scheduled.
        AlarmScheduler.scheduleDaily(this)
    }

    override fun onResume() {
        super.onResume()
        showTime()
        updateSetupStatus()
        handler.post(refresher)
    }

    override fun onPause() {
        handler.removeCallbacks(refresher)
        super.onPause()
    }

    private fun pickTime() {
        TimePickerDialog(
            this,
            android.R.style.Theme_DeviceDefault_Dialog_Alert,
            { _, h, m ->
                store.hour = h
                store.minute = m
                store.enabled = true
                dailySwitch.isChecked = true // also schedules via the listener
                AlarmScheduler.scheduleDaily(this)
                showTime()
                updateUntil()
            },
            store.hour, store.minute, DateFormat.is24HourFormat(this),
        ).show()
    }

    private fun showTime() {
        val h = store.hour
        val m = store.minute
        if (DateFormat.is24HourFormat(this)) {
            timeView.text = String.format(Locale.US, "%02d:%02d", h, m)
            amPm.visibility = View.GONE
        } else {
            val h12 = if (h % 12 == 0) 12 else h % 12
            timeView.text = String.format(Locale.US, "%d:%02d", h12, m)
            amPm.text = if (h < 12) "AM" else "PM"
            amPm.visibility = View.VISIBLE
        }
        timeView.contentDescription = getString(R.string.cd_time, DateFormat.getTimeFormat(this).format(
            AlarmScheduler.nextTrigger(h, m),
        ))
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
        untilView.text = when {
            h == 0L -> getString(R.string.rings_in_m, m)
            else -> getString(R.string.rings_in_hm, h, m)
        }
    }

    private fun updateSetupStatus() {
        val fullScreenApplies = Build.VERSION.SDK_INT >= 34
        val items = listOf(
            Triple(btnNotifications, R.string.setup_notifications, PhoneSetup.notificationsOk(this)),
            Triple(btnFullScreen, R.string.setup_fullscreen, !fullScreenApplies || PhoneSetup.fullScreenOk(this) == true),
            Triple(btnAutostart, R.string.setup_autostart, store.autostartOpened),
            Triple(btnXiaomi, R.string.setup_xiaomi, store.xiaomiPermsOpened),
            Triple(btnBattery, R.string.setup_battery, PhoneSetup.batteryOk(this)),
        )
        val allDone = items.all { it.third }

        for ((button, label, done) in items) {
            val applies = button !== btnFullScreen || fullScreenApplies
            // Finished items hide, unless the list was opened from the "done" line.
            button.visibility = if (applies && (!done || setupExpanded)) View.VISIBLE else View.GONE
            mark(button, label, done)
        }

        when {
            !allDone -> {
                setupHeader.setText(R.string.phone_setup)
                setupHeader.isClickable = false
                setupItems.visibility = View.VISIBLE
                setupHint.visibility = if (!store.xiaomiPermsOpened || setupExpanded) View.VISIBLE else View.GONE
            }
            setupExpanded -> {
                setupHeader.setText(R.string.setup_done_hide)
                setupHeader.isClickable = true
                setupItems.visibility = View.VISIBLE
                setupHint.visibility = View.VISIBLE
            }
            else -> {
                setupHeader.setText(R.string.setup_done_show)
                setupHeader.isClickable = true
                setupItems.visibility = View.GONE
            }
        }
    }

    private fun mark(b: Button, label: Int, ok: Boolean) {
        val suffix = getString(if (ok) R.string.status_ok else R.string.status_needed)
        b.text = getString(R.string.setup_item, getString(label), suffix)
        b.isActivated = !ok // red outline when something is missing
    }

    private fun requestNotifications() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIFY)
        } else {
            PhoneSetup.openNotificationSettings(this)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_NOTIFY) {
            if (grantResults.firstOrNull() != PackageManager.PERMISSION_GRANTED) {
                // Denied before, so Android won't ask again: open the settings page.
                PhoneSetup.openNotificationSettings(this)
            }
            updateSetupStatus()
        }
    }

    private companion object {
        const val REQ_NOTIFY = 10
    }
}
