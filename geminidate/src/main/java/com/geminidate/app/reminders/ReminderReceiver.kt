package com.geminidate.app.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/** Alarm fires and the Done / Snooze buttons on a reminder notification. */
class ReminderReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_FIRE = "com.geminidate.app.action.FIRE"
        const val ACTION_DONE = "com.geminidate.app.action.DONE"
        const val ACTION_SNOOZE = "com.geminidate.app.action.SNOOZE"
        const val ACTION_SUGGEST_ADD = "com.geminidate.app.action.SUGGEST_ADD"
        const val EXTRA_ID = "id"
        const val EXTRA_SNOOZE = "snooze"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_SUGGEST_ADD) {
            val o = Notifier.offerOf(intent) ?: return
            val notifyId = intent.getIntExtra(Notifier.EXTRA_S_NOTIFY, 0)
            val r = Reminders.addOffer(context, o)
            if (r != null) Notifier.confirmAdded(context, notifyId, r)
            else context.getSystemService(android.app.NotificationManager::class.java).cancel(notifyId)
            return
        }
        val id = intent.getLongExtra(EXTRA_ID, -1)
        if (id < 0) return
        when (intent.action) {
            ACTION_FIRE -> Reminders.fire(context, id, intent.getBooleanExtra(EXTRA_SNOOZE, false))
            ACTION_DONE -> Reminders.done(context, id)
            ACTION_SNOOZE -> Reminders.snooze(context, id)
            else -> Log.w("GeminiDate", "Unknown action ${intent.action}")
        }
    }
}

/**
 * Alarms are lost on reboot and go stale when the clock or time zone changes:
 * set them all again. Also runs after an app update.
 */
class SystemEventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            -> {
                ReminderScheduler.scheduleAll(context)
                com.geminidate.app.plan.PlanAlarms.schedule(context)
                // Not before the first unlock: contacts are closed until then.
                if (intent.action != Intent.ACTION_LOCKED_BOOT_COMPLETED) BirthdaySync.later(context)
            }
            // Walk Clock removed or its data cleared: it no longer has our walk
            // reminders, so set them here (or hand them over again).
            Intent.ACTION_PACKAGE_FULLY_REMOVED,
            Intent.ACTION_PACKAGE_DATA_CLEARED,
            -> if (intent.data?.schemeSpecificPart == com.walkalarm.app.core.Link.WALK_CLOCK) {
                WalkHandover.clear(context)
                ReminderScheduler.scheduleAll(context)
            }
        }
    }
}
