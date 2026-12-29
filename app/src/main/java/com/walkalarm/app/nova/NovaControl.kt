package com.walkalarm.app.nova

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import com.walkalarm.app.core.NovaSession
import com.walkalarm.app.link.GeminiDateLink

/** Starts, breaks and ends NovaMode. The screen, the service and the Timer tab all go through here. */
object NovaControl {

    /** What a finished session looked like, for the summary screen. */
    data class Summary(
        val totalOnMs: Long,
        val workedMs: Long,
        val breaks: Int,
        val breakMs: Long,
        val begunWall: Long,
        val endedWall: Long,
        val name: String = "",
        /** The time was added to a GeminiDate task. */
        val savedToTask: Boolean = false,
    )

    fun isOn(c: Context): Boolean = NovaStore(c).load() != null

    /**
     * A new session named [name] ("Training"): count up from [startMs] (0 for a
     * plain count-up), or down from it. Breaks last [breakMs] (0 = untimed).
     * [taskId]: the GeminiDate task it's for, or -1.
     */
    fun start(c: Context, startMs: Long, countDown: Boolean, name: String = "", breakMs: Long = 0, taskId: Long = -1) {
        val store = NovaStore(c)
        store.clear()
        store.rememberName(name.trim())
        store.lastBreakMs = breakMs
        val s = NovaSession(
            startMs = startMs, countDown = countDown && startMs > 0,
            name = name.trim(), breakLengthMs = breakMs,
        )
        s.start(SystemClock.elapsedRealtime())
        store.begunWall = System.currentTimeMillis()
        store.taskId = taskId
        store.save(s)
        NovaService.refresh(c)
        NovaTile.update(c)
    }

    fun toggleBreak(c: Context) {
        val store = NovaStore(c)
        val s = store.load() ?: return
        val now = SystemClock.elapsedRealtime()
        if (s.onBreak) s.resume(now) else s.takeBreak(now)
        store.breakChimed = false
        store.save(s)
        NovaService.refresh(c)
        NovaTile.update(c)
    }

    /** Turns NovaMode off and returns what it added up to, or null if it wasn't on. */
    fun end(c: Context): Summary? {
        val store = NovaStore(c)
        val s = store.load() ?: return null
        val now = SystemClock.elapsedRealtime()
        val summary = Summary(
            totalOnMs = s.totalOnMs(now),
            workedMs = s.workedMs(now),
            breaks = s.breaks + if (s.onBreak) 1 else 0,
            breakMs = s.breakTotalMs(now),
            begunWall = store.begunWall,
            endedWall = System.currentTimeMillis(),
            name = s.name,
        )
        val taskId = store.taskId
        store.clear()
        c.stopService(Intent(c, NovaService::class.java))
        NovaTile.update(c)
        if (taskId > 0 && summary.workedMs >= 1000) {
            // GeminiDate may have to start, so not on the main thread; the summary
            // notification waits for it so it can say whether the time was saved.
            val app = c.applicationContext
            Thread {
                val saved = GeminiDateLink.addFocus(app, taskId, summary.workedMs)
                NovaService.postSummary(app, summary.copy(savedToTask = saved))
            }.start()
        } else {
            NovaService.postSummary(c, summary)
        }
        return summary
    }

    /** Ends NovaMode and shows the summary screen. */
    fun endAndShowSummary(c: Context) {
        val s = end(c) ?: return
        c.startActivity(NovaSummaryActivity.intent(c, s).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
