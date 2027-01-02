package com.walkalarm.app

import com.walkalarm.shared.R as SharedR
import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.walkalarm.app.PhoneSetup.Step
import com.walkalarm.app.ui.DotArt
import com.walkalarm.app.ui.DotArtView
import com.walkalarm.app.ui.DotProgressView

/**
 * The gate before Walk Clock opens: a welcome, then each thing the alarm needs
 * from the phone, one at a time. There is no skip. It comes back if something
 * is taken away later. From Settings it opens in review mode, to see every step.
 */
class SetupActivity : Activity() {

    companion object {
        /** Where to go once everything is allowed: the intent MainActivity was opened with. */
        private const val EXTRA_NEXT = "next"
        private const val EXTRA_REVIEW = "review"
        private const val REQ_NOTIFY = 11

        fun gate(c: Context, next: Intent?): Intent =
            Intent(c, SetupActivity::class.java).putExtra(EXTRA_NEXT, next)

        fun review(c: Context): Intent =
            Intent(c, SetupActivity::class.java).putExtra(EXTRA_REVIEW, true)
    }

    private enum class Page { WELCOME, STEP, DONE, REVIEW }

    private lateinit var count: TextView
    private lateinit var progress: DotProgressView
    private lateinit var art: DotArtView
    private lateinit var title: TextView
    private lateinit var body: TextView
    private lateinit var note: TextView
    private lateinit var list: LinearLayout
    private lateinit var action: Button
    private lateinit var page: View

    private var review = false
    private var shown = Page.WELCOME
    /** The step on screen, so coming back from its settings page can move on. */
    private var current: Step? = null
    /** How many steps were pending when the gate opened, for "Step 2 of 5". */
    private var total = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_setup)
        count = findViewById(R.id.setup_count)
        progress = findViewById(R.id.setup_progress)
        art = findViewById(R.id.setup_art)
        title = findViewById(R.id.setup_title)
        body = findViewById(R.id.setup_body)
        note = findViewById(R.id.setup_note)
        list = findViewById(R.id.setup_list)
        action = findViewById(R.id.setup_action)
        page = findViewById(R.id.setup_page)
        review = intent.getBooleanExtra(EXTRA_REVIEW, false)
        findViewById<ImageView>(R.id.setup_back).apply {
            visibility = if (review) View.VISIBLE else View.GONE
            setOnClickListener { finish() }
        }

        total = if (review) PhoneSetup.steps(this).size else PhoneSetup.pending(this).size
        shown = when {
            review -> Page.REVIEW
            savedInstanceState?.getBoolean("started") == true -> Page.STEP
            else -> Page.WELCOME
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("started", shown != Page.WELCOME)
    }

    override fun onResume() {
        super.onResume()
        // Back from a settings page: check again and move on.
        render()
    }

    private fun render() {
        val pending = PhoneSetup.pending(this)
        // Allowed in the meantime (from the system settings): nothing to ask.
        if (!review && shown == Page.WELCOME && pending.isEmpty()) return enter()
        if (!review && shown == Page.STEP && pending.isEmpty()) shown = Page.DONE
        if (!review && shown == Page.DONE && pending.isNotEmpty()) shown = Page.STEP
        val next = pending.firstOrNull()
        val moved = next != current
        current = next

        val done = (total - pending.size).coerceAtLeast(0)
        progress.dots = total.coerceAtLeast(1)
        // A short row of dots, one per step, from the left.
        progress.layoutParams = progress.layoutParams.apply { width = (progress.dots * 22 * resources.displayMetrics.density).toInt() }
        progress.visibility = if (review) View.GONE else View.VISIBLE
        progress.progress = if (total == 0) 1.0 else done.toDouble() / total
        note.visibility = View.GONE
        list.visibility = View.GONE
        art.visibility = View.VISIBLE

        when (shown) {
            Page.WELCOME -> {
                val fresh = total == PhoneSetup.steps(this).size
                count.text = getString(R.string.app_name)
                art.art = DotArt.ALARM
                title.setText(R.string.setup_welcome_title)
                body.text = if (fresh) getString(R.string.setup_welcome_body, total)
                else resources.getQuantityString(R.plurals.setup_welcome_back, total, total)
                action.setText(R.string.setup_begin)
                action.setOnClickListener {
                    shown = Page.STEP
                    render()
                }
            }
            Page.STEP -> {
                val step = next ?: return
                count.text = getString(R.string.setup_step, (done + 1).coerceAtMost(total), total)
                art.art = step.art
                title.setText(step.title)
                body.text = getString(step.why) +
                    if (step == Step.BATTERY && PhoneSetup.isXiaomi) " " + getString(R.string.setup_battery_why_xiaomi) else ""
                if (!step.checkable) {
                    note.setText(R.string.setup_unchecked_note)
                    note.visibility = View.VISIBLE
                }
                action.setText(if (step == Step.NOTIFICATIONS) R.string.setup_allow else R.string.setup_open)
                action.setOnClickListener { allow(step) }
                if (moved) slideIn()
            }
            Page.DONE -> {
                count.text = getString(R.string.app_name)
                art.art = DotArt.CHECK
                art.litColor = getColor(SharedR.color.red)
                title.setText(R.string.setup_done_title)
                body.setText(R.string.setup_done_body)
                action.setText(R.string.setup_enter)
                action.setOnClickListener { enter() }
                slideIn()
            }
            Page.REVIEW -> renderReview(pending)
        }
    }

    private fun renderReview(pending: List<Step>) {
        count.setText(R.string.settings_setup)
        art.visibility = View.GONE
        title.setText(if (pending.isEmpty()) R.string.setup_done_title else R.string.setup_welcome_title)
        body.setText(if (pending.isEmpty()) R.string.setup_review_done else R.string.settings_setup_sub)
        list.visibility = View.VISIBLE
        list.removeAllViews()
        val store = AlarmStore(this)
        for (step in PhoneSetup.steps(this)) {
            val ok = PhoneSetup.isDone(this, step, store)
            val b = layoutInflater.inflate(R.layout.row_setup, list, false)
            b.findViewById<TextView>(R.id.row_title).setText(step.title)
            b.findViewById<TextView>(R.id.row_status).apply {
                setText(if (ok) R.string.setup_ok else R.string.setup_open)
                setTextColor(getColor(if (ok) R.color.soft else SharedR.color.red))
            }
            b.findViewById<DotArtView>(R.id.row_art).art = step.art
            b.setOnClickListener { allow(step) }
            list.addView(b)
        }
        action.setText(R.string.close)
        action.setOnClickListener { finish() }
    }

    private fun slideIn() {
        page.alpha = 0f
        page.translationX = 40 * resources.displayMetrics.density
        page.animate().alpha(1f).translationX(0f).setDuration(220).start()
    }

    private fun allow(step: Step) {
        if (step == Step.NOTIFICATIONS && Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIFY)
            return
        }
        PhoneSetup.open(this, step)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQ_NOTIFY) return
        if (grantResults.firstOrNull() != PackageManager.PERMISSION_GRANTED) {
            // Denied before, so Android won't ask again: the settings page is the only way.
            PhoneSetup.openNotificationSettings(this)
        }
        render()
    }

    /** Everything allowed: open the app where it was headed. */
    private fun enter() {
        @Suppress("DEPRECATION")
        val next = (intent.getParcelableExtra<Intent>(EXTRA_NEXT) ?: Intent(this, MainActivity::class.java))
            .setClass(this, MainActivity::class.java)
        startActivity(next)
        finish()
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
    }
}
