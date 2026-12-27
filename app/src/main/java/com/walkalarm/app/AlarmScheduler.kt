package com.walkalarm.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.util.Calendar

object AlarmScheduler {

    const val ACTION_DAILY = "com.walkalarm.app.action.DAILY"
    const val ACTION_TEST = "com.walkalarm.app.action.TEST"

    private const val REQ_DAILY = 1
    private const val REQ_TEST = 2
    private const val REQ_SHOW = 3

    /** Next time [hour]:[minute] occurs after [now], in local time (handles DST). */
    fun nextTrigger(hour: Int, minute: Int, now: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= now) cal.add(Calendar.DAY_OF_YEAR, 1)
        return cal.timeInMillis
    }

    /** Schedules (or cancels) the daily alarm from stored settings. Returns the trigger time or null. */
    fun scheduleDaily(context: Context): Long? {
        val store = AlarmStore(context)
        val am = context.getSystemService(AlarmManager::class.java)
        val op = firePendingIntent(context, ACTION_DAILY, REQ_DAILY)
        if (!store.enabled) {
            am.cancel(op)
            return null
        }
        val at = nextTrigger(store.hour, store.minute)
        setAlarmClock(context, am, at, op)
        return at
    }

    /** Rings in [delayMs] using the same path as the real alarm, without touching the daily one. */
    fun scheduleTest(context: Context, delayMs: Long = 10_000) {
        val am = context.getSystemService(AlarmManager::class.java)
        val op = firePendingIntent(context, ACTION_TEST, REQ_TEST)
        setAlarmClock(context, am, System.currentTimeMillis() + delayMs, op)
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
