package com.walkalarm.app.tabs

import com.walkalarm.shared.R as SharedR
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.walkalarm.app.MainActivity
import com.walkalarm.app.R
import com.walkalarm.app.core.Stopwatch
import com.walkalarm.app.core.TimeText
import com.walkalarm.app.ui.DotMatrixView
import java.util.Locale

/** Saves the stopwatch on the elapsedRealtime clock; cleared when the phone restarts. */
class StopwatchStore(context: Context) {
    private val prefs = context.createDeviceProtectedStorageContext()
        .getSharedPreferences("stopwatch", Context.MODE_PRIVATE)

    fun load() = Stopwatch(
        startedAt = prefs.getLong("started", -1).takeIf { it >= 0 },
        accumulated = prefs.getLong("acc", 0),
        laps = prefs.getString("laps", "")!!.split(',').mapNotNull { it.toLongOrNull() },
    )

    fun save(sw: Stopwatch) {
        prefs.edit()
            .putLong("started", sw.startedAt ?: -1)
            .putLong("acc", sw.accumulated)
            .putString("laps", sw.laps.joinToString(","))
            .apply()
    }

    fun clear() = prefs.edit().clear().apply()
}

class StopwatchTab(private val a: MainActivity, parent: ViewGroup) : Tab {

    override val view: View = LayoutInflater.from(a).inflate(R.layout.tab_stopwatch, parent, false)

    private val store = StopwatchStore(a)
    private var sw = store.load()
    private val display: DotMatrixView = view.findViewById(R.id.sw_display)
    private val lapView: DotMatrixView = view.findViewById(R.id.sw_lap)
    private val left: Button = view.findViewById(R.id.sw_left)
    private val right: Button = view.findViewById(R.id.sw_right)
    private val laps: LinearLayout = view.findViewById(R.id.sw_laps)

    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            renderTime()
            if (sw.isRunning) handler.postDelayed(this, 33)
        }
    }

    init {
        view.findViewById<DotMatrixView>(R.id.heading).text = a.getString(R.string.tab_stopwatch)
        right.setOnClickListener {
            val now = SystemClock.elapsedRealtime()
            if (sw.isRunning) sw.pause(now) else sw.start(now)
            changed()
        }
        left.setOnClickListener {
            if (sw.isRunning) sw.lap(SystemClock.elapsedRealtime()) else sw.reset()
            changed()
        }
    }

    override fun onShow() {
        sw = store.load()
        changed()
    }

    override fun onHide() {
        handler.removeCallbacks(ticker)
    }

    private fun changed() {
        store.save(sw)
        right.setText(
            when {
                sw.isRunning -> R.string.pause
                sw.isReset -> R.string.start
                else -> R.string.resume
            },
        )
        left.setText(if (sw.isRunning || sw.isReset) R.string.lap else R.string.reset)
        left.isEnabled = !sw.isReset
        left.alpha = if (sw.isReset) 0.35f else 1f
        renderLaps()
        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    private fun renderTime() {
        val now = SystemClock.elapsedRealtime()
        display.text = TimeText.stopwatch(sw.elapsed(now))
        display.litColor = a.getColor(if (!sw.isRunning && !sw.isReset) SharedR.color.grey else SharedR.color.white)
        if (sw.laps.isNotEmpty()) {
            lapView.visibility = View.VISIBLE
            lapView.text = "LAP ${sw.laps.size + 1}  ${TimeText.stopwatch(sw.currentLap(now))}"
        } else {
            lapView.visibility = View.INVISIBLE
        }
    }

    private fun renderLaps() {
        laps.removeAllViews()
        val inflater = LayoutInflater.from(a)
        val durations = sw.lapDurations
        val totals = sw.laps
        // Newest first; mark the fastest and slowest when there are 3 or more.
        val fastest = if (durations.size >= 3) durations.indexOf(durations.min()) else -1
        val slowest = if (durations.size >= 3) durations.indexOf(durations.max()) else -1
        for (i in durations.indices.reversed()) {
            val row = inflater.inflate(R.layout.row_lap, laps, false)
            row.findViewById<TextView>(R.id.lap_no).text = String.format(Locale.US, "LAP %02d", i + 1)
            val time = row.findViewById<TextView>(R.id.lap_time)
            time.text = TimeText.stopwatch(durations[i])
            if (i == fastest) time.setTextColor(a.getColor(SharedR.color.white))
            if (i == slowest) time.setTextColor(a.getColor(SharedR.color.red))
            row.findViewById<TextView>(R.id.lap_total).text = TimeText.stopwatch(totals[i])
            laps.addView(row)
        }
    }
}
