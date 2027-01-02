package com.walkalarm.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Fired by AlarmManager. Starts the ringing service and sets the next day's alarm. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            AlarmScheduler.ACTION_DAILY -> {
                AlarmScheduler.scheduleDaily(context)
                AlarmService.start(context)
            }
            AlarmScheduler.ACTION_TEST -> AlarmService.start(context)
            AlarmScheduler.ACTION_SNOOZE -> {
                AlarmStore(context).snoozeAt = 0
                AlarmService.start(context)
            }
            AlarmScheduler.ACTION_REMINDER -> {
                val id = intent.getLongExtra(AlarmScheduler.EXTRA_REMINDER_ID, -1)
                // Gone if GeminiDate cancelled it after the alarm was set.
                val r = AlarmStore(context).walkReminders.firstOrNull { it.id == id } ?: return
                AlarmService.startReminder(context, r)
            }
        }
    }
}

/** Re-schedules the wake alarm and timer after reboot, app update, clock change or time zone change. */
class SystemEventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AlarmScheduler.scheduleDaily(context)
        // If the phone restarted (or the app was reinstalled) mid-alarm, keep ringing.
        // Android 15 doesn't allow a media-playback service to start from a boot
        // broadcast, so go through an alarm.
        if (intent.action == Intent.ACTION_LOCKED_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            val store = AlarmStore(context)
            val ringingReminder = store.ringingReminder
            if (store.ringing && ringingReminder != null) {
                // A walk reminder was ringing: ring it again, as a reminder. Both boot
                // broadcasts come here; the service drops a repeat of the one it rings.
                store.walkReminders = com.walkalarm.app.core.WalkReminders.put(
                    store.walkReminders, ringingReminder.copy(at = System.currentTimeMillis() + 3_000),
                )
            } else if (store.ringing) {
                AlarmScheduler.scheduleTest(context, 3_000)
            }
        }
        if (intent.action == Intent.ACTION_LOCKED_BOOT_COMPLETED || intent.action == Intent.ACTION_BOOT_COMPLETED) {
            // Walk reminders missed while the phone was off ring once, a few seconds apart.
            val store = AlarmStore(context)
            val now = System.currentTimeMillis()
            val split = com.walkalarm.app.core.WalkReminders.afterRestart(store.walkReminders, now)
            store.walkReminders = split.keep + split.ring.mapIndexed { i, r -> r.copy(at = now + 5_000 + i * 2_000L) }
            // The stopwatch runs on the since-boot clock, which restarts at zero.
            com.walkalarm.app.tabs.StopwatchStore(context).clear()
        }
        AlarmScheduler.scheduleReminders(context)
        // A snooze still to come: alarms are dropped on reboot, so set it again.
        AlarmStore(context).snoozeAt.let { at ->
            val left = at - System.currentTimeMillis()
            if (at > 0) AlarmScheduler.scheduleSnooze(context, if (left > 0) ((left + 59_999) / 60_000).toInt() else 0)
        }
        com.walkalarm.app.timer.TimerControl.restore(context)
        // An app update stops NovaMode's service; bring its notification back.
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED && com.walkalarm.app.nova.NovaControl.isOn(context)) {
            runCatching { com.walkalarm.app.nova.NovaService.refresh(context) }
        }
    }
}
