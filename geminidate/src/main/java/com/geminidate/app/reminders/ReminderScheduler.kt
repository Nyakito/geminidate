package com.geminidate.app.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.geminidate.app.MainActivity
import com.geminidate.app.core.Reminder
import com.geminidate.app.core.ReminderLogic
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Sets one exact alarm per reminder, plus one for a snooze.
 *
 * Normal reminders use setExactAndAllowWhileIdle, so they don't become the
 * phone's "next alarm" (Walk Clock shows that, and its wake alarm must own it).
 * Walk reminders ring like alarms, so they use setAlarmClock.
 */
object ReminderScheduler {

    private const val TAG = "GeminiDate"

    fun scheduleAll(c: Context) {
        val store = ReminderStore.get(c)
        val now = LocalDateTime.now()
        for (r0 in store.all()) {
            var r = r0
            // A repeating reminder whose time passed while nothing ran moves on silently.
            ReminderLogic.catchUp(r, now)?.let { r = it; store.save(it) }
            // A one-off missed while the phone was off rings now, once.
            if (ReminderLogic.missed(r, now)) {
                Log.i(TAG, "missed reminder ${r.id}, ringing now")
                if (r.walk) {
                    // Android 15 won't start the walk service from a boot broadcast;
                    // an alarm a few seconds out is allowed to.
                    cancel(c, r.id)
                    set(c, c.getSystemService(AlarmManager::class.java), System.currentTimeMillis() + 5_000, fireIntent(c, r.id, snooze = false), true)
                } else {
                    Reminders.fire(c, r.id, fromSnooze = false)
                }
                continue
            }
            schedule(c, r)
        }
    }

    fun schedule(c: Context, r: Reminder) {
        val am = c.getSystemService(AlarmManager::class.java)
        cancel(c, r.id)
        val now = LocalDateTime.now()
        if (ReminderLogic.pending(r, now)) {
            val at = r.at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            set(c, am, at, fireIntent(c, r.id, snooze = false), r.walk)
        }
        val snooze = r.snoozeUntil
        if (snooze != null && snooze > System.currentTimeMillis()) {
            set(c, am, snooze, fireIntent(c, r.id, snooze = true), r.walk)
        }
    }

    fun cancel(c: Context, id: Long) {
        val am = c.getSystemService(AlarmManager::class.java)
        am.cancel(fireIntent(c, id, snooze = false))
        am.cancel(fireIntent(c, id, snooze = true))
    }

    private fun set(c: Context, am: AlarmManager, at: Long, op: PendingIntent, alarmLike: Boolean) {
        try {
            if (alarmLike) {
                val show = PendingIntent.getActivity(
                    c, 0, Intent(c, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), op)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, op)
            }
        } catch (e: SecurityException) {
            // Exact alarms not allowed (shouldn't happen with USE_EXACT_ALARM): best effort.
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, op)
        }
    }

    private fun fireIntent(c: Context, id: Long, snooze: Boolean): PendingIntent =
        PendingIntent.getBroadcast(
            c, 0,
            Intent(c, ReminderReceiver::class.java)
                .setAction(ReminderReceiver.ACTION_FIRE)
                // The data makes each reminder's (and its snooze's) intent distinct.
                .setData(Uri.parse("geminidate://reminder/$id/${if (snooze) "snooze" else "main"}"))
                .putExtra(ReminderReceiver.EXTRA_ID, id)
                .putExtra(ReminderReceiver.EXTRA_SNOOZE, snooze),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}
