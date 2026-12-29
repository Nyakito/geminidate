package com.walkalarm.app

import com.walkalarm.shared.R as SharedR
import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.TextView
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import com.walkalarm.app.link.GeminiDateLink
import com.walkalarm.app.ui.DotMatrixView
import com.walkalarm.app.ui.DotProgressView
import java.util.Locale

/**
 * Shown over the lock screen while ringing. No snooze, no stop, and Back does nothing.
 * Volume keys only make it louder.
 */
class RingActivity : Activity() {

    private lateinit var status: DotMatrixView
    private lateinit var metres: DotMatrixView
    private lateinit var metresLabel: TextView
    private lateinit var progress: DotProgressView
    private val handler = Handler(Looper.getMainLooper())
    private var finishing = false
    private var backCallback: Any? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_ring)

        status = findViewById(R.id.status)
        metres = findViewById(R.id.metres)
        metresLabel = findViewById(R.id.metres_label)
        progress = findViewById(R.id.progress)
        findViewById<DotMatrixView>(R.id.heading).text = getString(R.string.tab_alarm)
        status.text = getString(R.string.dm_ring_still)
        progress.dots = 25 // one dot per 2 m

        if (Build.VERSION.SDK_INT >= 33) {
            val cb = OnBackInvokedCallback { /* Back does nothing while ringing. */ }
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_OVERLAY, cb)
            backCallback = cb
        }
    }

    override fun onStart() {
        super.onStart()
        AlarmService.listener = { render(it) }
        val s = AlarmService.instance?.lastState
        when {
            s != null -> render(s)
            AlarmService.isRinging() -> {}
            // Nothing ringing: a stale notification, or the screen came back on after the walk.
            else -> close()
        }
    }

    override fun onStop() {
        AlarmService.listener = null
        super.onStop()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        if (Build.VERSION.SDK_INT >= 33) {
            (backCallback as? OnBackInvokedCallback)?.let { onBackInvokedDispatcher.unregisterOnBackInvokedCallback(it) }
        }
        super.onDestroy()
    }

    private fun render(s: AlarmService.State) {
        val title = findViewById<TextView>(R.id.reminder_title)
        if (s.reminderTitle != null) {
            findViewById<DotMatrixView>(R.id.heading).text = getString(R.string.dm_reminder)
            title.text = s.reminderTitle
            title.visibility = android.view.View.VISIBLE
        } else {
            findViewById<DotMatrixView>(R.id.heading).text = getString(R.string.tab_alarm)
            title.visibility = android.view.View.GONE
        }
        // 2 m a dot for the wake alarm (25 dots), the same spacing for a shorter walk.
        progress.dots = (s.targetMetres / 2).toInt().coerceAtLeast(1)
        progress.progress = s.progress
        if (s.done) {
            status.text = getString(if (s.reminderTitle != null) R.string.dm_ring_done_reminder else R.string.dm_ring_done)
            status.litColor = getColor(SharedR.color.red)
            metres.text = String.format(Locale.US, "%.0f", s.targetMetres)
            metresLabel.setText(R.string.metres_walked)
            if (!finishing) {
                finishing = true
                handler.postDelayed({ close() }, 4_000)
            }
            return
        }
        status.text = getString(if (s.walking) R.string.dm_ring_walking else R.string.dm_ring_still)
        // Whole metres while far away, one decimal for the last 10 m.
        metres.text = if (s.metresLeft >= 10) String.format(Locale.US, "%.0f", kotlin.math.ceil(s.metresLeft))
        else String.format(Locale.US, "%.1f", s.metresLeft)
        metres.contentDescription = getString(R.string.cd_metres_left, s.metresLeft)
        metresLabel.setText(R.string.metres_left)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP,
            KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_VOLUME_MUTE,
            -> {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                    AlarmService.instance?.boostFromButton()
                }
                return true // consume both press and release
            }
            KeyEvent.KEYCODE_BACK -> if (!finishing) return true
        }
        return super.dispatchKeyEvent(event)
    }

    @Deprecated("Back does nothing while ringing")
    @Suppress("MissingSuperCall")
    override fun onBackPressed() {
        if (finishing) close()
    }

    /**
     * Leaves the ringing screen. Right after the wake alarm is walked off, it
     * opens GeminiDate's morning brief on the way out (once per alarm).
     */
    private fun close() {
        val store = AlarmStore(this)
        val doneAt = store.walkDoneAt
        if (doneAt > 0) {
            store.walkDoneAt = 0
            val age = System.currentTimeMillis() - doneAt
            if (age in 0..BRIEF_WINDOW_MS) GeminiDateLink.openBrief(this)
        }
        finish()
    }

    private companion object {
        /** How long after the walk the brief is still worth opening. */
        const val BRIEF_WINDOW_MS = 5 * 60_000L
    }
}
