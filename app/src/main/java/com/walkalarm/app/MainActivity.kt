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
        // Setup also asks for an alarm type until one has been picked.
        if (PhoneSetup.allDone(this) && AlarmStore(this).styleChosen) return false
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
        // An alarm is ringing but its screen was closed: take them back to it.
        if (AlarmService.isRinging()) {
            startActivity(Intent(this, RingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        resumed = true
        tabs[current].onShow()
        // Settings open: look again, e.g. the alarm volume was changed in the phone's settings.
        settingsRefresh?.invoke()
    }

    override fun onPause() {
        stopPreview()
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
        val p = overlay.show(R.layout.panel_settings) {
            stopPreview()
            settingsRefresh = null
            if (current == TAB_ALARM && resumed) alarmTab.onShow()
        }
        val store = AlarmStore(this)
        p.findViewById<com.walkalarm.app.ui.DotMatrixView>(R.id.heading).text = getString(R.string.heading_settings)
        p.findViewById<View>(R.id.settings_back).setOnClickListener { overlay.hide() }

        val rows = listOf(
            com.walkalarm.app.core.AlarmStyle.WALK to R.id.style_walk,
            com.walkalarm.app.core.AlarmStyle.SUMS to R.id.style_sums,
            com.walkalarm.app.core.AlarmStyle.GENTLE to R.id.style_gentle,
        )
        val walkChips = p.findViewById<LinearLayout>(R.id.walk_chips)
        val sumsChips = p.findViewById<LinearLayout>(R.id.sums_chips)
        val snoozeChips = p.findViewById<LinearLayout>(R.id.snooze_chips)
        val soundList = p.findViewById<LinearLayout>(R.id.sound_list)
        val sounds = com.walkalarm.app.core.GentleSound.entries

        fun render() {
            val chosen = store.style
            for ((style, id) in rows) {
                val row = p.findViewById<View>(id)
                val on = style == chosen
                row.findViewById<com.walkalarm.app.ui.DotArtView>(R.id.opt_art).art = Styles.art(style)
                row.findViewById<View>(R.id.opt_tile).isSelected = on
                row.findViewById<View>(R.id.opt_radio).isSelected = on
                row.findViewById<TextView>(R.id.opt_name).text = Styles.name(this, style, store)
                row.findViewById<TextView>(R.id.opt_desc).text = Styles.desc(this, style, store)
                row.contentDescription = Styles.name(this, style, store) + ". " + Styles.desc(this, style, store)
                row.isSelected = on
            }
            fun show(id: Int, on: Boolean) { p.findViewById<View>(id).visibility = if (on) View.VISIBLE else View.GONE }
            show(R.id.walk_options, chosen == com.walkalarm.app.core.AlarmStyle.WALK)
            show(R.id.sums_options, chosen == com.walkalarm.app.core.AlarmStyle.SUMS)
            show(R.id.gentle_options, chosen == com.walkalarm.app.core.AlarmStyle.GENTLE)
            if (chosen != com.walkalarm.app.core.AlarmStyle.GENTLE) stopPreview()
            GentleVolume.bind(this, p.findViewById(R.id.gentle_volume), chosen == com.walkalarm.app.core.AlarmStyle.GENTLE)
            for (i in 0 until walkChips.childCount) walkChips.getChildAt(i).isSelected =
                com.walkalarm.app.core.AlarmStyle.WALK_CHOICES[i] == store.walkMetres
            for (i in 0 until sumsChips.childCount) sumsChips.getChildAt(i).isSelected = (i == 1) == store.sumsHard
            for (i in 0 until snoozeChips.childCount) snoozeChips.getChildAt(i).isSelected =
                com.walkalarm.app.core.AlarmStyle.SNOOZE_CHOICES[i] == store.snoozeMinutes
            for ((i, sound) in sounds.withIndex()) {
                val row = soundList.getChildAt(i * 2) // rows and dividers alternate
                val on = sound == store.gentleSound
                row.findViewById<View>(R.id.sound_radio).isSelected = on
                row.findViewById<android.widget.ImageView>(R.id.sound_play).setImageResource(
                    if (previewing == sound) R.drawable.ic_stop else R.drawable.ic_play,
                )
                row.findViewById<View>(R.id.sound_play).isSelected = previewing == sound
            }
        }
        previewChanged = { render() }
        settingsRefresh = { render() }

        for ((style, id) in rows) {
            p.findViewById<View>(id).setOnClickListener {
                it.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                store.style = style
                store.styleChosen = true
                render()
            }
        }
        fun chips(box: LinearLayout, labels: List<String>, pick: (Int) -> Unit) {
            val d = resources.displayMetrics.density
            for ((i, label) in labels.withIndex()) {
                val chip = TextView(this, null, 0, R.style.NovaChip).apply {
                    text = label
                    setOnClickListener { pick(i); render() }
                }
                box.addView(chip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, (44 * d).toInt()).apply {
                    if (i > 0) marginStart = (8 * d).toInt()
                })
            }
        }
        val walk = com.walkalarm.app.core.AlarmStyle.WALK_CHOICES
        val snooze = com.walkalarm.app.core.AlarmStyle.SNOOZE_CHOICES
        chips(walkChips, walk.map { getString(R.string.metres_chip, it) }) { store.walkMetres = walk[it] }
        chips(sumsChips, listOf(getString(R.string.sums_normal), getString(R.string.sums_difficult))) { store.sumsHard = it == 1 }
        chips(snoozeChips, snooze.map { getString(R.string.minutes_chip, it) }) { store.snoozeMinutes = snooze[it] }

        for ((i, sound) in sounds.withIndex()) {
            if (i > 0) layoutInflater.inflate(R.layout.row_divider, soundList, true)
            val row = layoutInflater.inflate(R.layout.row_sound, soundList, false)
            row.findViewById<TextView>(R.id.sound_name).setText(Styles.soundName(sound))
            row.contentDescription = getString(R.string.cd_sound, getString(Styles.soundName(sound)))
            row.setOnClickListener {
                it.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                store.gentleSound = sound
                if (previewing == sound) stopPreview() else playPreview(sound)
                render()
            }
            soundList.addView(row)
        }

        p.findViewById<View>(R.id.settings_setup).setOnClickListener { startActivity(SetupActivity.review(this)) }
        p.findViewById<TextView>(R.id.settings_about_sub).text = getString(R.string.settings_about_sub, versionName())
        p.findViewById<View>(R.id.settings_about).setOnClickListener { openAbout() }
        render()
    }

    // ---------------------------------------------------------------- Gentle sound preview

    private var preview: android.media.MediaPlayer? = null
    private var previewing: com.walkalarm.app.core.GentleSound? = null
    private var previewChanged: (() -> Unit)? = null
    /** Re-renders Settings while it's open. */
    private var settingsRefresh: (() -> Unit)? = null

    /** Plays one pass of a Gentle sound at the alarm volume, rising as the real alarm does. */
    private fun playPreview(sound: com.walkalarm.app.core.GentleSound) {
        stopPreview()
        val mp = android.media.MediaPlayer()
        try {
            mp.setAudioAttributes(
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_ALARM)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            resources.openRawResourceFd(Styles.soundRaw(sound)).use { fd ->
                mp.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
            }
            mp.prepare()
            mp.setVolume(0.35f, 0.35f)
            mp.setOnCompletionListener { stopPreview() }
            mp.start()
            preview = mp
            previewing = sound
            // A gentle swell over the preview, like the fade in the morning.
            val start = android.os.SystemClock.uptimeMillis()
            val h = android.os.Handler(mainLooper)
            h.post(object : Runnable {
                override fun run() {
                    if (preview !== mp) return
                    val t = ((android.os.SystemClock.uptimeMillis() - start) / 3000f).coerceAtMost(1f)
                    val v = 0.35f + 0.5f * t
                    mp.setVolume(v, v)
                    if (t < 1f) h.postDelayed(this, 100)
                }
            })
        } catch (e: Exception) {
            android.util.Log.w("WalkAlarm", "Preview failed", e)
            mp.release()
        }
    }

    private fun stopPreview() {
        val mp = preview ?: return
        preview = null
        previewing = null
        runCatching { mp.stop() }
        mp.release()
        previewChanged?.invoke()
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
