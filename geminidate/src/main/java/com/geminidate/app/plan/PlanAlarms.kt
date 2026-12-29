package com.geminidate.app.plan

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.UserManager
import com.geminidate.app.MainActivity
import com.geminidate.app.R
import com.geminidate.app.core.Nudge
import com.geminidate.app.core.Plan
import com.geminidate.app.core.TaskLogic
import com.geminidate.app.data.TaskStore
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * The bedtime plan (tomorrow's list opens at bedtime) and the pop-ups for
 * open tasks during the day. Settings are in device-protected storage so the
 * boot receiver can set the alarms before the first unlock.
 */
object PlanAlarms {

    private const val ACTION_BEDTIME = "com.geminidate.app.action.BEDTIME"
    private const val ACTION_NUDGE = "com.geminidate.app.action.NUDGE"
    private const val CHANNEL_BEDTIME = "bedtime_v1"
    private const val CHANNEL_NUDGE = "nudge_v1"
    private const val ID_BEDTIME = 50
    private const val ID_NUDGE = 51

    private fun prefs(c: Context) = c.createDeviceProtectedStorageContext().getSharedPreferences("plan", Context.MODE_PRIVATE)

    /** Bedtime as minutes of the day, or -1 when off. */
    fun bedtime(c: Context): Int = prefs(c).getInt("bedtime", Plan.DEFAULT_BEDTIME)
    fun setBedtime(c: Context, minute: Int) { prefs(c).edit().putInt("bedtime", minute).apply(); schedule(c) }

    fun nudgesOn(c: Context): Boolean = prefs(c).getBoolean("nudges", true)
    fun setNudges(c: Context, on: Boolean) { prefs(c).edit().putBoolean("nudges", on).apply(); schedule(c) }

    /** Sets (or clears) both alarms from the settings. */
    fun schedule(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java)
        val now = LocalDateTime.now()
        val bed = bedtime(c)
        val bedOp = op(c, ACTION_BEDTIME)
        if (bed < 0) am.cancel(bedOp) else exact(am, ms(Plan.nextBedtime(now, bed)), bedOp)
        val nudgeOp = op(c, ACTION_NUDGE)
        if (!nudgesOn(c)) am.cancel(nudgeOp)
        // Pop-ups needn't be to the minute: let Android batch them within 10 minutes.
        else am.setWindow(AlarmManager.RTC_WAKEUP, ms(Nudge.next(now)), 10 * 60_000L, nudgeOp)
    }

    private fun exact(am: AlarmManager, at: Long, op: PendingIntent) {
        try { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, op) }
        catch (e: SecurityException) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, op) }
    }

    private fun ms(t: LocalDateTime) = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun op(c: Context, action: String): PendingIntent = PendingIntent.getBroadcast(
        c, 0, Intent(c, Receiver::class.java).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Adds tomorrow's "Wake up on time" if it isn't there yet. */
    fun ensureWakeTask(c: Context, day: LocalDate) {
        val store = TaskStore.get(c)
        if (Plan.needsWakeTask(store.all(), day, LocalDate.now())) store.save(Plan.wakeTask(day, System.currentTimeMillis()))
    }

    private fun channels(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_BEDTIME) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL_BEDTIME, c.getString(R.string.channel_bedtime), NotificationManager.IMPORTANCE_HIGH))
        }
        if (nm.getNotificationChannel(CHANNEL_NUDGE) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL_NUDGE, c.getString(R.string.channel_nudge), NotificationManager.IMPORTANCE_HIGH))
        }
    }

    private fun bedtimeFired(c: Context) {
        val tomorrow = LocalDate.now().plusDays(1)
        ensureWakeTask(c, tomorrow)
        channels(c)
        val open = PendingIntent.getActivity(
            c, 50, MainActivity.planIntent(c),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = Notification.Builder(c, CHANNEL_BEDTIME)
            .setSmallIcon(R.drawable.ic_stat)
            .setColor(c.getColor(com.walkalarm.shared.R.color.red))
            .setContentTitle(c.getString(R.string.bedtime_title))
            .setContentText(c.getString(R.string.bedtime_text))
            .setCategory(Notification.CATEGORY_REMINDER)
            .setContentIntent(open)
            // Opens the list straight away when the phone isn't in use; a heads-up otherwise.
            .setFullScreenIntent(open, true)
            .setAutoCancel(true)
            .build()
        c.getSystemService(NotificationManager::class.java).notify(ID_BEDTIME, n)
    }

    private fun nudgeFired(c: Context) {
        val today = LocalDate.now()
        // The wake task is Walk Clock's to tick, not something to be nudged about.
        val open = TaskLogic.forDay(TaskStore.get(c).all(), today, today).filter { !Plan.isWakeTask(it) }
        if (open.isEmpty()) return
        channels(c)
        val tap = PendingIntent.getActivity(
            c, 51, Intent(c, MainActivity::class.java).putExtra(MainActivity.EXTRA_TAB, MainActivity.TAB_DAY),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = Nudge.text(open.map { it.title })
        val n = Notification.Builder(c, CHANNEL_NUDGE)
            .setSmallIcon(R.drawable.ic_stat)
            .setColor(c.getColor(com.walkalarm.shared.R.color.red))
            .setContentTitle(Nudge.title(LocalDateTime.now()))
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build()
        c.getSystemService(NotificationManager::class.java).notify(ID_NUDGE, n)
    }

    class Receiver : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            // Tasks are in normal storage: nothing to show before the first unlock.
            if (c.getSystemService(UserManager::class.java).isUserUnlocked) {
                when (intent.action) {
                    ACTION_BEDTIME -> bedtimeFired(c)
                    ACTION_NUDGE -> nudgeFired(c)
                }
            }
            schedule(c)
        }
    }
}
