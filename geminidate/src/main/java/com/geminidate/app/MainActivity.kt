package com.geminidate.app

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import com.geminidate.app.reminders.Notifier
import com.geminidate.app.reminders.ReminderScheduler
import com.geminidate.app.tabs.DayTab
import com.geminidate.app.tabs.NotesTab
import com.geminidate.app.tabs.RemindersTab
import com.geminidate.app.tabs.Tab
import com.geminidate.app.tabs.TasksTab
import com.geminidate.app.ui.Motion
import com.walkalarm.app.ui.Overlay
import com.walkalarm.shared.R as SharedR

/** Day and Tasks tabs, plus an overlay for in-app panels. */
class MainActivity : Activity() {

    companion object {
        const val TAB_DAY = 0
        const val TAB_TASKS = 1
        const val TAB_REMINDERS = 2
        const val TAB_NOTES = 3
        const val EXTRA_TAB = "tab"
        /** Open the plan panel (tomorrow's list at bedtime). */
        const val EXTRA_PLAN = "plan"

        fun planIntent(c: android.content.Context): android.content.Intent =
            android.content.Intent(c, MainActivity::class.java)
                .putExtra(EXTRA_PLAN, true)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        private const val KEY_TAB = "tab"
        private const val REQ_CALENDAR = 10
        private const val REQ_NOTIFICATIONS = 11
        private const val REQ_CONTACTS = 12
    }

    lateinit var overlay: Overlay
        private set

    private lateinit var tabs: List<Tab>
    private lateinit var dayTab: DayTab
    private val tabButtons = mutableListOf<Pair<View, TextView>>()
    private var current = TAB_DAY
    private var resumed = false
    private var backCallback: Any? = null
    private var panel: View? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        overlay = Overlay(findViewById(R.id.overlay))

        val content = findViewById<FrameLayout>(R.id.content)
        dayTab = DayTab(this, content)
        tabs = listOf(dayTab, TasksTab(this, content), RemindersTab(this, content), NotesTab(this, content))
        for (t in tabs) {
            t.view.visibility = View.GONE
            content.addView(t.view)
        }
        buildTabBar()

        current = intent.getIntExtra(EXTRA_TAB, -1).takeIf { it >= 0 }
            ?: savedInstanceState?.getInt(KEY_TAB)
            ?: getPreferences(MODE_PRIVATE).getInt(KEY_TAB, TAB_DAY)
        select(current, animate = false)

        handleOffer(intent)
        openPlanIfAsked(intent)

        // A fresh install or a force-stop gets no boot broadcast: set the alarms here too.
        Notifier.ensureChannels(this)
        // Off the main thread: walk reminders are handed to O'clock, which may have to start.
        val app = applicationContext
        Thread { ReminderScheduler.scheduleAll(app); com.geminidate.app.plan.PlanAlarms.schedule(app) }.start()

        if (Build.VERSION.SDK_INT >= 33) {
            val cb = OnBackInvokedCallback { handleBack() }
            backCallback = cb
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb)
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val tab = intent.getIntExtra(EXTRA_TAB, -1)
        if (tab >= 0) {
            if (overlay.isShowing) closePanel()
            select(tab)
        }
        handleOffer(intent)
        openPlanIfAsked(intent)
    }

    private fun openPlanIfAsked(i: android.content.Intent) {
        if (!i.getBooleanExtra(EXTRA_PLAN, false)) return
        i.removeExtra(EXTRA_PLAN)
        if (overlay.isShowing) closePanel { com.geminidate.app.plan.PlanPanel.open(this) }
        else com.geminidate.app.plan.PlanPanel.open(this)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_TAB, current)
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        tabs[current].onShow()
        // Contacts may have changed while we were away.
        if (com.geminidate.app.reminders.BirthdaySync.on(this)) com.geminidate.app.reminders.BirthdaySync.later(this, always = false) { if (resumed) tabs[current].onShow() }
    }

    /** Birthdays from contacts: asks for contacts first, once; after a no, only Settings can allow it. */
    fun turnBirthdays(on: Boolean) {
        val sync = com.geminidate.app.reminders.BirthdaySync
        if (!on) { sync.turn(this, false) { tabs[current].onShow() }; return }
        if (sync.allowed(this)) { sync.turn(this, true) { tabs[current].onShow() }; return }
        val asked = getPreferences(MODE_PRIVATE).getBoolean("contacts_asked", false)
        if (asked && !shouldShowRequestPermissionRationale(Manifest.permission.READ_CONTACTS)) {
            try {
                startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", packageName, null)))
            } catch (e: android.content.ActivityNotFoundException) {}
            return
        }
        getPreferences(MODE_PRIVATE).edit().putBoolean("contacts_asked", true).apply()
        requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), REQ_CONTACTS)
    }

    override fun onPause() {
        resumed = false
        tabs[current].onHide()
        getPreferences(MODE_PRIVATE).edit().putInt(KEY_TAB, current).apply()
        super.onPause()
    }

    override fun onDestroy() {
        if (Build.VERSION.SDK_INT >= 33) {
            (backCallback as? OnBackInvokedCallback)?.let { onBackInvokedDispatcher.unregisterOnBackInvokedCallback(it) }
        }
        super.onDestroy()
    }

    /** Shows an in-app panel that slides up. [onClose] runs once it has gone. */
    fun openPanel(layout: Int, onClose: (() -> Unit)? = null): View {
        val v = overlay.show(layout, onClose)
        panel = v
        Motion.enterPanel(v)
        return v
    }

    /** Slides the open panel away and refreshes the visible tab; [then] runs once it's gone. */
    fun closePanel(then: (() -> Unit)? = null) {
        val v = panel ?: run { overlay.hide(); then?.invoke(); return }
        panel = null
        currentFocus?.let { f ->
            getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(f.windowToken, 0)
        }
        Motion.exitPanel(v) {
            overlay.hide()
            tabs[current].onShow()
            then?.invoke()
        }
    }

    private fun select(index: Int, animate: Boolean = true) {
        val i = index.coerceIn(0, tabs.size - 1)
        val changed = i != current
        if (resumed && changed) tabs[current].onHide()
        tabs.forEachIndexed { n, t -> t.view.visibility = if (n == i) View.VISIBLE else View.GONE }
        if (animate && changed) Motion.enterTab(tabs[i].view)
        tabButtons.forEachIndexed { n, (cell, label) ->
            val on = n == i
            cell.isSelected = on
            label.visibility = if (on) View.VISIBLE else View.GONE
            (cell.layoutParams as LinearLayout.LayoutParams).weight = if (on) 1.7f else 1f
        }
        findViewById<View>(R.id.tabbar).requestLayout()
        current = i
        if (resumed && changed) tabs[i].onShow()
    }

    /** Floating tab bar: icons, and the chosen tab grows into a red pill with its name. */
    private fun buildTabBar() {
        val bar = findViewById<LinearLayout>(R.id.tabbar)
        val d = resources.displayMetrics.density
        val names = listOf(R.string.tab_day, R.string.tab_tasks, R.string.tab_reminders, R.string.tab_notes)
        val icons = listOf(R.drawable.ic_tab_day, R.drawable.ic_tab_tasks, R.drawable.ic_tab_reminders, R.drawable.ic_tab_notes)
        val tint = getColorStateList(R.color.tab_icon)
        for ((i, name) in names.withIndex()) {
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                setBackgroundResource(R.drawable.tab_chosen)
                contentDescription = getString(name)
                setOnClickListener {
                    if (i != current) Motion.tick(it)
                    if (this@MainActivity.overlay.isShowing) closePanel()
                    select(i)
                }
            }
            val icon = android.widget.ImageView(this).apply {
                setImageResource(icons[i])
                imageTintList = tint
                isDuplicateParentStateEnabled = true
            }
            cell.addView(icon, LinearLayout.LayoutParams((22 * d).toInt(), (22 * d).toInt()))
            val label = TextView(this).apply {
                setText(name)
                typeface = resources.getFont(R.font.space_grotesk)
                fontVariationSettings = "'wght' 500"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setTextColor(getColor(SharedR.color.white))
                maxLines = 1
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            cell.addView(label, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginStart = (8 * d).toInt()
            })
            bar.addView(cell, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
            tabButtons.add(cell to label)
        }
        if (Build.VERSION.SDK_INT >= 29) bar.layoutTransition = android.animation.LayoutTransition().apply {
            enableTransitionType(android.animation.LayoutTransition.CHANGING)
        }
    }

    fun requestCalendar() {
        getPreferences(MODE_PRIVATE).edit().putBoolean("calendar_asked", true).apply()
        requestPermissions(arrayOf(Manifest.permission.READ_CALENDAR), REQ_CALENDAR)
    }

    /** True once the user has said no and Android won't ask again. */
    fun calendarBlocked(): Boolean =
        getPreferences(MODE_PRIVATE).getBoolean("calendar_asked", false) &&
            !shouldShowRequestPermissionRationale(Manifest.permission.READ_CALENDAR) &&
            checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED

    /** Edit on a suggestion: the reminder panel, filled in from the notification. */
    private fun handleOffer(i: android.content.Intent) {
        val o = Notifier.offerOf(i) ?: return
        getSystemService(android.app.NotificationManager::class.java).cancel(i.getIntExtra(Notifier.EXTRA_S_NOTIFY, 0))
        i.removeExtra(Notifier.EXTRA_S_TITLE) // not again on rotation
        val open = {
            select(TAB_REMINDERS)
            com.geminidate.app.tabs.ReminderPanel.open(
                this, null, com.geminidate.app.tabs.ReminderPanel.Prefill(o.title, o.date, o.time, o.repeat),
            )
        }
        if (overlay.isShowing) closePanel { open() } else window.decorView.post { open() }
    }

    /**
     * Called when a reminder is saved (panel or quick add): the first time,
     * Android 13+ shows its own question. Never sends the user to Settings.
     */
    fun ensureNotifications() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            !getPreferences(MODE_PRIVATE).getBoolean("notifications_asked", false)
        ) askNotifications()
    }

    /** Android 13+ asks at runtime; without it reminders are dropped silently. */
    fun askNotifications() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            !getPreferences(MODE_PRIVATE).getBoolean("notifications_asked", false)
        ) {
            getPreferences(MODE_PRIVATE).edit().putBoolean("notifications_asked", true).apply()
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIFICATIONS)
        } else {
            // Asked before, or switched off later: only Settings can turn it back on.
            try {
                startActivity(
                    android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName)
                )
            } catch (e: android.content.ActivityNotFoundException) {}
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_CALENDAR) dayTab.onCalendarAccessChanged()
        if (requestCode == REQ_NOTIFICATIONS) tabs[current].onShow()
        if (requestCode == REQ_CONTACTS && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            com.geminidate.app.reminders.BirthdaySync.turn(this, true) { tabs[current].onShow() }
        }
    }

    private fun handleBack() {
        when {
            overlay.isShowing -> closePanel()
            tabs[current].onBack() -> Unit
            else -> finish()
        }
    }

    @Deprecated("Handled with OnBackInvokedCallback on 33+")
    @Suppress("MissingSuperCall")
    override fun onBackPressed() = handleBack()
}
