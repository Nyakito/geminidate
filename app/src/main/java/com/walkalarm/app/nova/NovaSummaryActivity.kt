package com.walkalarm.app.nova

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.format.DateFormat
import android.view.View
import android.widget.TextView
import com.walkalarm.app.R
import com.walkalarm.app.core.NovaSession
import com.walkalarm.app.ui.DotMatrixView
import java.util.Date

/** Shown when NovaMode is turned off: how long it was on, focused time and breaks. */
class NovaSummaryActivity : Activity() {

    companion object {
        private const val EXTRA_END = "end"

        fun intent(c: Context, s: NovaControl.Summary): Intent =
            Intent(c, NovaSummaryActivity::class.java)
                .putExtra("total", s.totalOnMs)
                .putExtra("worked", s.workedMs)
                .putExtra("breaks", s.breaks)
                .putExtra("break_ms", s.breakMs)
                .putExtra("begun", s.begunWall)
                .putExtra("ended", s.endedWall)
                .putExtra("name", s.name)

        /** From the notification's End: ends the session here, then shows it. */
        fun endIntent(c: Context): Intent = Intent(c, NovaSummaryActivity::class.java).putExtra(EXTRA_END, true)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val summary = if (intent.getBooleanExtra(EXTRA_END, false) && savedInstanceState == null) {
            NovaControl.end(this) ?: run { finish(); return }
        } else {
            NovaControl.Summary(
                totalOnMs = intent.getLongExtra("total", 0),
                workedMs = intent.getLongExtra("worked", 0),
                breaks = intent.getIntExtra("breaks", 0),
                breakMs = intent.getLongExtra("break_ms", 0),
                begunWall = intent.getLongExtra("begun", 0),
                endedWall = intent.getLongExtra("ended", 0),
                name = intent.getStringExtra("name") ?: "",
            )
        }
        setContentView(R.layout.activity_nova_summary)

        findViewById<DotMatrixView>(R.id.heading).text = getString(R.string.nova_summary_heading)
        if (summary.name.isNotEmpty()) {
            findViewById<TextView>(R.id.summary_total_label).text = getString(R.string.nova_summary_total_named, summary.name)
        }
        val total = findViewById<DotMatrixView>(R.id.summary_total)
        total.text = NovaSession.text(summary.totalOnMs, false)
        findViewById<DotMatrixView>(R.id.summary_focused).text = NovaSession.text(summary.workedMs, false)
        findViewById<DotMatrixView>(R.id.summary_breaks).text = NovaSession.text(summary.breakMs, false)
        findViewById<TextView>(R.id.summary_breaks_label).text =
            resources.getQuantityString(R.plurals.nova_summary_breaks, summary.breaks, summary.breaks)

        val fmt = DateFormat.getTimeFormat(this)
        if (summary.begunWall > 0) {
            findViewById<TextView>(R.id.summary_span).text =
                getString(R.string.nova_summary_span, fmt.format(Date(summary.begunWall)), fmt.format(Date(summary.endedWall)))
        }
        // Share of the time spent focused, as a row of dots.
        findViewById<com.walkalarm.app.ui.DotProgressView>(R.id.summary_ratio).apply {
            dots = 24
            progress = if (summary.totalOnMs > 0) summary.workedMs.toDouble() / summary.totalOnMs else 0.0
        }

        // Numbers count up into place: a short, calm reveal.
        val content = findViewById<View>(R.id.summary_content)
        content.alpha = 0f
        content.translationY = 24 * resources.displayMetrics.density
        content.animate().alpha(1f).translationY(0f).setDuration(260)
            .setInterpolator(android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f)).start()

        findViewById<View>(R.id.summary_done).setOnClickListener { finish() }
    }
}
