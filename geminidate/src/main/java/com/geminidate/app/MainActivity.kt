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
import com.geminidate.app.tabs.DayTab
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
        private const val KEY_TAB = "tab"
        private const val REQ_CALENDAR = 10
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
        tabs = listOf(dayTab, TasksTab(this, content))
        for (t in tabs) {
            t.view.visibility = View.GONE
            content.addView(t.view)
        }
        buildTabBar()

        current = savedInstanceState?.getInt(KEY_TAB)
            ?: getPreferences(MODE_PRIVATE).getInt(KEY_TAB, TAB_DAY)
        select(current, animate = false)

        if (Build.VERSION.SDK_INT >= 33) {
            val cb = OnBackInvokedCallback { handleBack() }
            backCallback = cb
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_TAB, current)
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        tabs[current].onShow()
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

    /** Slides the open panel away and refreshes the visible tab. */
    fun closePanel() {
        val v = panel ?: return overlay.hide()
        panel = null
        currentFocus?.let { f ->
            getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(f.windowToken, 0)
        }
        Motion.exitPanel(v) {
            overlay.hide()
            tabs[current].onShow()
        }
    }

    private fun select(index: Int, animate: Boolean = true) {
        val i = index.coerceIn(0, tabs.size - 1)
        val changed = i != current
        if (resumed && changed) tabs[current].onHide()
        tabs.forEachIndexed { n, t -> t.view.visibility = if (n == i) View.VISIBLE else View.GONE }
        if (animate && changed) Motion.enterTab(tabs[i].view)
        tabButtons.forEachIndexed { n, (dot, label) ->
            val on = n == i
            dot.animate().cancel()
            if (on) {
                dot.visibility = View.VISIBLE
                if (animate && changed) {
                    dot.scaleX = 0f; dot.scaleY = 0f
                    dot.animate().scaleX(1f).scaleY(1f).setDuration(Motion.MEDIUM).setInterpolator(Motion.ease).start()
                }
            } else {
                dot.visibility = View.INVISIBLE
            }
            label.setTextColor(getColor(if (on) SharedR.color.white else SharedR.color.grey))
        }
        current = i
        if (resumed && changed) tabs[i].onShow()
    }

    private fun buildTabBar() {
        val bar = findViewById<LinearLayout>(R.id.tabbar)
        val d = resources.displayMetrics.density
        val names = listOf(R.string.tab_day, R.string.tab_tasks)
        for ((i, name) in names.withIndex()) {
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                val tv = TypedValue()
                theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true)
                setBackgroundResource(tv.resourceId)
                setOnClickListener {
                    if (i != current) Motion.tick(it)
                    if (this@MainActivity.overlay.isShowing) closePanel()
                    select(i)
                }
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

    fun requestCalendar() {
        getPreferences(MODE_PRIVATE).edit().putBoolean("calendar_asked", true).apply()
        requestPermissions(arrayOf(Manifest.permission.READ_CALENDAR), REQ_CALENDAR)
    }

    /** True once the user has said no and Android won't ask again. */
    fun calendarBlocked(): Boolean =
        getPreferences(MODE_PRIVATE).getBoolean("calendar_asked", false) &&
            !shouldShowRequestPermissionRationale(Manifest.permission.READ_CALENDAR) &&
            checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_CALENDAR) dayTab.onCalendarAccessChanged()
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
