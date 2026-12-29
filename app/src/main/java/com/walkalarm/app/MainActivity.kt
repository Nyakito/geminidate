package com.walkalarm.app

import com.walkalarm.shared.R as SharedR
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import com.walkalarm.app.tabs.AlarmTab
import com.walkalarm.app.tabs.ClockTab
import com.walkalarm.app.tabs.StopwatchTab
import com.walkalarm.app.tabs.Tab
import com.walkalarm.app.tabs.TimerTab
import com.walkalarm.app.ui.Overlay

/** Four tabs (Alarm, Clock, Timer, Stopwatch) and an overlay for in-app panels. */
class MainActivity : Activity() {

    companion object {
        const val EXTRA_TAB = "tab"
        /** From the Control Centre tile: open the Timer tab with NovaMode's setup. */
        const val EXTRA_NOVA_SETUP = "nova_setup"
        /** With [EXTRA_NOVA_SETUP]: the name to fill in, from a GeminiDate task. */
        const val EXTRA_NOVA_NAME = "nova_name"
        /** With [EXTRA_NOVA_SETUP]: that GeminiDate task's id, to send its focused time back. */
        const val EXTRA_NOVA_TASK = "nova_task"
        const val TAB_ALARM = 0
        const val TAB_CLOCK = 1
        const val TAB_TIMER = 2
        const val TAB_STOPWATCH = 3

        fun intent(context: Context, tab: Int): Intent =
            Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_TAB, tab)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }

    lateinit var overlay: Overlay
        private set

    private lateinit var tabs: List<Tab>
    private val tabButtons = mutableListOf<Pair<View, TextView>>()
    private var current = TAB_ALARM
    private var resumed = false
    private var backCallback: Any? = null

    private lateinit var alarmTab: AlarmTab
    private lateinit var timerTab: TimerTab

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        overlay = Overlay(findViewById(R.id.overlay))

        val content = findViewById<FrameLayout>(R.id.content)
        alarmTab = AlarmTab(this, content)
        timerTab = TimerTab(this, content)
        tabs = listOf(alarmTab, ClockTab(this, content), timerTab, StopwatchTab(this, content))
        for (t in tabs) {
            t.view.visibility = View.GONE
            content.addView(t.view)
        }
        buildTabBar()
        findViewById<com.walkalarm.app.ui.DotMatrixView>(R.id.info_glyph).text = "\u2139"
        findViewById<View>(R.id.info_button).setOnClickListener { openAbout() }

        current = savedInstanceState?.getInt(EXTRA_TAB)
            ?: intent.getIntExtra(EXTRA_TAB, -1).takeIf { it >= 0 }
            ?: getPreferences(MODE_PRIVATE).getInt(EXTRA_TAB, TAB_ALARM)
        select(current)
        openNovaIfAsked(intent)

        if (Build.VERSION.SDK_INT >= 33) {
            val cb = OnBackInvokedCallback { handleBack() }
            backCallback = cb
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getIntExtra(EXTRA_TAB, -1).takeIf { it >= 0 }?.let {
            overlay.hide()
            select(it)
        }
        openNovaIfAsked(intent)
    }

    private fun openNovaIfAsked(i: Intent) {
        if (!i.getBooleanExtra(EXTRA_NOVA_SETUP, false)) return
        val name = i.getStringExtra(EXTRA_NOVA_NAME)
        i.removeExtra(EXTRA_NOVA_SETUP)
        val task = i.getLongExtra(EXTRA_NOVA_TASK, -1)
        i.removeExtra(EXTRA_NOVA_NAME)
        i.removeExtra(EXTRA_NOVA_TASK)
        select(TAB_TIMER)
        timerTab.openNovaFromTile(name, task)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(EXTRA_TAB, current)
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        tabs[current].onShow()
    }

    override fun onPause() {
        resumed = false
        tabs[current].onHide()
        getPreferences(MODE_PRIVATE).edit().putInt(EXTRA_TAB, current).apply()
        super.onPause()
    }

    override fun onDestroy() {
        if (Build.VERSION.SDK_INT >= 33) {
            (backCallback as? OnBackInvokedCallback)?.let { onBackInvokedDispatcher.unregisterOnBackInvokedCallback(it) }
        }
        super.onDestroy()
    }

    private fun select(index: Int) {
        val i = index.coerceIn(0, tabs.size - 1)
        if (resumed && i != current) tabs[current].onHide()
        tabs.forEachIndexed { n, t -> t.view.visibility = if (n == i) View.VISIBLE else View.GONE }
        tabButtons.forEachIndexed { n, (dot, label) ->
            val on = n == i
            dot.visibility = if (on) View.VISIBLE else View.INVISIBLE
            label.setTextColor(getColor(if (on) SharedR.color.white else SharedR.color.grey))
            label.isSelected = on
        }
        val changed = i != current
        current = i
        if (resumed && changed) tabs[i].onShow()
    }

    private fun buildTabBar() {
        val bar = findViewById<LinearLayout>(R.id.tabbar)
        val d = resources.displayMetrics.density
        val names = listOf(R.string.tab_alarm, R.string.tab_clock, R.string.tab_timer, R.string.tab_stopwatch)
        for ((i, name) in names.withIndex()) {
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                val tv = TypedValue()
                theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true)
                setBackgroundResource(tv.resourceId)
                setOnClickListener { this@MainActivity.overlay.hide(); select(i) }
            }
            val dot = View(this).apply { setBackgroundResource(SharedR.drawable.red_dot) }
            cell.addView(dot, LinearLayout.LayoutParams((5 * d).toInt(), (5 * d).toInt()).apply {
                bottomMargin = (8 * d).toInt()
            })
            val label = TextView(this).apply {
                setText(name)
                isAllCaps = true
                typeface = android.graphics.Typeface.MONOSPACE
                letterSpacing = 0.12f
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                gravity = Gravity.CENTER
                maxLines = 1
            }
            cell.addView(label)
            bar.addView(cell, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
            tabButtons.add(dot to label)
        }
    }

    /** About panel: version, developer, licence, and a link to the source. */
    private fun openAbout() {
        val p = overlay.show(R.layout.panel_about)
        p.findViewById<com.walkalarm.app.ui.DotMatrixView>(R.id.heading).text = getString(R.string.heading_about)
        val version = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "?"
        } catch (e: Exception) {
            "?"
        }
        p.findViewById<com.walkalarm.app.ui.DotMatrixView>(R.id.about_version).text = "V$version"
        p.findViewById<View>(R.id.about_source).setOnClickListener {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(getString(R.string.source_url))))
            } catch (e: android.content.ActivityNotFoundException) {
                // No browser: say where to go instead of a system toast.
                (it as android.widget.Button).setText(R.string.about_no_browser)
            }
        }
        p.findViewById<View>(R.id.about_close).setOnClickListener { overlay.hide() }
    }

    private fun handleBack() {
        if (overlay.isShowing) overlay.hide() else finish()
    }

    @Deprecated("Handled with OnBackInvokedCallback on 33+")
    @Suppress("MissingSuperCall")
    override fun onBackPressed() = handleBack()

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        alarmTab.onPermissionResult(requestCode, grantResults)
    }
}
