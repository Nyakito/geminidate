package com.walkalarm.app.timer

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import com.walkalarm.app.MainActivity
import com.walkalarm.app.R
import com.walkalarm.app.core.CountdownTimer
import com.walkalarm.app.core.TimeText

/**
 * Starts, pauses and cancels the countdown. No service runs while counting:
 * an exact alarm fires at zero, and an ongoing notification shows the time left.
 */
object TimerControl {

    const val ACTION_FIRE = "com.walkalarm.app.timer.FIRE"
    const val ACTION_PAUSE = "com.walkalarm.app.timer.PAUSE"
    const val ACTION_RESUME = "com.walkalarm.app.timer.RESUME"
    const val ACTION_CANCEL = "com.walkalarm.app.timer.CANCEL"

    // Own request codes and IDs, apart from the wake alarm's (1–3, notification 1).
    private const val REQ_FIRE = 20
    private const val REQ_PAUSE = 21
    private const val REQ_RESUME = 22
    private const val REQ_CANCEL = 23
    private const val REQ_OPEN = 24
    const val NOTIFY_RUNNING = 20
    private const val CHANNEL_RUNNING = "timer_running"

    fun start(c: Context, durationMs: Long) {
        val t = CountdownTimer()
        t.start(durationMs, System.currentTimeMillis())
        val store = TimerStore(c)
        store.save(t)
        store.recent = com.walkalarm.app.core.RecentTimers.add(store.recent, durationMs)
        schedule(c, t.endAt)
        showProgress(c, t)
    }

    fun pause(c: Context) {
        val s = TimerStore(c)
        val t = s.load()
        t.pause(System.currentTimeMillis())
        s.save(t)
        unschedule(c)
        showProgress(c, t)
    }

    fun resume(c: Context) {
        val s = TimerStore(c)
        val t = s.load()
        t.resume(System.currentTimeMillis())
        s.save(t)
        schedule(c, t.endAt)
        showProgress(c, t)
    }

    fun cancel(c: Context) {
        val s = TimerStore(c)
        val t = s.load()
        t.cancel()
        s.save(t)
        unschedule(c)
        c.getSystemService(NotificationManager::class.java).cancel(NOTIFY_RUNNING)
    }

    /** The alarm went off. Returns true if the timer really is finished. */
    fun onFire(c: Context): Boolean {
        val s = TimerStore(c)
        val t = s.load()
        val now = System.currentTimeMillis()
        if (t.state != CountdownTimer.State.RUNNING) return false
        if (now < t.endAt - 1000) {
            schedule(c, t.endAt) // early or stale: try again at the right time
            return false
        }
        t.cancel()
        s.save(t)
        s.firedAt = t.endAt
        c.getSystemService(NotificationManager::class.java).cancel(NOTIFY_RUNNING)
        return true
    }

    /** After a reboot or update: put the alarm and notification back. */
    fun restore(c: Context) {
        val t = TimerStore(c).load()
        when (t.state) {
            CountdownTimer.State.RUNNING -> {
                // If it ended while the phone was off, ring a few seconds from now.
                schedule(c, maxOf(t.endAt, System.currentTimeMillis() + 3000))
                showProgress(c, t)
            }
            CountdownTimer.State.PAUSED -> showProgress(c, t)
            CountdownTimer.State.IDLE -> {}
        }
    }

    private fun schedule(c: Context, endAtWall: Long) {
        val am = c.getSystemService(AlarmManager::class.java)
        val inMs = (endAtWall - System.currentTimeMillis()).coerceAtLeast(0)
        val at = SystemClock.elapsedRealtime() + inMs
        val pi = firePi(c)
        try {
            am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi)
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi)
        }
    }

    private fun unschedule(c: Context) {
        c.getSystemService(AlarmManager::class.java).cancel(firePi(c))
    }

    private fun firePi(c: Context) = broadcast(c, ACTION_FIRE, REQ_FIRE)

    private fun broadcast(c: Context, action: String, req: Int): PendingIntent =
        PendingIntent.getBroadcast(
            c, req,
            Intent(c, TimerReceiver::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun showProgress(c: Context, t: CountdownTimer) {
        val nm = c.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_RUNNING) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_RUNNING, c.getString(R.string.timer_channel_running), NotificationManager.IMPORTANCE_LOW)
                    .apply { setShowBadge(false) },
            )
        }
        val open = PendingIntent.getActivity(
            c, REQ_OPEN, MainActivity.intent(c, MainActivity.TAB_TIMER),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val b = Notification.Builder(c, CHANNEL_RUNNING)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(c.getString(R.string.timer_running_title))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_STOPWATCH)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, c.getString(R.string.cancel), broadcast(c, ACTION_CANCEL, REQ_CANCEL)).build())
        if (t.state == CountdownTimer.State.RUNNING) {
            b.setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setWhen(t.endAt)
                .setShowWhen(true)
                .addAction(Notification.Action.Builder(null, c.getString(R.string.pause), broadcast(c, ACTION_PAUSE, REQ_PAUSE)).build())
        } else {
            b.setContentText(c.getString(R.string.timer_paused_text, TimeText.countdown(t.pausedLeft)))
                .setShowWhen(false)
                .addAction(Notification.Action.Builder(null, c.getString(R.string.resume), broadcast(c, ACTION_RESUME, REQ_RESUME)).build())
        }
        nm.notify(NOTIFY_RUNNING, b.build())
    }
}
