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

/**
 * Four tabs (Alarm, Clock, Timer, Stopwatch) and an overlay for in-app panels.
 * Opens only once the phone is set up for the alarm; until then SetupActivity shows.
 */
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
    /** About was opened from Settings, so Back and Close return there. */
    private var backToSettings = false

    private lateinit var alarmTab: AlarmTab
    private lateinit var timerTab: TimerTab

    /** Sends the user through setup first while anything the alarm needs is missing. */
    private fun gateIfNeeded(): Boolean {
        if (PhoneSetup.allDone(this)) return false
        startActivity(SetupActivity.gate(this, Intent(intent).putExtra(EXTRA_TAB, if (::tabs.isInitialized) current else intent.getIntExtra(EXTRA_TAB, -1))))
        finish()
        overridePendingTransition(0, 0)
        return true
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (gateIfNeeded()) return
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
        findViewById<View>(R.id.settings_button).setOnClickListener { openSettings() }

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
            backToSettings = false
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
        // Something was taken away while the app was in the background.
        if (gateIfNeeded()) return
        resumed = true
        tabs[current].onShow()
    }

    override fun onPause() {
        if (!resumed) return super.onPause()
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
        tabButtons.forEachIndexed { n, (cell, label) ->
            val on = n == i
            cell.isSelected = on
            label.visibility = if (on) View.VISIBLE else View.GONE
            (cell.layoutParams as LinearLayout.LayoutParams).weight = if (on) 1.7f else 1f
        }
        findViewById<View>(R.id.tabbar).requestLayout()
        val changed = i != current
        current = i
        if (resumed && changed) tabs[i].onShow()
    }

    /** Floating tab bar: icons, and the chosen tab grows into a red pill with its name. */
    private fun buildTabBar() {
        val bar = findViewById<LinearLayout>(R.id.tabbar)
        val d = resources.displayMetrics.density
        val names = listOf(R.string.tab_alarm, R.string.tab_clock, R.string.tab_timer, R.string.tab_stopwatch)
        val icons = listOf(R.drawable.ic_tab_alarm, R.drawable.ic_tab_clock, R.drawable.ic_tab_timer, R.drawable.ic_tab_stopwatch)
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
                    it.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                    backToSettings = false
                    this@MainActivity.overlay.hide()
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

    // ---------------------------------------------------------------- settings

    /** Settings: how the alarm wakes you, phone setup, and About. */
    fun openSettings() {
        backToSettings = false
        val p = overlay.show(R.layout.panel_settings) { if (current == TAB_ALARM && resumed) alarmTab.onShow() }
        val store = AlarmStore(this)
        p.findViewById<com.walkalarm.app.ui.DotMatrixView>(R.id.heading).text = getString(R.string.heading_settings)
        p.findViewById<View>(R.id.settings_back).setOnClickListener { overlay.hide() }

        val rows = listOf(
            Triple(com.walkalarm.app.core.AlarmStyle.WALK, R.id.style_walk, com.walkalarm.app.ui.DotArt.WALK),
            Triple(com.walkalarm.app.core.AlarmStyle.SUMS, R.id.style_sums, com.walkalarm.app.ui.DotArt.SUMS),
            Triple(com.walkalarm.app.core.AlarmStyle.GENTLE, R.id.style_gentle, com.walkalarm.app.ui.DotArt.GENTLE),
        )
        val walkChips = p.findViewById<LinearLayout>(R.id.walk_chips)
        val snoozeChips = p.findViewById<LinearLayout>(R.id.snooze_chips)

        fun render() {
            val chosen = store.style
            for ((style, id, art) in rows) {
                val row = p.findViewById<View>(id)
                val on = style == chosen
                row.findViewById<com.walkalarm.app.ui.DotArtView>(R.id.opt_art).art = art
                row.findViewById<View>(R.id.opt_tile).isSelected = on
                row.findViewById<View>(R.id.opt_radio).isSelected = on
                row.findViewById<TextView>(R.id.opt_name).text = styleName(style, store)
                row.findViewById<TextView>(R.id.opt_desc).text = styleDesc(style, store)
                row.contentDescription = styleName(style, store) + ". " + styleDesc(style, store)
                row.isSelected = on
            }
            p.findViewById<View>(R.id.walk_options).visibility =
                if (chosen == com.walkalarm.app.core.AlarmStyle.WALK) View.VISIBLE else View.GONE
            p.findViewById<View>(R.id.snooze_options).visibility =
                if (chosen == com.walkalarm.app.core.AlarmStyle.GENTLE) View.VISIBLE else View.GONE
            for (i in 0 until walkChips.childCount) walkChips.getChildAt(i).isSelected =
                com.walkalarm.app.core.AlarmStyle.WALK_CHOICES[i] == store.walkMetres
            for (i in 0 until snoozeChips.childCount) snoozeChips.getChildAt(i).isSelected =
                com.walkalarm.app.core.AlarmStyle.SNOOZE_CHOICES[i] == store.snoozeMinutes
        }

        for ((style, id, _) in rows) {
            p.findViewById<View>(id).setOnClickListener {
                it.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                store.style = style
                render()
            }
        }
        fun chips(box: LinearLayout, values: List<Int>, label: Int, pick: (Int) -> Unit) {
            val d = resources.displayMetrics.density
            for ((i, v) in values.withIndex()) {
                val chip = TextView(this, null, 0, R.style.NovaChip).apply {
                    text = getString(label, v)
                    setOnClickListener { pick(v); render() }
                }
                box.addView(chip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, (44 * d).toInt()).apply {
                    if (i > 0) marginStart = (8 * d).toInt()
                })
            }
        }
        chips(walkChips, com.walkalarm.app.core.AlarmStyle.WALK_CHOICES, R.string.metres_chip) { store.walkMetres = it }
        chips(snoozeChips, com.walkalarm.app.core.AlarmStyle.SNOOZE_CHOICES, R.string.minutes_chip) { store.snoozeMinutes = it }

        p.findViewById<View>(R.id.settings_setup).setOnClickListener { startActivity(SetupActivity.review(this)) }
        p.findViewById<TextView>(R.id.settings_about_sub).text = getString(R.string.settings_about_sub, versionName())
        p.findViewById<View>(R.id.settings_about).setOnClickListener { openAbout() }
        render()
    }

    fun styleName(style: com.walkalarm.app.core.AlarmStyle, store: AlarmStore): String = when (style) {
        com.walkalarm.app.core.AlarmStyle.WALK -> getString(R.string.style_walk_name, store.walkMetres)
        com.walkalarm.app.core.AlarmStyle.SUMS -> getString(R.string.style_sums)
        com.walkalarm.app.core.AlarmStyle.GENTLE -> getString(R.string.style_gentle)
    }

    fun styleDesc(style: com.walkalarm.app.core.AlarmStyle, store: AlarmStore): String = when (style) {
        com.walkalarm.app.core.AlarmStyle.WALK -> getString(R.string.style_walk_desc, store.walkMetres)
        com.walkalarm.app.core.AlarmStyle.SUMS -> getString(R.string.style_sums_desc, com.walkalarm.app.core.Sums.COUNT)
        com.walkalarm.app.core.AlarmStyle.GENTLE -> getString(R.string.style_gentle_desc, store.snoozeMinutes)
    }

    private fun versionName(): String = try {
        packageManager.getPackageInfo(packageName, 0).versionName ?: "?"
    } catch (e: Exception) {
        "?"
    }

    /** About panel: version, developer, licence, and a link to the source. */
    private fun openAbout() {
        val p = overlay.show(R.layout.panel_about)
        backToSettings = true
        p.findViewById<com.walkalarm.app.ui.DotMatrixView>(R.id.heading).text = getString(R.string.heading_about)
        p.findViewById<com.walkalarm.app.ui.DotMatrixView>(R.id.about_version).text = "V${versionName()}"
        p.findViewById<View>(R.id.about_source).setOnClickListener {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(getString(R.string.source_url))))
            } catch (e: android.content.ActivityNotFoundException) {
                // No browser: say where to go instead of a system toast.
                (it as android.widget.Button).setText(R.string.about_no_browser)
            }
        }
        p.findViewById<View>(R.id.about_close).setOnClickListener { openSettings() }
    }

    private fun handleBack() {
        when {
            overlay.isShowing && backToSettings -> openSettings()
            overlay.isShowing -> overlay.hide()
            else -> finish()
        }
    }

    @Deprecated("Handled with OnBackInvokedCallback on 33+")
    @Suppress("MissingSuperCall")
    override fun onBackPressed() = handleBack()

}
