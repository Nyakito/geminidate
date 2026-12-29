package com.geminidate.app.reminders

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import com.geminidate.app.R
import com.geminidate.app.core.ReminderLogic
import com.walkalarm.app.core.Tuning
import com.walkalarm.app.core.WalkSession

/**
 * Rings a walk reminder until you've walked [ReminderLogic.WALK_METRES], the
 * same way Walk Clock's alarm does, but gentler: it doesn't force the alarm
 * volume to maximum or use the torch, and it gives up after
 * [GIVE_UP_MINUTES] (leaving a normal reminder notification) in case the
 * phone was left in a drawer.
 */
class WalkRingService : Service(), SensorEventListener {

    data class State(val title: String, val metresLeft: Double, val progress: Double, val walking: Boolean, val done: Boolean)

    companion object {
        private const val TAG = "GeminiDate"
        private const val NOTIFY_ID = 7
        private const val EXTRA_ID = "id"
        const val GIVE_UP_MINUTES = 30L

        @Volatile var instance: WalkRingService? = null
            private set

        /** Set by the ringing screen; called on the main thread. */
        var listener: ((State) -> Unit)? = null

        fun start(c: Context, reminderId: Long) {
            c.startForegroundService(Intent(c, WalkRingService::class.java).putExtra(EXTRA_ID, reminderId))
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var audio: AudioManager
    private var reminderId = -1L
    /** Other walk reminders that came due while this one rang. */
    private val joined = LinkedHashSet<Long>()
    private var title = ""
    private var ringing = false
    private var session = WalkSession(ReminderLogic.WALK_METRES)
    private var player: MediaPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var sensors: SensorManager? = null
    private var startedAt = 0L
    private var lastTickNs = 0L
    private var lastSensorNs = 0L
    private var lastSensorArrivalNs = 0L
    private var silencedForCall = false

    var lastState: State? = null
        private set

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        audio = getSystemService(AudioManager::class.java)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val id = intent?.getLongExtra(EXTRA_ID, -1) ?: -1
        val r = if (id >= 0) ReminderStore.get(this).byId(id) else null
        // Enter the foreground first, so Android doesn't kill us for being slow.
        enterForeground(r?.title ?: title)
        if (ringing) {
            // Already ringing for another walk: one walk dismisses both.
            if (r != null && r.id != reminderId) {
                Log.i(TAG, "walk reminder ${r.id} joins $reminderId")
                joined.add(r.id)
            }
            return START_NOT_STICKY
        }
        if (r == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        reminderId = r.id
        title = r.title
        startRinging()
        return START_NOT_STICKY
    }

    private fun ringIntent(): PendingIntent = PendingIntent.getActivity(
        this, 0,
        Intent(this, WalkRingActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun enterForeground(text: String) {
        Notifier.ensureChannels(this)
        val pi = ringIntent()
        val b = Notification.Builder(this, Notifier.CHANNEL_WALK)
            .setSmallIcon(R.drawable.ic_stat)
            .setColor(getColor(com.walkalarm.shared.R.color.red))
            .setContentTitle(text.ifEmpty { getString(R.string.walk_ring_title) })
            .setContentText(getString(R.string.walk_ring_text, ReminderLogic.WALK_METRES.toInt()))
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setContentIntent(pi)
            .setFullScreenIntent(pi, true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFY_ID, b.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIFY_ID, b.build())
        }
    }

    private fun startRinging() {
        ringing = true
        session = WalkSession(ReminderLogic.WALK_METRES)
        startedAt = SystemClock.elapsedRealtime()
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "GeminiDate:walk")
            .apply { setReferenceCounted(false); acquire((GIVE_UP_MINUTES + 5) * 60_000) }
        startSound()
        getSystemService(SensorManager::class.java)?.let { sm ->
            sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
                sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME, handler)
                sensors = sm
            }
        }
        try {
            startActivity(
                Intent(this, WalkRingActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            )
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't open the walk screen directly", e)
        }
        lastTickNs = SystemClock.elapsedRealtimeNanos()
        handler.post(tick)
    }

    private val tick = object : Runnable {
        override fun run() {
            if (!ringing) return
            val now = SystemClock.elapsedRealtimeNanos()
            val dt = (now - lastTickNs) / 1e9
            lastTickNs = now
            val sensorNow = if (lastSensorArrivalNs == 0L) 0L else lastSensorNs + (now - lastSensorArrivalNs)
            session.tick(dt, sensorNow)
            applyCallState()
            player?.setVolume(session.loudness.playerVolume, session.loudness.playerVolume)
            publish()
            when {
                session.isDone -> finish(walked = true)
                SystemClock.elapsedRealtime() - startedAt > GIVE_UP_MINUTES * 60_000 -> finish(walked = false)
                else -> handler.postDelayed(this, Tuning.TICK_MS)
            }
        }
    }

    /** Silent during a phone call, then resume. */
    private fun applyCallState() {
        val inCall = when (audio.mode) {
            AudioManager.MODE_RINGTONE, AudioManager.MODE_IN_CALL, AudioManager.MODE_IN_COMMUNICATION -> true
            else -> false
        }
        val p = player ?: return
        try {
            if (inCall && !silencedForCall) { silencedForCall = true; p.pause() }
            else if (!inCall && silencedForCall) { silencedForCall = false; p.start() }
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Player state", e)
        }
    }

    fun boostFromButton() {
        if (!ringing) return
        session.loudness.boost()
        player?.setVolume(session.loudness.playerVolume, session.loudness.playerVolume)
    }

    private fun publish() {
        val s = State(title, session.metresLeft, session.progress, session.isWalking, session.isDone)
        lastState = s
        listener?.invoke(s)
    }

    private fun finish(walked: Boolean) {
        ringing = false
        stopEverything()
        publish()
        val store = ReminderStore.get(this)
        for (id in listOf(reminderId) + joined) {
            if (walked) {
                Log.i(TAG, "walk reminder $id walked off")
                Reminders.done(this, id)
            } else {
                // Nobody walked: leave an ordinary reminder so it isn't lost.
                Log.i(TAG, "walk reminder $id gave up after $GIVE_UP_MINUTES min")
                store.byId(id)?.let { Notifier.show(this, it) }
            }
        }
        joined.clear()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun stopEverything() {
        handler.removeCallbacks(tick)
        sensors?.unregisterListener(this)
        sensors = null
        player?.run {
            try { stop() } catch (_: IllegalStateException) {}
            release()
        }
        player = null
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    override fun onDestroy() {
        if (ringing) { stopEverything(); ringing = false }
        instance = null
        getSystemService(NotificationManager::class.java).cancel(NOTIFY_ID)
        super.onDestroy()
    }

    private fun startSound() {
        try {
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            resources.openRawResourceFd(R.raw.rem_walk).use { fd ->
                mp.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
            }
            mp.isLooping = true
            mp.prepare()
            mp.setVolume(session.loudness.playerVolume, session.loudness.playerVolume)
            mp.start()
            player = mp
        } catch (e: Exception) {
            Log.e(TAG, "Couldn't start the walk sound", e)
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!ringing) return
        lastSensorNs = event.timestamp
        lastSensorArrivalNs = SystemClock.elapsedRealtimeNanos()
        val v = event.values
        session.onSample(event.timestamp, v[0].toDouble(), v[1].toDouble(), v[2].toDouble())
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
