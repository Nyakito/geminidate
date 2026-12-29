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
        private const val NOTIFY_ID = 41
        private const val ACTION_BREAK = "com.walkalarm.app.nova.BREAK"

        /** Starts the service, or updates its notification after a change. */
        fun refresh(c: Context) {
            c.startForegroundService(Intent(c, NovaService::class.java))
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var keepAwake: View? = null
    private var player: MediaPlayer? = null
    private val zeroCheck = Runnable { checkZero() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_BREAK) NovaControl.toggleBreak(this)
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
        scheduleZero(s)
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(zeroCheck)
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
        val left = s.msToZero(SystemClock.elapsedRealtime()) ?: return
        handler.postDelayed(zeroCheck, left + 50)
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
