package com.walkalarm.app.nova

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import com.walkalarm.app.R
import com.walkalarm.app.core.NovaSession
import com.walkalarm.app.ui.DotMatrixView
import com.walkalarm.app.ui.DotProgressView
import com.walkalarm.shared.R as SharedR

/**
 * NovaMode's big screen: a full-screen landscape counter that keeps the screen
 * on. Tap the time (or Break) for a break. Back just leaves: NovaMode keeps
 * counting in the background (see NovaService) until End.
 */
class NovaActivity : Activity() {

    companion object {
        /** Opens the screen for the session in progress. */
        fun open(c: Context) {
            c.startActivity(Intent(c, NovaActivity::class.java))
        }
    }

    private lateinit var store: NovaStore
    private lateinit var time: DotMatrixView
    private lateinit var status: TextView
    private lateinit var breaks: TextView
    private lateinit var progress: DotProgressView
    private lateinit var breakBtn: Button

    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            render()
            handler.postDelayed(this, 200)
        }
    }
    private var backCallback: Any? = null
    private var wasOnBreak: Boolean? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_nova)
        hideSystemBars()
        store = NovaStore(this)

        time = findViewById(R.id.nova_time)
        status = findViewById(R.id.nova_status)
        breaks = findViewById(R.id.nova_breaks)
        progress = findViewById(R.id.nova_progress)
        breakBtn = findViewById(R.id.nova_break)
        findViewById<DotMatrixView>(R.id.nova_heading).text = getString(R.string.nova_heading)
        progress.dots = 40

        findViewById<View>(R.id.nova_tap).setOnClickListener { toggleBreak(it) }
        breakBtn.setOnClickListener { toggleBreak(it) }
        findViewById<View>(R.id.nova_end).setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            NovaControl.endAndShowSummary(this)
            finish()
        }

        if (Build.VERSION.SDK_INT >= 33) {
            val cb = OnBackInvokedCallback { finish() }
            backCallback = cb
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb)
        }
    }

    override fun onResume() {
        super.onResume()
        if (store.load() == null) { finish(); return }
        // Make sure the service (notification, screen kept on) is running.
        NovaService.refresh(this)
        hideSystemBars()
        handler.post(ticker)
    }

    override fun onPause() {
        handler.removeCallbacks(ticker)
        super.onPause()
    }

    override fun onDestroy() {
        if (Build.VERSION.SDK_INT >= 33) {
            (backCallback as? OnBackInvokedCallback)?.let { onBackInvokedDispatcher.unregisterOnBackInvokedCallback(it) }
        }
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun toggleBreak(v: View) {
        NovaControl.toggleBreak(this)
        v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        render()
    }

    private fun render() {
        val session = store.load() ?: run { finish(); return }
        val now = SystemClock.elapsedRealtime()
        val value = session.valueMs(now)
        val over = session.isOvertime(now)

        // A soft dip in brightness marks the switch between counting and a break.
        if (wasOnBreak != null && wasOnBreak != session.onBreak) {
            time.animate().cancel()
            time.alpha = 0.35f
            time.animate().alpha(1f).setDuration(240).start()
        }
        wasOnBreak = session.onBreak

        // A timed break shows its own countdown on the big digits, red once it's over.
        val breakLeft = session.breakLeftMs(now)
        val breakOver = session.isBreakOver(now)
        time.text = if (breakLeft != null) NovaSession.text(breakLeft, true) else NovaSession.text(value, session.countDown)
        time.litColor = getColor(
            when {
                breakOver -> SharedR.color.red
                session.onBreak -> SharedR.color.grey
                over -> SharedR.color.red
                else -> SharedR.color.white
            }
        )
        progress.visibility = if (session.countDown) View.VISIBLE else View.INVISIBLE
        progress.progress = session.progress(now)

        val what = when {
            breakOver && session.name.isNotEmpty() -> getString(R.string.nova_break_over_back_to, session.name)
            breakOver -> getString(R.string.nova_break_over)
            breakLeft != null -> getString(R.string.nova_break_left, NovaSession.text(value, session.countDown))
            session.onBreak -> getString(R.string.nova_on_break, NovaSession.text(session.breakMs(now), false))
            over -> getString(R.string.nova_overtime)
            session.countDown -> getString(R.string.nova_counting_down, NovaSession.text(session.startMs, true))
            session.startMs > 0 -> getString(R.string.nova_counting_up_from, NovaSession.text(session.startMs, false))
            else -> getString(R.string.nova_counting_up)
        }
        // "Training · Counting up"; the name stays out of break-over, which already says it.
        status.text = if (session.name.isNotEmpty() && !breakOver) "${session.name} · $what" else what
        status.setTextColor(getColor(if (session.onBreak || over) SharedR.color.red else SharedR.color.grey))

        val n = session.breaks + if (session.onBreak) 1 else 0
        breaks.text = if (n == 0) getString(R.string.nova_tap_for_break)
        else resources.getQuantityString(R.plurals.nova_breaks, n, n, NovaSession.text(session.breakTotalMs(now), false))
        breakBtn.setText(if (session.onBreak) R.string.nova_resume else R.string.nova_break)
    }

    @Suppress("DEPRECATION")
    private fun hideSystemBars() {
        if (Build.VERSION.SDK_INT >= 30) {
            window.insetsController?.let {
                it.hide(WindowInsets.Type.systemBars())
                it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE)
        }
    }

    @Deprecated("Handled with OnBackInvokedCallback on 33+")
    @Suppress("MissingSuperCall")
    override fun onBackPressed() = finish()
}
