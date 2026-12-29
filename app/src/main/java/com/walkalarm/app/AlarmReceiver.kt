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
            if (AlarmStore(context).ringing) AlarmScheduler.scheduleTest(context, 3_000)
        }
        if (intent.action == Intent.ACTION_LOCKED_BOOT_COMPLETED || intent.action == Intent.ACTION_BOOT_COMPLETED) {
            // The stopwatch runs on the since-boot clock, which restarts at zero.
            com.walkalarm.app.tabs.StopwatchStore(context).clear()
        }
        com.walkalarm.app.timer.TimerControl.restore(context)
        // An app update stops NovaMode's service; bring its notification back.
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED && com.walkalarm.app.nova.NovaControl.isOn(context)) {
            runCatching { com.walkalarm.app.nova.NovaService.refresh(context) }
        }
    }
}
