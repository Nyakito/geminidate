package com.walkalarm.app.timer

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowManager
import com.walkalarm.app.R
import com.walkalarm.app.core.TimeText
import com.walkalarm.app.ui.DotMatrixView

/** "TIME'S UP" over the lock screen, counting up since zero, with a Stop button. */
class TimerRingActivity : Activity() {

    private lateinit var overdue: DotMatrixView
    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            if (TimerService.instance == null) {
                finish()
                return
            }
            val fired = TimerStore(this@TimerRingActivity).firedAt
            overdue.text = TimeText.overdue(if (fired > 0) System.currentTimeMillis() - fired else 0)
            handler.postDelayed(this, 250)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_timer_ring)
        findViewById<DotMatrixView>(R.id.heading).text = getString(R.string.tab_timer)
        overdue = findViewById(R.id.tr_overdue)
        findViewById<View>(R.id.tr_stop).setOnClickListener {
            TimerService.stop(this)
            finish()
        }
    }

    override fun onStart() {
        super.onStart()
        handler.post(ticker)
    }

    override fun onStop() {
        handler.removeCallbacks(ticker)
        super.onStop()
    }
}
