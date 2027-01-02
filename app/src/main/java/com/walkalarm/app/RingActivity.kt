package com.walkalarm.app

import com.walkalarm.shared.R as SharedR
import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import com.walkalarm.app.link.GeminiDateLink
import com.walkalarm.app.ui.DotMatrixView
import com.walkalarm.app.ui.DotProgressView
import java.util.Locale

/**
 * Shown over the lock screen while ringing. Back does nothing.
 * Walk: no snooze or stop, walk to end it. Sums: solve the sums. Gentle: hold Stop, or snooze.
 * For Walk and Sums the volume keys only make it louder.
 */
class RingActivity : Activity() {

    private lateinit var status: DotMatrixView
    private lateinit var metres: DotMatrixView
    private lateinit var metresLabel: TextView
    private lateinit var progress: DotProgressView
    private val handler = Handler(Looper.getMainLooper())
    private var finishing = false
    private var backCallback: Any? = null
    private var style = com.walkalarm.app.core.AlarmStyle.WALK
    private val typed = StringBuilder()
    private var lastWrong = 0
    private var holdAnim: android.animation.ValueAnimator? = null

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
        setUpSums()
        setUpGentle()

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

    private fun setUpSums() {
        val answer = findViewById<DotMatrixView>(R.id.answer)
        fun show() { answer.text = if (typed.isEmpty()) "_" else typed.toString() }
        findViewById<com.walkalarm.app.ui.KeypadView>(R.id.sums_keypad).onKey = { k ->
            when (k) {
                "CLEAR" -> typed.clear()
                "<" -> if (typed.isNotEmpty()) typed.deleteCharAt(typed.length - 1)
                else -> if (typed.length + k.length <= 4) typed.append(k)
            }
            findViewById<View>(R.id.sums_wrong).visibility = View.INVISIBLE
            show()
        }
        findViewById<View>(R.id.sums_check).setOnClickListener {
            val v = typed.toString().toIntOrNull() ?: return@setOnClickListener
            typed.clear()
            show()
            if (AlarmService.instance?.answerSum(v) == true) {
                it.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM)
            }
        }
        show()
    }

    /** Stop only after a long hold, so it can't be brushed off half asleep; snooze is one tap. */
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private fun setUpGentle() {
        val hold = findViewById<View>(R.id.gentle_hold)
        val fill = findViewById<View>(R.id.gentle_fill)
        hold.clipToOutline = true
        hold.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    holdAnim?.cancel()
                    holdAnim = android.animation.ValueAnimator.ofFloat(fill.scaleX, 1f).apply {
                        duration = (com.walkalarm.app.core.AlarmStyle.HOLD_TO_STOP_MS * (1f - fill.scaleX)).toLong()
                        addUpdateListener { fill.scaleX = it.animatedValue as Float }
                        addListener(object : android.animation.AnimatorListenerAdapter() {
                            private var cancelled = false
                            override fun onAnimationCancel(animation: android.animation.Animator) { cancelled = true }
                            override fun onAnimationEnd(animation: android.animation.Animator) {
                                if (cancelled) return
                                v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                                AlarmService.instance?.stopByUser()
                            }
                        })
                        start()
                    }
                }
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    holdAnim?.cancel()
                    if (!finishing) fill.animate().scaleX(0f).setDuration(250).start()
                }
            }
            true
        }
        // Accessibility: a long-press action stops it too.
        hold.setOnLongClickListener { AlarmService.instance?.stopByUser(); true }
        findViewById<android.widget.Button>(R.id.gentle_snooze).apply {
            text = getString(R.string.gentle_snooze, AlarmStore(this@RingActivity).snoozeMinutes)
            setOnClickListener { AlarmService.instance?.snooze() }
        }
    }

    private fun showStyle(s: AlarmService.State) {
        style = s.style
        val walk = s.style == com.walkalarm.app.core.AlarmStyle.WALK
        val sums = s.style == com.walkalarm.app.core.AlarmStyle.SUMS
        val gentle = s.style == com.walkalarm.app.core.AlarmStyle.GENTLE
        findViewById<View>(R.id.walk_box).visibility = if (walk) View.VISIBLE else View.GONE
        findViewById<View>(R.id.sums_box).visibility = if (sums && !s.done) View.VISIBLE else View.GONE
        findViewById<View>(R.id.gentle_box).visibility = if (gentle) View.VISIBLE else View.GONE
        // The keypad needs the room: less space above the sums.
        val top = findViewById<View>(R.id.top_space)
        val lp = top.layoutParams as android.widget.LinearLayout.LayoutParams
        val w = if (sums && !s.done) 0.3f else 1f
        if (lp.weight != w) {
            lp.weight = w
            top.requestLayout()
        }
    }

    private fun render(s: AlarmService.State) {
        showStyle(s)
        if (s.style == com.walkalarm.app.core.AlarmStyle.SUMS && s.reminderTitle == null) return renderSums(s)
        if (s.style == com.walkalarm.app.core.AlarmStyle.GENTLE && s.reminderTitle == null) return renderGentle(s)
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

    private fun renderSums(s: AlarmService.State) {
        findViewById<DotMatrixView>(R.id.heading).text = getString(R.string.tab_alarm)
        val total = com.walkalarm.app.core.Sums.COUNT
        val dots = findViewById<DotProgressView>(R.id.sums_progress)
        dots.dots = total
        dots.progress = s.sumsSolved.toDouble() / total
        if (s.done) {
            status.text = getString(R.string.dm_ring_done)
            status.litColor = getColor(SharedR.color.red)
            closeSoon()
            return
        }
        status.text = getString(R.string.dm_ring_sums)
        findViewById<TextView>(R.id.sums_label).text = getString(R.string.sums_left, s.sumsSolved + 1, total)
        findViewById<DotMatrixView>(R.id.sum).apply {
            text = s.sum
            // "12 plus 30" for screen readers.
            val m = Regex("""(\d+)([-+x])(\d+)""").matchEntire(s.sum)
            if (m != null) {
                val (a, op, b) = m.destructured
                val word = when (op) {
                    "+" -> R.string.cd_plus
                    "-" -> R.string.cd_minus
                    else -> R.string.cd_times
                }
                contentDescription = getString(R.string.cd_sum, a.toInt(), getString(word), b.toInt())
            }
        }
        if (s.wrongAnswers != lastWrong) {
            lastWrong = s.wrongAnswers
            val wrong = findViewById<View>(R.id.sums_wrong)
            wrong.visibility = View.VISIBLE
            val sum = findViewById<View>(R.id.sum)
            sum.animate().cancel()
            sum.translationX = 0f
            android.animation.ObjectAnimator.ofFloat(sum, "translationX", 0f, 24f, -24f, 16f, -16f, 0f).setDuration(360).start()
        }
    }

    private fun renderGentle(s: AlarmService.State) {
        findViewById<DotMatrixView>(R.id.heading).text = getString(R.string.tab_alarm)
        val now = java.time.LocalTime.now()
        val twelve = !android.text.format.DateFormat.is24HourFormat(this)
        findViewById<DotMatrixView>(R.id.gentle_time).text =
            if (twelve) String.format(Locale.US, "%d:%02d", if (now.hour % 12 == 0) 12 else now.hour % 12, now.minute)
            else String.format(Locale.US, "%02d:%02d", now.hour, now.minute)
        val note = findViewById<TextView>(R.id.gentle_note)
        if (s.done) {
            findViewById<View>(R.id.gentle_hold).visibility = View.INVISIBLE
            findViewById<View>(R.id.gentle_snooze).visibility = View.INVISIBLE
            status.litColor = getColor(SharedR.color.red)
            if (s.snoozedMinutes > 0) {
                status.text = getString(R.string.dm_ring_snoozed)
                val at = now.plusMinutes(s.snoozedMinutes.toLong())
                note.text = getString(
                    R.string.gentle_snoozed,
                    if (twelve) String.format(Locale.US, "%d:%02d %s", if (at.hour % 12 == 0) 12 else at.hour % 12, at.minute, if (at.hour < 12) "AM" else "PM")
                    else String.format(Locale.US, "%02d:%02d", at.hour, at.minute),
                )
                note.visibility = View.VISIBLE
            } else {
                status.text = getString(R.string.dm_ring_done)
            }
            closeSoon(if (s.snoozedMinutes > 0) 2_500 else 3_000)
            return
        }
        status.text = getString(R.string.dm_ring_gentle)
    }

    private fun closeSoon(delay: Long = 4_000) {
        if (finishing) return
        finishing = true
        handler.postDelayed({ close() }, delay)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP,
            KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_VOLUME_MUTE,
            -> {
                // Gentle leaves the volume keys alone.
                if (style == com.walkalarm.app.core.AlarmStyle.GENTLE) return super.dispatchKeyEvent(event)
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
