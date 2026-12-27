package com.walkalarm.app.timer

import android.content.Context
import com.walkalarm.app.core.CountdownTimer
import com.walkalarm.app.core.RecentTimers

/** Timer state in device-protected storage, so it survives reboots before unlock. */
class TimerStore(context: Context) {
    private val prefs = context.createDeviceProtectedStorageContext()
        .getSharedPreferences("timer", Context.MODE_PRIVATE)

    fun load(): CountdownTimer = CountdownTimer(
        state = runCatching { CountdownTimer.State.valueOf(prefs.getString("state", "IDLE")!!) }
            .getOrDefault(CountdownTimer.State.IDLE),
        durationMs = prefs.getLong("duration", 0),
        endAt = prefs.getLong("end", 0),
        pausedLeft = prefs.getLong("paused_left", 0),
    )

    fun save(t: CountdownTimer) {
        prefs.edit()
            .putString("state", t.state.name)
            .putLong("duration", t.durationMs)
            .putLong("end", t.endAt)
            .putLong("paused_left", t.pausedLeft)
            .commit()
    }

    /** Up to 5 recently used durations (ms), newest first. */
    var recent: List<Long>
        get() = RecentTimers.decode(prefs.getString("recent", ""))
        set(v) { prefs.edit().putString("recent", RecentTimers.encode(v)).apply() }

    /** Wall time the timer reached zero, while it is ringing. 0 if not ringing. */
    var firedAt: Long
        get() = prefs.getLong("fired_at", 0)
        set(v) { prefs.edit().putLong("fired_at", v).commit() }
}
