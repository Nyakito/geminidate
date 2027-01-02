package com.walkalarm.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.walkalarm.app.core.AlarmDays
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

object AlarmScheduler {

    const val ACTION_DAILY = "com.walkalarm.app.action.DAILY"
    const val ACTION_TEST = "com.walkalarm.app.action.TEST"
    const val ACTION_SNOOZE = "com.walkalarm.app.action.SNOOZE"
    const val ACTION_REMINDER = "com.walkalarm.app.action.REMINDER"
    const val EXTRA_REMINDER_ID = "reminder_id"

    private const val REQ_DAILY = 1
    private const val REQ_TEST = 2
    private const val REQ_SHOW = 3
    private const val REQ_SNOOZE = 4

    /**
     * The next ring from stored settings: the daily alarm, or a one-off from
     * GeminiDate on its date. Drops a one-off once its day is over.
     */
    fun nextRing(context: Context, now: Long = System.currentTimeMillis()): Long? {
        val store = AlarmStore(context)
        val zNow = ZonedDateTime.ofInstant(Instant.ofEpochMilli(now), ZoneId.systemDefault())
        val once = store.wakeOnce?.let { if (com.walkalarm.app.core.WakePlan.isOver(it, zNow.toLocalDate())) { store.wakeOnce = null; null } else it }
        return com.walkalarm.app.core.WakePlan.next(zNow, store.enabled, store.hour, store.minute, store.days, once)
            ?.toInstant()?.toEpochMilli()
    }

    /** Schedules (or cancels) the wake alarm from stored settings. Returns the trigger time or null. */
    fun scheduleDaily(context: Context): Long? {
        val am = context.getSystemService(AlarmManager::class.java)
        val op = firePendingIntent(context, ACTION_DAILY, REQ_DAILY)
        val at = nextRing(context)
        if (at == null) {
            am.cancel(op)
            return null
        }
        setAlarmClock(context, am, at, op)
        return at
    }

    /** Sets an alarm for every walk reminder GeminiDate handed over. */
    fun scheduleReminders(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java)
        for (r in AlarmStore(context).walkReminders) setAlarmClock(context, am, r.at, reminderIntent(context, r.id))
    }

    fun cancelReminder(context: Context, id: Long) {
        context.getSystemService(AlarmManager::class.java).cancel(reminderIntent(context, id))
    }

    private fun reminderIntent(context: Context, id: Long): PendingIntent =
        PendingIntent.getBroadcast(
            context, 0,
            Intent(context, AlarmReceiver::class.java).setAction(ACTION_REMINDER)
                // The data keeps each reminder's intent distinct.
                .setData(android.net.Uri.parse("walkclock://reminder/$id"))
                .putExtra(EXTRA_REMINDER_ID, id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** Rings in [delayMs] using the same path as the real alarm, without touching the daily one. */
    fun scheduleTest(context: Context, delayMs: Long = 10_000) {
        val am = context.getSystemService(AlarmManager::class.java)
        val op = firePendingIntent(context, ACTION_TEST, REQ_TEST)
        setAlarmClock(context, am, System.currentTimeMillis() + delayMs, op)
    }

    /** Rings the wake alarm again in [minutes] (Gentle's snooze). */
    fun scheduleSnooze(context: Context, minutes: Int) {
        val am = context.getSystemService(AlarmManager::class.java)
        val at = System.currentTimeMillis() + minutes * 60_000L
        AlarmStore(context).snoozeAt = at
        setAlarmClock(context, am, at, firePendingIntent(context, ACTION_SNOOZE, REQ_SNOOZE))
    }

    fun cancelSnooze(context: Context) {
        AlarmStore(context).snoozeAt = 0
        context.getSystemService(AlarmManager::class.java).cancel(firePendingIntent(context, ACTION_SNOOZE, REQ_SNOOZE))
    }

    private fun setAlarmClock(context: Context, am: AlarmManager, at: Long, op: PendingIntent) {
        val show = PendingIntent.getActivity(
            context, REQ_SHOW,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        try {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), op)
        } catch (e: SecurityException) {
            // Exact alarms not allowed (shouldn't happen with USE_EXACT_ALARM). Best effort.
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, op)
        }
    }

    private fun firePendingIntent(context: Context, action: String, req: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context, req,
            Intent(context, AlarmReceiver::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}
