package com.walkalarm.app.nova

import android.content.Context
import android.os.SystemClock
import com.walkalarm.app.core.NovaSession
import kotlin.math.abs

/**
 * The NovaMode session and the Timer tab's Nova switch. Times are on the
 * elapsedRealtime clock, so a session survives the app closing but not a restart.
 */
class NovaStore(context: Context) {

    private val prefs = context.createDeviceProtectedStorageContext()
        .getSharedPreferences("nova", Context.MODE_PRIVATE)

    /** The Nova switch on the Timer tab. */
    var enabled: Boolean
        get() = prefs.getBoolean("enabled", false)
        set(v) = prefs.edit().putBoolean("enabled", v).apply()

    /** Count down instead of up when a time is typed. */
    var countDown: Boolean
        get() = prefs.getBoolean("count_down", false)
        set(v) = prefs.edit().putBoolean("count_down", v).apply()

    /** The countdown's end chime has played. */
    var chimed: Boolean
        get() = prefs.getBoolean("chimed", false)
        set(v) = prefs.edit().putBoolean("chimed", v).apply()

    /** The session in progress, or null. Dropped if the phone restarted since. */
    fun load(): NovaSession? {
        if (!prefs.getBoolean("active", false)) return null
        if (abs(bootTime() - prefs.getLong("boot", 0)) > 10_000) { clear(); return null }
        return NovaSession(
            startMs = prefs.getLong("start", 0),
            countDown = prefs.getBoolean("down", false),
            runningSince = prefs.getLong("running", -1).takeIf { it >= 0 },
            worked = prefs.getLong("worked", 0),
            breakSince = prefs.getLong("break_since", -1).takeIf { it >= 0 },
            breaks = prefs.getInt("breaks", 0),
            breakTotal = prefs.getLong("break_total", 0),
            begunAt = prefs.getLong("begun", -1).takeIf { it >= 0 },
            name = prefs.getString("name", "") ?: "",
            breakLengthMs = prefs.getLong("break_len", 0),
        )
    }

    fun save(s: NovaSession) {
        prefs.edit()
            .putBoolean("active", true)
            .putLong("boot", bootTime())
            .putLong("start", s.startMs)
            .putBoolean("down", s.countDown)
            .putLong("running", s.runningSince ?: -1)
            .putLong("worked", s.worked)
            .putLong("break_since", s.breakSince ?: -1)
            .putInt("breaks", s.breaks)
            .putLong("break_total", s.breakTotal)
            .putLong("begun", s.begunAt ?: -1)
            .putString("name", s.name)
            .putLong("break_len", s.breakLengthMs)
            .apply()
    }

    /** Wall-clock time the session began, for the summary ("09:12 → 10:35"). */
    var begunWall: Long
        get() = prefs.getLong("begun_wall", 0)
        set(v) = prefs.edit().putLong("begun_wall", v).apply()

    /** The "break's over" alert has played for the current break. */
    var breakChimed: Boolean
        get() = prefs.getBoolean("break_chimed", false)
        set(v) = prefs.edit().putBoolean("break_chimed", v).apply()

    /** The GeminiDate task this session is for, or -1. */
    var taskId: Long
        get() = prefs.getLong("task_id", -1)
        set(v) = prefs.edit().putLong("task_id", v).apply()

    /** Last break length picked, offered next time (0 = untimed). */
    var lastBreakMs: Long
        get() = prefs.getLong("last_break", 5 * 60_000L)
        set(v) = prefs.edit().putLong("last_break", v).apply()

    /** Activity names used before, most recent first. */
    var recentNames: List<String>
        get() = (prefs.getString("recent_names", null) ?: "").split('\n').filter { it.isNotBlank() }
        set(v) = prefs.edit().putString("recent_names", v.joinToString("\n")).apply()

    fun rememberName(name: String) {
        if (name.isBlank()) return
        recentNames = (listOf(name) + recentNames.filter { !it.equals(name, ignoreCase = true) }).take(4)
    }

    fun clear() {
        prefs.edit().putBoolean("active", false).putLong("task_id", -1).putBoolean("chimed", false).putBoolean("break_chimed", false).apply()
    }

    /** When the phone last started (wall clock), to notice restarts. */
    private fun bootTime() = System.currentTimeMillis() - SystemClock.elapsedRealtime()
}
