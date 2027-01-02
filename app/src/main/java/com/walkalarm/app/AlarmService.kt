package com.walkalarm.app

import android.app.Notification
import android.app.NotificationChannel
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
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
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
import com.walkalarm.app.core.AlarmStyle
import com.walkalarm.app.core.Sums
import com.walkalarm.app.core.Tuning
import com.walkalarm.app.core.WalkReminder
import com.walkalarm.app.core.WalkReminders
import com.walkalarm.app.link.GeminiDateLink
import com.walkalarm.app.core.WalkSession

/**
 * Owns everything while the alarm rings: sound, torch, accelerometer and wake lock.
 * The wake alarm rings in the style chosen in Settings ([AlarmStyle]): Walk stops
 * only when the distance is walked, Sums when the sums are solved, and Gentle when
 * Stop is held (or it snoozes). GeminiDate's walk reminders always ring as a walk.
 */
class AlarmService : Service(), SensorEventListener {

    /** What the ringing screen shows. */
    data class State(
        val metresLeft: Double,
        val progress: Double,
        val walking: Boolean,
        val done: Boolean,
        val targetMetres: Double = Tuning.TARGET_METRES,
        /** A GeminiDate walk reminder's title; null for the wake alarm. */
        val reminderTitle: String? = null,
        val style: AlarmStyle = AlarmStyle.WALK,
        /** Sums: the sum to solve now, and how many are solved. */
        val sum: String = "",
        val sumsSolved: Int = 0,
        /** Sums: the last answer was wrong (the screen shakes it off). */
        val wrongAnswers: Int = 0,
        /** Gentle: ended by snoozing, for this many minutes. */
        val snoozedMinutes: Int = 0,
    )

    companion object {
        private const val TAG = "WalkAlarm"
        private const val CHANNEL_ID = "alarm"
        private const val NOTIFICATION_ID = 1

        @Volatile var instance: AlarmService? = null
            private set

        /** Set by the ringing screen; called on the main thread. */
        var listener: ((State) -> Unit)? = null

        fun start(context: Context) {
            context.startForegroundService(Intent(context, AlarmService::class.java))
        }

        fun isRinging(): Boolean = instance?.ringing == true

        private const val EXTRA_REM_ID = "rem_id"
        private const val EXTRA_REM_AT = "rem_at"
        private const val EXTRA_REM_TITLE = "rem_title"

        /** Rings a GeminiDate walk reminder: walk 30 m to stop it. */
        fun startReminder(context: Context, r: WalkReminder) {
            context.startForegroundService(
                Intent(context, AlarmService::class.java)
                    .putExtra(EXTRA_REM_ID, r.id).putExtra(EXTRA_REM_AT, r.at).putExtra(EXTRA_REM_TITLE, r.title),
            )
        }

        private fun reminderFrom(i: Intent?): WalkReminder? {
            val id = i?.getLongExtra(EXTRA_REM_ID, -1) ?: return null
            if (id <= 0) return null
            return WalkReminder(id, i.getLongExtra(EXTRA_REM_AT, 0), i.getStringExtra(EXTRA_REM_TITLE).orEmpty())
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var store: AlarmStore
    private lateinit var audio: AudioManager

    private var ringing = false
    /** The walk reminder ringing, or null for the wake alarm. */
    private var reminder: WalkReminder? = null
    private var session = WalkSession()
    /** How this ring stops; Walk for walk reminders. */
    private var style = AlarmStyle.WALK
    private var sums = Sums()
    private var wrongAnswers = 0
    /** Sums: steps louder so far, from wrong answers and volume-button presses. */
    private var sumsLouder = 0
    private var stoppedByUser = false
    private var snoozedMinutes = 0
    private var ringStartNs = 0L
    private var player: MediaPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var sensorManager: SensorManager? = null

    private var camera: CameraManager? = null
    private var torchId: String? = null
    private var torchCallback: CameraManager.TorchCallback? = null

    private var lastTickNs = 0L
    // Sensor timestamps may use a different clock base on some phones, so track
    // "now" on the sensor's own clock: last sample time + time since it arrived.
    private var lastSensorNs = 0L
    private var lastSensorArrivalNs = 0L
    private var silencedForCall = false
    private var loggedSteps = -1
    var lastState: State? = null
        private set

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        store = AlarmStore(this)
        audio = getSystemService(AudioManager::class.java)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Always enter the foreground first, so Android doesn't kill us for being slow.
        // No intent: Android restarted the service after killing it mid-ring.
        val incoming = reminderFrom(intent) ?: if (intent == null && store.ringing) store.ringingReminder else null
        if (!ringing) reminder = incoming
        enterForeground()
        if (ringing) {
            when {
                incoming != null && incoming.id == reminder?.id -> {
                    // The one ringing now, set again after a restart: already handled.
                    store.walkReminders = WalkReminders.remove(store.walkReminders, incoming.id)
                    AlarmScheduler.cancelReminder(this, incoming.id)
                }
                incoming != null -> {
                    // Something is ringing already: this reminder rings a minute after.
                    Log.i(TAG, "Already ringing; walk reminder ${incoming.id} waits a minute")
                    store.walkReminders = WalkReminders.put(store.walkReminders, incoming.copy(at = System.currentTimeMillis() + 60_000))
                    AlarmScheduler.scheduleReminders(this)
                }
                reminder != null && intent != null -> {
                    // The wake alarm came during a walk reminder: it becomes the wake alarm.
                    Log.i(TAG, "Wake alarm during walk reminder ${reminder?.id}; switching")
                    reportDone(reminder!!)
                    reminder = null
                    store.ringingReminder = null
                    // Start again in the wake alarm's own style.
                    stopEverything()
                    startRinging()
                    enterForeground()
                }
                else -> Log.i(TAG, "Already ringing; ignoring a second fire")
            }
            return START_STICKY
        }
        val r = reminder
        if (r != null) {
            store.walkReminders = WalkReminders.remove(store.walkReminders, r.id)
            store.ringingReminder = r
            val app = applicationContext
            Thread { GeminiDateLink.walkRang(app, r.id, r.at) }.start()
        } else {
            store.ringingReminder = null
        }
        startRinging()
        return START_STICKY
    }

    // ---------------------------------------------------------------- foreground

    private fun enterForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val ch = NotificationChannel(CHANNEL_ID, getString(R.string.channel_name), NotificationManager.IMPORTANCE_HIGH).apply {
                description = getString(R.string.channel_desc)
                setSound(null, null) // the service plays its own sound
                enableVibration(false)
                setBypassDnd(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            nm.createNotificationChannel(ch)
        }

        val ringIntent = Intent(this, RingActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
        val pi = PendingIntent.getActivity(
            this, 0, ringIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(
                reminder?.title?.ifEmpty { null } ?: getString(
                    when (if (reminder != null) AlarmStyle.WALK else if (ringing) style else store.style) {
                        AlarmStyle.WALK -> R.string.ring_still
                        AlarmStyle.SUMS -> R.string.ring_title_sums
                        AlarmStyle.GENTLE -> R.string.greet_morning
                    },
                ),
            )
            .setContentText(
                when {
                    reminder != null -> getString(R.string.notification_text_reminder, WalkReminders.METRES.toInt())
                    else -> when (if (ringing) style else store.style) {
                        AlarmStyle.WALK -> getString(R.string.notification_text, store.walkMetres)
                        AlarmStyle.SUMS -> getString(R.string.notification_text_sums, Sums.COUNT)
                        AlarmStyle.GENTLE -> getString(R.string.notification_text_gentle)
                    }
                },
            )
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(pi)
            .setFullScreenIntent(pi, true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        }
        val n = builder.build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIFICATION_ID, n)
        }
    }

    // ---------------------------------------------------------------- ringing

    private fun startRinging() {
        ringing = true
        store.ringing = true
        style = if (reminder != null) AlarmStyle.WALK else store.style
        session = WalkSession(if (reminder != null) WalkReminders.METRES else store.walkMetres.toDouble())
        sums = Sums(hard = store.sumsHard)
        wrongAnswers = 0
        sumsLouder = 0
        stoppedByUser = false
        snoozedMinutes = 0
        loggedSteps = -1
        ringStartNs = SystemClock.elapsedRealtimeNanos()
        if (reminder == null) AlarmScheduler.cancelSnooze(this)

        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "WalkAlarm:ring")
            .apply { setReferenceCounted(false); acquire(60 * 60 * 1000L) }

        if (style.loud) {
            // Save the original volume once, so a restart doesn't record "max" as original.
            if (store.savedVolume < 0) {
                store.savedVolume = audio.getStreamVolume(AudioManager.STREAM_ALARM)
            }
            forceMaxStream()
        }

        // Gentle rings its chosen sound at the phone's own alarm volume, fading in; no torch.
        startSound(if (style == AlarmStyle.GENTLE) Styles.soundRaw(store.gentleSound) else R.raw.alarm)
        if (style == AlarmStyle.WALK) {
            startTorch()
            startSensor()
        }

        // Open the ringing screen directly as well as through the full-screen intent.
        try {
            startActivity(
                Intent(this, RingActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            )
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't open ringing screen directly", e)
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

            // Volume buttons pressed outside the ringing screen: undo and get louder.
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            if (style.loud && audio.getStreamVolume(AudioManager.STREAM_ALARM) < max) {
                // Count it only if the volume really went back up: when Android won't let us
                // (Do Not Disturb), this runs every tick and Sums would jump to full at once.
                if (forceMaxStream()) {
                    session.loudness.boost()
                    sumsLouder++
                }
            }

            val sensorNow = if (lastSensorArrivalNs == 0L) 0L else lastSensorNs + (now - lastSensorArrivalNs)
            session.tick(dt, sensorNow)
            if (session.steps != loggedSteps) {
                loggedSteps = session.steps
                Log.i(TAG, "steps=${session.steps}/${Tuning.STEPS_NEEDED} walking=${session.isWalking} loud=${"%.2f".format(session.loudness.level)}")
            }
            applyCallState()
            val v = volumeNow()
            player?.setVolume(v, v)

            publish()

            if (isDone()) {
                finishRinging()
            } else {
                handler.postDelayed(this, Tuning.TICK_MS)
            }
        }
    }

    /** Silent during a phone call (could be an emergency), then resume. */
    private fun applyCallState() {
        val inCall = when (audio.mode) {
            AudioManager.MODE_RINGTONE, AudioManager.MODE_IN_CALL, AudioManager.MODE_IN_COMMUNICATION -> true
            else -> false
        }
        val p = player ?: return
        try {
            if (inCall && !silencedForCall) {
                silencedForCall = true
                p.pause()
            } else if (!inCall && silencedForCall) {
                silencedForCall = false
                forceMaxStream()
                p.start()
            }
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Player state", e)
        }
    }

    /**
     * Player volume now. Walk follows [Loudness]; Sums starts at 60% and gets louder with each
     * wrong answer (squared like [Loudness], so the steps sound even); Gentle fades in on its own.
     */
    private fun volumeNow(): Float = when {
        style == AlarmStyle.GENTLE -> AlarmStyle.gentleLevel((SystemClock.elapsedRealtimeNanos() - ringStartNs) / 1e9).toFloat()
        style == AlarmStyle.SUMS -> AlarmStyle.sumsLevel(sumsLouder).let { (it * it).toFloat() }
        else -> session.loudness.playerVolume
    }

    private fun isDone(): Boolean = when (style) {
        AlarmStyle.WALK -> session.isDone
        AlarmStyle.SUMS -> sums.done
        AlarmStyle.GENTLE -> stoppedByUser
    }

    fun boostFromButton() {
        if (!ringing || !style.loud) return
        session.loudness.boost()
        sumsLouder++
        val v = volumeNow()
        player?.setVolume(v, v)
    }

    /** Sums: checks an answer from the ringing screen. [Sums.COUNT] right answers stop the alarm. */
    fun answerSum(answer: Int): Boolean {
        if (!ringing || style != AlarmStyle.SUMS) return false
        val right = sums.answer(answer)
        if (!right) {
            wrongAnswers++
            sumsLouder++
        }
        publish()
        if (sums.done) finishRinging()
        return right
    }

    /** Gentle: Stop was held. */
    fun stopByUser() {
        if (!ringing || style != AlarmStyle.GENTLE) return
        stoppedByUser = true
        finishRinging()
    }

    /** Gentle: ring again in a few minutes. Not a wake-up yet, so no morning brief. */
    fun snooze() {
        if (!ringing || style != AlarmStyle.GENTLE) return
        snoozedMinutes = store.snoozeMinutes
        AlarmScheduler.scheduleSnooze(this, snoozedMinutes)
        finishRinging()
    }

    private fun publish() {
        val done = !ringing || isDone()
        val s = State(
            session.metresLeft, session.progress, session.isWalking, done, session.targetMetres, reminder?.title,
            style, sums.current.text, sums.solved, wrongAnswers, snoozedMinutes,
        )
        lastState = s
        listener?.invoke(s)
    }

    private fun finishRinging() {
        ringing = false
        store.ringing = false
        val r = reminder
        if (snoozedMinutes > 0) {
            Log.i(TAG, "Snoozed for $snoozedMinutes min")
        } else if (r != null) {
            store.ringingReminder = null
            reportDone(r)
        } else {
            // The ringing screen opens the morning brief, even if it's only shown again later.
            store.walkDoneAt = System.currentTimeMillis()
            val app = applicationContext
            Thread { GeminiDateLink.wokeUp(app) }.start()
        }
        stopEverything()
        publish()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /** Tells GeminiDate the walk reminder was walked off. */
    private fun reportDone(r: WalkReminder) {
        val app = applicationContext
        Thread { GeminiDateLink.walkDone(app, r.id) }.start()
    }

    private fun stopEverything() {
        handler.removeCallbacks(tick)
        sensorManager?.unregisterListener(this)
        sensorManager = null
        stopTorch()
        player?.run {
            try { stop() } catch (_: IllegalStateException) {}
            release()
        }
        player = null
        restoreVolume()
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    override fun onDestroy() {
        if (ringing) {
            // Killed while ringing (not by walking). Keep the flag so it can resume.
            stopEverything()
            ringing = false
        }
        instance = null
        super.onDestroy()
    }

    // ---------------------------------------------------------------- sound

    /** Sets the alarm stream to full; false if Android wouldn't allow it. */
    private fun forceMaxStream(): Boolean {
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        try {
            audio.setStreamVolume(AudioManager.STREAM_ALARM, max, 0)
        } catch (e: SecurityException) {
            Log.w(TAG, "Can't set alarm volume (Do Not Disturb?)", e)
        }
        return audio.getStreamVolume(AudioManager.STREAM_ALARM) >= max
    }

    private fun restoreVolume() {
        val saved = store.savedVolume
        if (saved >= 0) {
            try {
                audio.setStreamVolume(AudioManager.STREAM_ALARM, saved, 0)
            } catch (e: SecurityException) {
                Log.w(TAG, "Can't restore alarm volume", e)
            }
            store.savedVolume = -1
        }
    }

    private fun startSound(sound: Int) {
        try {
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            resources.openRawResourceFd(sound).use { fd ->
                mp.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
            }
            mp.isLooping = true
            mp.prepare()
            val v = volumeNow()
            mp.setVolume(v, v)
            mp.start()
            player = mp
        } catch (e: Exception) {
            Log.e(TAG, "Couldn't start alarm sound", e)
        }
    }

    // ---------------------------------------------------------------- torch

    private fun startTorch() {
        try {
            val cm = getSystemService(CameraManager::class.java) ?: return
            val id = cm.cameraIdList.firstOrNull { id ->
                val c = cm.getCameraCharacteristics(id)
                c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                    c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            } ?: return
            camera = cm
            torchId = id
            val cb = object : CameraManager.TorchCallback() {
                override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                    if (cameraId == torchId && !enabled && ringing) {
                        handler.postDelayed({ setTorch(true) }, 300)
                    }
                }

                override fun onTorchModeUnavailable(cameraId: String) {
                    // Camera in use; the callback fires again when it is free.
                }
            }
            torchCallback = cb
            cm.registerTorchCallback(cb, handler)
            setTorch(true)
        } catch (e: Exception) {
            Log.w(TAG, "No torch available", e)
        }
    }

    private fun setTorch(on: Boolean) {
        val id = torchId ?: return
        try {
            camera?.setTorchMode(id, on)
        } catch (e: Exception) {
            Log.w(TAG, "Torch busy or missing", e)
        }
    }

    private fun stopTorch() {
        torchCallback?.let { camera?.unregisterTorchCallback(it) }
        torchCallback = null
        setTorch(false)
        torchId = null
    }

    // ---------------------------------------------------------------- sensor

    private fun startSensor() {
        val sm = getSystemService(SensorManager::class.java) ?: return
        val acc = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        sm.registerListener(this, acc, SensorManager.SENSOR_DELAY_GAME, handler)
        sensorManager = sm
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
