package com.walkalarm.app.tabs

import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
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
        startBtn.setOnClickListener {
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

        if (idle) {
            display.text = TimeText.entryHms(entry.padded)
            display.litColor = a.getColor(if (entry.isEmpty) R.color.grey else R.color.white)
            startBtn.isEnabled = !entry.isEmpty
            startBtn.alpha = if (entry.isEmpty) 0.35f else 1f
        } else {
            display.text = TimeText.countdown(t.remaining(now))
            val paused = t.state == CountdownTimer.State.PAUSED
            // Paused: blink the time.
            display.litColor = a.getColor(if (paused && (now / 600) % 2 == 0L) R.color.grey else R.color.white)
            progress.progress = t.progress(now)
            pauseBtn.setText(if (paused) R.string.resume else R.string.pause)
        }
    }
}
