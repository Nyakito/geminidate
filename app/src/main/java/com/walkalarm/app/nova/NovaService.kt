package com.walkalarm.app.nova

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.graphics.PixelFormat
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.os.SystemClock
import com.walkalarm.app.R
import com.walkalarm.app.core.NovaSession

/**
 * Keeps NovaMode going while it's on: an ongoing notification with a live
 * count, the screen kept awake, and the chime when a countdown reaches zero.
 *
 * Android ignores screen wake locks from apps that aren't on screen, so outside
 * the Nova screen the screen is kept on by an invisible 1-pixel overlay window
 * with FLAG_KEEP_SCREEN_ON. That needs "Display over other apps"; without it,
 * the screen stays on only while the Nova screen is open. Nothing opens by
 * itself; tap the notification to get back to the big screen.
 */
class NovaService : Service() {

    companion object {
        private const val CHANNEL = "nova"
        /** Break's over: a heads-up with sound. */
        private const val CHANNEL_ALERT = "nova_alert"
        /** "Training · 1 h 20 min" when a session ends. */
        private const val CHANNEL_SUMMARY = "nova_summary"
        private const val NOTIFY_ID = 41
        private const val ALERT_ID = 43
        private const val SUMMARY_ID = 44
        private const val ACTION_BREAK = "com.walkalarm.app.nova.BREAK"
        /** An exact alarm woke us: a countdown hit zero or a break ran out. */
        private const val ACTION_CHECK = "com.walkalarm.app.nova.CHECK"

        /** Starts the service, or updates its notification after a change. */
        fun refresh(c: Context) {
            c.startForegroundService(Intent(c, NovaService::class.java))
        }

        /** After End: how long the session (named, e.g. "Training") lasted. Tap for the summary screen. */
        fun postSummary(c: Context, s: NovaControl.Summary) {
            val nm = c.getSystemService(NotificationManager::class.java)
            nm.cancel(ALERT_ID)
            if (nm.getNotificationChannel(CHANNEL_SUMMARY) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_SUMMARY, c.getString(R.string.nova_channel_summary), NotificationManager.IMPORTANCE_DEFAULT).apply {
                        setSound(null, null)
                    }
                )
            }
            val name = s.name.ifEmpty { c.getString(R.string.nova_channel) }
            val fmt = android.text.format.DateFormat.getTimeFormat(c)
            val counted = c.getString(
                R.string.nova_summary_notif_text,
                NovaSession.spoken(s.workedMs),
                if (s.breaks == 0) c.getString(R.string.nova_summary_notif_no_breaks)
                else c.resources.getQuantityString(R.plurals.nova_summary_notif_breaks, s.breaks, s.breaks, NovaSession.spokenExact(s.breakMs)),
                fmt.format(java.util.Date(s.begunWall)),
                fmt.format(java.util.Date(s.endedWall)),
            )
            val text = if (s.savedToTask) counted + "\n" + c.getString(R.string.nova_saved_to_task) else counted
            val open = PendingIntent.getActivity(
                c, 44, NovaSummaryActivity.intent(c, s).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val n = Notification.Builder(c, CHANNEL_SUMMARY)
                .setSmallIcon(R.drawable.ic_nova)
                .setColor(c.getColor(com.walkalarm.shared.R.color.red))
                .setContentTitle(c.getString(R.string.nova_summary_notif_title, name, NovaSession.spoken(s.totalOnMs)))
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            nm.notify(SUMMARY_ID, n)
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var keepAwake: View? = null
    private var player: MediaPlayer? = null
    private val zeroCheck = Runnable { checkZero() }
    private val breakCheck = Runnable { checkBreak() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_BREAK) NovaControl.toggleBreak(this)
        val woken = intent?.action == ACTION_CHECK
        val store = NovaStore(this)
        val s = store.load()
        if (s == null) {
            // NovaMode was turned off (or the phone restarted): nothing to keep.
            startForegroundCompat(build(NovaSession(), store))
            stopSelf()
            return START_NOT_STICKY
        }
        startForegroundCompat(build(s, store))
        keepScreenOn()
        if (woken) { checkZero(); checkBreak() }
        scheduleZero(s)
        scheduleBreak(s, store)
        // Resumed (or the break ended another way): the alert no longer applies.
        if (!s.onBreak) getSystemService(NotificationManager::class.java).cancel(ALERT_ID)
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(zeroCheck)
        handler.removeCallbacks(breakCheck)
        cancelWake(REQ_ZERO)
        cancelWake(REQ_BREAK)
        getSystemService(NotificationManager::class.java).cancel(ALERT_ID)
        keepAwake?.let { runCatching { getSystemService(WindowManager::class.java).removeView(it) } }
        keepAwake = null
        player?.release()
        player = null
        super.onDestroy()
    }

    /** NovaMode keeps the screen from sleeping, in or out of the app (see the class note). */
    private fun keepScreenOn() {
        if (keepAwake != null || !Settings.canDrawOverlays(this)) return
        val v = View(this)
        val lp = WindowManager.LayoutParams(
            1, 1,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.START }
        try {
            getSystemService(WindowManager::class.java).addView(v, lp)
            keepAwake = v
        } catch (e: Exception) {
            // Overlay refused: the Nova screen still keeps the screen on while it's open.
        }
    }

    private fun scheduleZero(s: NovaSession) {
        handler.removeCallbacks(zeroCheck)
        val left = s.msToZero(SystemClock.elapsedRealtime()) ?: return cancelWake(REQ_ZERO)
        handler.postDelayed(zeroCheck, left + 50)
        wakeAt(REQ_ZERO, left)
    }

    /*
     * The handler covers the screen being on. With the screen locked the CPU
     * sleeps and a handler waits, so an exact alarm wakes the phone at the
     * same moment. Alarm-started foreground services are allowed.
     */
    private val REQ_ZERO = 47
    private val REQ_BREAK = 48

    private fun wakePending(req: Int, create: Boolean): PendingIntent? =
        PendingIntent.getForegroundService(
            this, req, Intent(this, NovaService::class.java).setAction(ACTION_CHECK),
            PendingIntent.FLAG_IMMUTABLE or if (create) PendingIntent.FLAG_UPDATE_CURRENT else PendingIntent.FLAG_NO_CREATE,
        )

    private fun wakeAt(req: Int, inMs: Long) {
        val am = getSystemService(android.app.AlarmManager::class.java)
        val at = SystemClock.elapsedRealtime() + inMs.coerceAtLeast(0) + 100
        val pi = wakePending(req, true) ?: return
        try {
            am.setExactAndAllowWhileIdle(android.app.AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi)
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(android.app.AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi)
        }
    }

    private fun cancelWake(req: Int) {
        wakePending(req, false)?.let { getSystemService(android.app.AlarmManager::class.java).cancel(it); it.cancel() }
    }

    private fun checkZero() {
        val store = NovaStore(this)
        val s = store.load() ?: return
        if (s.countDown && s.valueMs(SystemClock.elapsedRealtime()) <= 0 && !store.chimed) {
            store.chimed = true
            chime()
            startForegroundCompat(build(s, store)) // switch the notification to overtime
        } else {
            scheduleZero(s)
        }
    }

    private fun scheduleBreak(s: NovaSession, store: NovaStore) {
        handler.removeCallbacks(breakCheck)
        val left = s.breakLeftMs(SystemClock.elapsedRealtime()) ?: return cancelWake(REQ_BREAK)
        if (store.breakChimed) return cancelWake(REQ_BREAK)
        handler.postDelayed(breakCheck, left.coerceAtLeast(0) + 50)
        wakeAt(REQ_BREAK, left)
    }

    /** A timed break has run out: chime, and say so where it can't be missed. */
    private fun checkBreak() {
        val store = NovaStore(this)
        val s = store.load() ?: return
        if (!s.isBreakOver(SystemClock.elapsedRealtime())) { scheduleBreak(s, store); return }
        if (store.breakChimed) return
        store.breakChimed = true
        chime()
        postBreakOver(s)
        startForegroundCompat(build(s, store)) // the ongoing notification switches to "break's over"
    }

    private fun postBreakOver(s: NovaSession) {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ALERT) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ALERT, getString(R.string.nova_channel_alert), NotificationManager.IMPORTANCE_HIGH).apply {
                    setSound(null, null) // the service plays the chime itself
                    enableVibration(true)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }
            )
        }
        val resume = PendingIntent.getService(
            this, 45, Intent(this, NovaService::class.java).setAction(ACTION_BREAK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val open = PendingIntent.getActivity(
            this, 46, Intent(this, NovaActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = Notification.Builder(this, CHANNEL_ALERT)
            .setSmallIcon(R.drawable.ic_nova)
            .setColor(getColor(com.walkalarm.shared.R.color.red))
            .setContentTitle(getString(R.string.nova_break_over))
            .setContentText(
                if (s.name.isNotEmpty()) getString(R.string.nova_break_over_back_to, s.name)
                else getString(R.string.nova_break_over_text)
            )
            .setCategory(Notification.CATEGORY_REMINDER)
            .setContentIntent(open)
            .setAutoCancel(true)
            .addAction(Notification.Action.Builder(null, getString(R.string.nova_resume), resume).build())
            .build()
        nm.notify(ALERT_ID, n)
    }

    private fun chime() {
        try {
            player?.release()
            player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                val afd = resources.openRawResourceFd(R.raw.alarm)
                setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                afd.close()
                setVolume(0.6f, 0.6f)
                // Keep the CPU up until the chime has played, even with the screen off.
                setWakeMode(this@NovaService, android.os.PowerManager.PARTIAL_WAKE_LOCK)
                setOnCompletionListener { it.release(); if (player === it) player = null }
                prepare()
                start()
            }
        } catch (e: Exception) {
            // No sound: the screen and notification still show overtime.
        }
    }

    private fun build(s: NovaSession, store: NovaStore): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, getString(R.string.nova_channel), NotificationManager.IMPORTANCE_LOW).apply {
                    setShowBadge(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }
            )
        }
        val now = SystemClock.elapsedRealtime()
        val wallNow = System.currentTimeMillis()
        val open = PendingIntent.getActivity(
            this, 40, Intent(this, NovaActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val toggle = PendingIntent.getService(
            this, 41, Intent(this, NovaService::class.java).setAction(ACTION_BREAK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        // End opens the summary screen, which ends the session as it starts.
        val end = PendingIntent.getActivity(
            this, 42, NovaSummaryActivity.endIntent(this).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val b = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_nova)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_STOPWATCH)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setColor(getColor(com.walkalarm.shared.R.color.red))
            .addAction(Notification.Action.Builder(null, getString(if (s.onBreak) R.string.nova_resume else R.string.nova_break), toggle).build())
            .addAction(Notification.Action.Builder(null, getString(R.string.nova_end), end).build())

        val value = s.valueMs(now)
        when {
            s.breakLeftMs(now)?.let { it > 0 } == true -> b.setContentTitle(getString(R.string.nova_notif_break_left))
                .setContentText(getString(R.string.nova_notif_paused_at, NovaSession.text(value, s.countDown)))
                .setUsesChronometer(true).setChronometerCountDown(true).setWhen(wallNow + s.breakLeftMs(now)!!)
            s.breakLeftMs(now) != null -> b.setContentTitle(getString(R.string.nova_break_over))
                .setContentText(getString(R.string.nova_notif_paused_at, NovaSession.text(value, s.countDown)))
                .setUsesChronometer(true).setWhen(wallNow + s.breakLeftMs(now)!!) // counts up past the end
            s.onBreak -> b.setContentTitle(getString(R.string.nova_notif_break))
                .setContentText(getString(R.string.nova_notif_paused_at, NovaSession.text(value, s.countDown)))
                .setUsesChronometer(true).setWhen(wallNow - s.breakMs(now))
            s.countDown && value > 0 -> b.setContentTitle(getString(R.string.nova_notif_down))
                .setUsesChronometer(true).setChronometerCountDown(true).setWhen(wallNow + value)
            s.countDown -> b.setContentTitle(getString(R.string.nova_overtime))
                .setUsesChronometer(true).setWhen(wallNow + value) // value < 0: counts up from zero
            else -> b.setContentTitle(getString(R.string.nova_notif_up))
                .setUsesChronometer(true).setWhen(wallNow - value)
        }
        // The activity's name heads the notification: "Training".
        if (s.name.isNotEmpty()) b.setSubText(s.name)
        if (store.load() == null) b.setContentTitle(getString(R.string.nova_heading)).setUsesChronometer(false)
        return b.build()
    }

    private fun startForegroundCompat(n: Notification) {
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFY_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFY_ID, n)
        }
    }
}
