package com.geminidate.app.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.geminidate.app.MainActivity
import com.geminidate.app.WalkClockLink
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
 *
 * With Walk Clock installed, a walk reminder's next time is handed to it
 * instead ([WalkHandover]): Walk Clock rings it on its walking screen and
 * reports back (LinkProvider), and GeminiDate sets no alarm of its own for it.
 * If Walk Clock can't take it, GeminiDate rings it itself as before.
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
            // A one-off missed while the phone was off rings now, once. Walk
            // Clock rings the ones it was handed itself, and reports back.
            if (ReminderLogic.missed(r, now) && WalkHandover.isHanded(c, r.id)) continue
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
        cancelLocal(c, r.id)
        val now = LocalDateTime.now()
        var handed = false
        if (ReminderLogic.pending(r, now)) {
            val at = r.at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            handed = r.walk && WalkClockLink.setWalkReminder(c, r.id, at, r.title)
            if (handed) WalkHandover.mark(c, r.id, true)
            else set(c, am, at, fireIntent(c, r.id, snooze = false), r.walk)
        }
        if (!handed) takeBack(c, r.id)
        val snooze = r.snoozeUntil
        if (snooze != null && snooze > System.currentTimeMillis()) {
            set(c, am, snooze, fireIntent(c, r.id, snooze = true), r.walk)
        }
    }

    fun cancel(c: Context, id: Long) {
        cancelLocal(c, id)
        takeBack(c, id)
    }

    /**
     * Walk Clock won't ring [id] after all (one it's ringing now goes on). If
     * Walk Clock can't be reached, it stays marked, so the next scheduleAll
     * tries again.
     */
    private fun takeBack(c: Context, id: Long) {
        if (!WalkHandover.isHanded(c, id)) return
        if (WalkClockLink.cancelWalkReminder(c, id)) WalkHandover.mark(c, id, false)
    }

    private fun cancelLocal(c: Context, id: Long) {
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
