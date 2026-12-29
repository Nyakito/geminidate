package com.walkalarm.app.tabs

import com.walkalarm.shared.R as SharedR
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.walkalarm.app.core.RecentTimers
import com.walkalarm.app.MainActivity
import com.walkalarm.app.R
import com.walkalarm.app.core.CountdownTimer
import com.walkalarm.app.core.KeypadEntry
import com.walkalarm.app.core.TimeText
import com.walkalarm.app.timer.TimerControl
import com.walkalarm.app.timer.TimerStore
import com.walkalarm.app.ui.DotMatrixView
import com.walkalarm.app.ui.DotProgressView
import com.walkalarm.app.ui.KeypadView
import com.walkalarm.app.nova.NovaActivity
import com.walkalarm.app.nova.NovaStore
import com.walkalarm.app.nova.NovaControl
import android.widget.TextView

/** Keypad to set the time; then time left, dotted progress, Pause and Cancel. */
class TimerTab(private val a: MainActivity, parent: ViewGroup) : Tab {

    override val view: View = LayoutInflater.from(a).inflate(R.layout.tab_timer, parent, false)

    private val store = TimerStore(a)
    private val display: DotMatrixView = view.findViewById(R.id.timer_display)
    private val units: View = view.findViewById(R.id.timer_units)
    private val progress: DotProgressView = view.findViewById(R.id.timer_progress)
    private val keypad: KeypadView = view.findViewById(R.id.timer_keypad)
    private val startBtn: Button = view.findViewById(R.id.timer_start)
    private val runningButtons: View = view.findViewById(R.id.timer_running_buttons)
    private val pauseBtn: Button = view.findViewById(R.id.timer_pause)
    private val recentRow: LinearLayout = view.findViewById(R.id.timer_recent)
    private val nova = NovaStore(a)
    private val novaRow: View = view.findViewById(R.id.timer_nova_row)
    private val novaToggle: TextView = view.findViewById(R.id.timer_nova)
    private val novaUp: TextView = view.findViewById(R.id.timer_nova_up)
    private val novaDown: TextView = view.findViewById(R.id.timer_nova_down)
    private val unitsText: TextView = view.findViewById(R.id.timer_units)
    private val novaOverlay: View = view.findViewById(R.id.timer_nova_overlay)
    private var shownRecent: List<Long>? = null

    private val entry = KeypadEntry(6)
    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            render()
            handler.postDelayed(this, 100)
        }
    }

    init {
        view.findViewById<DotMatrixView>(R.id.heading).text = a.getString(R.string.tab_timer)
        progress.dots = 24
        keypad.onKey = { k ->
            if (k == "CLEAR") entry.clear() else entry.press(k)
            render()
        }
        novaToggle.setOnClickListener {
            // Turning Nova off while a session runs ends it and shows the summary.
            if (nova.enabled && NovaControl.isOn(a)) NovaControl.endAndShowSummary(a)
            nova.enabled = !nova.enabled
            if (nova.enabled) com.walkalarm.app.nova.NovaTile.offerToAdd(a)
            it.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
            render()
        }
        novaOverlay.setOnClickListener {
            try {
                a.startActivity(
                    android.content.Intent(
                        android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        android.net.Uri.parse("package:${a.packageName}"),
                    )
                )
            } catch (e: android.content.ActivityNotFoundException) {
                a.startActivity(
                    android.content.Intent(
                        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.parse("package:${a.packageName}"),
                    )
                )
            }
        }
        novaUp.setOnClickListener { nova.countDown = false; render() }
        novaDown.setOnClickListener { nova.countDown = true; render() }
        startBtn.setOnClickListener {
            if (nova.enabled) {
                // NovaMode: an empty keypad counts up from 0; a typed time counts up or down from it.
                if (NovaControl.isOn(a) && entry.isEmpty) {
                    NovaActivity.open(a)
                } else {
                    // Name it and set the break length first.
                    openNovaSetup(KeypadEntry.timerMillis(entry), nova.countDown)
                }
                return@setOnClickListener
            }
            val ms = KeypadEntry.timerMillis(entry)
            if (ms <= 0) return@setOnClickListener
            TimerControl.start(a, ms)
            entry.clear()
            render()
        }
        pauseBtn.setOnClickListener {
            when (store.load().state) {
                CountdownTimer.State.RUNNING -> TimerControl.pause(a)
                CountdownTimer.State.PAUSED -> TimerControl.resume(a)
                CountdownTimer.State.IDLE -> {}
            }
            render()
        }
        view.findViewById<View>(R.id.timer_cancel).setOnClickListener {
            TimerControl.cancel(a)
            render()
        }
    }

    override fun onShow() {
        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    override fun onHide() {
        handler.removeCallbacks(ticker)
    }

    private fun render() {
        val t = store.load()
        val now = System.currentTimeMillis()
        val idle = t.state == CountdownTimer.State.IDLE
        keypad.visibility = if (idle) View.VISIBLE else View.GONE
        startBtn.visibility = if (idle) View.VISIBLE else View.GONE
        units.visibility = if (idle) View.VISIBLE else View.INVISIBLE
        runningButtons.visibility = if (idle) View.GONE else View.VISIBLE
        progress.visibility = if (idle) View.GONE else View.VISIBLE

        val novaOn = idle && nova.enabled
        renderRecent(idle && !novaOn)
        novaRow.visibility = if (idle) View.VISIBLE else View.GONE
        novaToggle.isSelected = novaOn
        novaOverlay.visibility =
            if (novaOn && !android.provider.Settings.canDrawOverlays(a)) View.VISIBLE else View.GONE
        val showDirection = novaOn && !entry.isEmpty
        novaUp.visibility = if (showDirection) View.VISIBLE else View.GONE
        novaDown.visibility = if (showDirection) View.VISIBLE else View.GONE
        novaUp.isSelected = !nova.countDown
        novaDown.isSelected = nova.countDown

        if (idle) {
            display.text = TimeText.entryHms(entry.padded)
            display.litColor = a.getColor(if (entry.isEmpty) SharedR.color.grey else SharedR.color.white)
            if (novaOn) {
                val resumable = entry.isEmpty && nova.load() != null
                unitsText.setText(
                    when {
                        entry.isEmpty -> R.string.nova_units_zero
                        nova.countDown -> R.string.nova_units_down
                        else -> R.string.nova_units_up
                    }
                )
                startBtn.setText(if (resumable) R.string.nova_resume_session else R.string.nova_start)
                // Nova can always start: from 0 when nothing is typed.
                startBtn.isEnabled = true
                startBtn.alpha = 1f
            } else {
                unitsText.setText(R.string.timer_units)
                startBtn.setText(R.string.timer_start)
                startBtn.isEnabled = !entry.isEmpty
                startBtn.alpha = if (entry.isEmpty) 0.35f else 1f
            }
        } else {
            display.text = TimeText.countdown(t.remaining(now))
            val paused = t.state == CountdownTimer.State.PAUSED
            // Paused: blink the time.
            display.litColor = a.getColor(if (paused && (now / 600) % 2 == 0L) SharedR.color.grey else SharedR.color.white)
            progress.progress = t.progress(now)
            pauseBtn.setText(if (paused) R.string.resume else R.string.pause)
        }
    }

    /** Chips for recent timers; rebuilt only when the list changes. */
    private fun renderRecent(idle: Boolean) {
        val recent = store.recent
        recentRow.visibility = if (idle && recent.isNotEmpty()) View.VISIBLE else View.GONE
        if (recent == shownRecent) return
        shownRecent = recent
        recentRow.removeAllViews()
        val d = a.resources.displayMetrics.density
        for ((i, ms) in recent.withIndex()) {
            val text = TimeText.countdown(ms)
            val chip = FrameLayout(a).apply {
                setBackgroundResource(SharedR.drawable.pill)
                isClickable = true
                isFocusable = true
                contentDescription = a.getString(R.string.cd_recent_timer, text)
                setOnClickListener {
                    TimerControl.start(a, ms)
                    entry.clear()
                    render()
                }
                setOnLongClickListener {
                    store.recent = RecentTimers.remove(store.recent, ms)
                    render()
                    true
                }
            }
            val label = DotMatrixView(a).apply {
                this.text = text
                showDim = false
                setPadding((10 * d).toInt(), 0, (10 * d).toInt(), 0)
            }
            chip.addView(label, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, (11 * d).toInt(), android.view.Gravity.CENTER))
            recentRow.addView(chip, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                if (i > 0) marginStart = (6 * d).toInt()
            })
        }
        // Keep chips a sensible width when there are only one or two.
        for (k in recent.size until RecentTimers.MAX) {
            recentRow.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f).apply { marginStart = (6 * d).toInt() })
        }
    }

    /**
     * The Control Centre tile, or a GeminiDate task: NovaMode on, then its setup
     * (counting up from 0), with [name] filled in if given. Back to the counter
     * if a session is already running. [taskId] links the session to that
     * GeminiDate task, which gets its focused time when it ends.
     */
    fun openNovaFromTile(name: String? = null, taskId: Long = -1) {
        if (NovaControl.isOn(a)) { NovaActivity.open(a); return }
        nova.enabled = true
        entry.clear()
        render()
        openNovaSetup(0, false, name, taskId)
    }

    /** NovaMode's setup: what it's for ("Training") and how long a break lasts. */
    private fun openNovaSetup(startMs: Long, countDown: Boolean, presetName: String? = null, taskId: Long = -1) {
        val p = a.overlay.show(R.layout.panel_nova_start)
        val d = a.resources.displayMetrics.density
        p.findViewById<com.walkalarm.app.ui.DotMatrixView>(R.id.heading).text = a.getString(R.string.nova_heading)
        val name = p.findViewById<android.widget.EditText>(R.id.nova_name)
        if (!presetName.isNullOrBlank()) { name.setText(presetName); name.setSelection(presetName.length) }
        val hint = p.findViewById<TextView>(R.id.nova_break_hint)

        fun chip(row: android.widget.LinearLayout, text: String, onTap: () -> Unit): TextView {
            val tv = TextView(a, null, 0, R.style.NovaChip).apply {
                this.text = text
                setOnClickListener {
                    it.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                    onTap()
                }
            }
            row.addView(tv, android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, (36 * d).toInt(),
            ).apply { marginEnd = (8 * d).toInt() })
            return tv
        }

        // Names used before, or a few to start with.
        val names = nova.recentNames.ifEmpty { a.resources.getStringArray(R.array.nova_name_ideas).toList() }
        val nameRow = p.findViewById<android.widget.LinearLayout>(R.id.nova_name_chips)
        for (n in names) chip(nameRow, n) { name.setText(n); name.setSelection(n.length) }

        val lengths = listOf(5L, 10L, 15L, 30L, 0L).map { it * 60_000 }
        var breakMs = nova.lastBreakMs.takeIf { it in lengths } ?: 5 * 60_000L
        val breakRow = p.findViewById<android.widget.LinearLayout>(R.id.nova_break_chips)
        val breakChips = lengths.associateWith { ms ->
            chip(breakRow, if (ms == 0L) a.getString(R.string.nova_break_untimed) else a.getString(R.string.nova_break_minutes, ms / 60_000)) {}
        }
        fun renderBreak() {
            breakChips.forEach { (ms, c) -> c.isSelected = ms == breakMs }
            hint.text = if (breakMs == 0L) a.getString(R.string.nova_break_hint_untimed)
            else a.getString(R.string.nova_break_hint, breakMs / 60_000)
        }
        breakChips.forEach { (ms, c) -> c.setOnClickListener { it.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY); breakMs = ms; renderBreak() } }
        renderBreak()

        fun go() {
            a.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                .hideSoftInputFromWindow(name.windowToken, 0)
            a.overlay.hide()
            NovaControl.start(a, startMs, countDown, name.text.toString(), breakMs, taskId)
            entry.clear()
            NovaActivity.open(a)
            render()
        }
        name.setOnEditorActionListener { _, _, _ -> go(); true }
        p.findViewById<View>(R.id.nova_go).setOnClickListener { go() }
        p.findViewById<View>(R.id.nova_cancel).setOnClickListener {
            a.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                .hideSoftInputFromWindow(name.windowToken, 0)
            a.overlay.hide()
        }
    }
}
