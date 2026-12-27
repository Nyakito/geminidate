package com.walkalarm.app.timer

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
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import com.walkalarm.app.R

/**
 * Rings when the timer reaches zero, until Stop. It plays at the current alarm
 * volume and never changes or saves it, so it can't disturb the wake alarm.
 */
class TimerService : Service() {

    companion object {
        private const val TAG = "WalkAlarmTimer"
        const val ACTION_STOP = "com.walkalarm.app.timer.STOP"
        private const val CHANNEL_RING = "timer_ring"
        private const val NOTIFY_RING = 21

        @Volatile var instance: TimerService? = null
            private set

        fun start(c: Context) {
            c.startForegroundService(Intent(c, TimerService::class.java))
        }

        fun stop(c: Context) {
            c.startService(Intent(c, TimerService::class.java).setAction(ACTION_STOP))
        }
    }

    private var player: MediaPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopRinging()
            return START_NOT_STICKY
        }
        enterForeground()
        if (player == null) startRinging()
        return START_NOT_STICKY
    }

    private fun enterForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_RING) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_RING, getString(R.string.timer_channel_ring), NotificationManager.IMPORTANCE_HIGH).apply {
                    setSound(null, null)
                    enableVibration(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                },
            )
        }
        val ring = PendingIntent.getActivity(
            this, 30,
            Intent(this, TimerRingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this, 31,
            Intent(this, TimerService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val b = Notification.Builder(this, CHANNEL_RING)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.timer_ring_title))
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setUsesChronometer(true)
            .setWhen(TimerStore(this).firedAt.takeIf { it > 0 } ?: System.currentTimeMillis())
            .setShowWhen(true)
            .setContentIntent(ring)
            .setFullScreenIntent(ring, true)
            .addAction(Notification.Action.Builder(null, getString(R.string.stop), stop).build())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFY_RING, b.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIFY_RING, b.build())
        }
    }

    private fun startRinging() {
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "WalkAlarm:timer")
            .apply { setReferenceCounted(false); acquire(30 * 60 * 1000L) }
        try {
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            resources.openRawResourceFd(R.raw.alarm).use { fd ->
                mp.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
            }
            mp.isLooping = true
            mp.prepare()
            mp.start()
            player = mp
        } catch (e: Exception) {
            Log.e(TAG, "Couldn't play timer sound", e)
        }
        try {
            startActivity(Intent(this, TimerRingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't open timer screen directly", e)
        }
    }

    private fun stopRinging() {
        player?.run {
            try { stop() } catch (_: IllegalStateException) {}
            release()
        }
        player = null
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        TimerStore(this).firedAt = 0
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    val isRinging: Boolean get() = player != null

    override fun onDestroy() {
        player?.release()
        player = null
        wakeLock?.let { if (it.isHeld) it.release() }
        instance = null
        super.onDestroy()
    }
}
