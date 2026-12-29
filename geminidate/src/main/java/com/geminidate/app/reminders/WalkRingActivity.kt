package com.geminidate.app.reminders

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
import com.geminidate.app.R
import com.geminidate.app.core.ReminderLogic
import com.walkalarm.app.ui.DotMatrixView
import com.walkalarm.app.ui.DotProgressView
import java.util.Locale
import com.walkalarm.shared.R as SharedR

/**
 * Shown over the lock screen while a walk reminder rings. Like Walk Clock's
 * alarm: walking is the only way to stop it, Back does nothing and the
 * volume keys only make it louder.
 */
class WalkRingActivity : Activity() {

    private lateinit var status: DotMatrixView
    private lateinit var metres: DotMatrixView
    private lateinit var metresLabel: TextView
    private lateinit var title: TextView
    private lateinit var progress: DotProgressView
    private val handler = Handler(Looper.getMainLooper())
    private var finishing = false
    private var backCallback: Any? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_walk_ring)

        status = findViewById(R.id.walk_status)
        metres = findViewById(R.id.walk_metres)
        metresLabel = findViewById(R.id.walk_metres_label)
        title = findViewById(R.id.walk_title)
        progress = findViewById(R.id.walk_progress)
        findViewById<DotMatrixView>(R.id.heading).text = getString(R.string.dm_walk)
        status.text = getString(R.string.dm_walk_still)
        progress.dots = ReminderLogic.WALK_METRES.toInt() / 2 // one dot per 2 m

        if (Build.VERSION.SDK_INT >= 33) {
            val cb = OnBackInvokedCallback { /* Back does nothing while ringing. */ }
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_OVERLAY, cb)
            backCallback = cb
        }
    }

    override fun onStart() {
        super.onStart()
        WalkRingService.listener = { render(it) }
        val s = WalkRingService.instance?.lastState
        when {
            s != null -> render(s)
            WalkRingService.instance != null -> {}
            else -> finish() // a stale notification with nothing ringing
        }
    }

    override fun onStop() {
        WalkRingService.listener = null
        super.onStop()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        if (Build.VERSION.SDK_INT >= 33) {
            (backCallback as? OnBackInvokedCallback)?.let { onBackInvokedDispatcher.unregisterOnBackInvokedCallback(it) }
        }
        super.onDestroy()
    }

    private fun render(s: WalkRingService.State) {
        title.text = s.title
        progress.progress = s.progress
        if (s.done) {
            status.text = getString(R.string.dm_walk_done)
            status.litColor = getColor(SharedR.color.red)
            metres.text = String.format(Locale.US, "%.0f", ReminderLogic.WALK_METRES)
            metresLabel.setText(R.string.walk_metres_walked)
            if (!finishing) {
                finishing = true
                handler.postDelayed({ finish() }, 3_000)
            }
            return
        }
        status.text = getString(if (s.walking) R.string.dm_walk_walking else R.string.dm_walk_still)
        metres.text = if (s.metresLeft >= 10) String.format(Locale.US, "%.0f", kotlin.math.ceil(s.metresLeft))
        else String.format(Locale.US, "%.1f", s.metresLeft)
        metres.contentDescription = getString(R.string.cd_walk_metres_left, s.metresLeft)
        metresLabel.setText(R.string.walk_metres_left)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE -> {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                    WalkRingService.instance?.boostFromButton()
                }
                return true
            }
            KeyEvent.KEYCODE_BACK -> if (!finishing) return true
        }
        return super.dispatchKeyEvent(event)
    }

    @Deprecated("Back does nothing while ringing")
    @Suppress("MissingSuperCall")
    override fun onBackPressed() {
        if (finishing) finish()
    }
}
