package com.geminidate.app.reminders

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.net.Uri
import android.text.format.DateFormat
import com.geminidate.app.MainActivity
import com.geminidate.app.R
import com.geminidate.app.core.Category
import com.geminidate.app.core.DayText
import com.geminidate.app.core.Reminder
import com.geminidate.app.core.Suggest
import java.time.ZoneId

/**
 * Notification channels and the reminder notification.
 *
 * Each category has its own channel with its own sound. Android fixes a
 * channel's sound when it's created, so the ids carry a version: to change a
 * sound, bump the version and delete the old channel.
 */
object Notifier {

    private const val V = "v1"
    const val CHANNEL_WALK = "walk_$V"
    const val CHANNEL_SUGGEST = "suggest_$V"

    fun channelFor(cat: Category) = "rem_${cat.name.lowercase()}_$V"

    fun soundFor(cat: Category): Int = when (cat) {
        Category.GENERAL -> R.raw.rem_general
        Category.WORK -> R.raw.rem_work
        Category.HEALTH -> R.raw.rem_health
        Category.SOCIAL -> R.raw.rem_social
        Category.ERRAND -> R.raw.rem_errand
        Category.EVENT -> R.raw.rem_event
    }

    fun nameFor(c: Context, cat: Category): String = c.getString(
        when (cat) {
            Category.GENERAL -> R.string.cat_general
            Category.WORK -> R.string.cat_work
            Category.HEALTH -> R.string.cat_health
            Category.SOCIAL -> R.string.cat_social
            Category.ERRAND -> R.string.cat_errand
            Category.EVENT -> R.string.cat_event
        }
    )

    /** Creates any missing channels. Cheap to call often. */
    fun ensureChannels(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        for (cat in Category.entries) {
            val id = channelFor(cat)
            if (nm.getNotificationChannel(id) != null) continue
            nm.createNotificationChannel(
                NotificationChannel(id, c.getString(R.string.channel_reminders, nameFor(c, cat)), NotificationManager.IMPORTANCE_HIGH).apply {
                    setSound(Uri.parse("android.resource://${c.packageName}/${soundFor(cat)}"), attrs)
                    enableVibration(true)
                    lockscreenVisibility = Notification.VISIBILITY_PRIVATE
                }
            )
        }
        if (nm.getNotificationChannel(CHANNEL_WALK) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_WALK, c.getString(R.string.channel_walk), NotificationManager.IMPORTANCE_HIGH).apply {
                    description = c.getString(R.string.channel_walk_desc)
                    setSound(null, null) // the walk service plays its own sound
                    enableVibration(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }
            )
        }
        if (nm.getNotificationChannel(CHANNEL_SUGGEST) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_SUGGEST, c.getString(R.string.channel_suggest), NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = c.getString(R.string.channel_suggest_desc)
                    setSound(null, null)
                }
            )
        }
    }

    /** The notification id for a reminder: its row id, so editing or deleting can cancel it. */
    fun idFor(reminderId: Long): Int = (reminderId % Int.MAX_VALUE).toInt() + 1000

    fun show(c: Context, r: Reminder) {
        ensureChannels(c)
        val is24 = DateFormat.is24HourFormat(c)
        val time = DayText.clock(r.time.hour, r.time.minute, is24)
        val n = Notification.Builder(c, channelFor(r.category))
            .setSmallIcon(R.drawable.ic_stat)
            .setColor(c.getColor(com.walkalarm.shared.R.color.red))
            .setContentTitle(r.title)
            .setContentText(c.getString(R.string.reminder_text, time, nameFor(c, r.category)))
            .setCategory(Notification.CATEGORY_REMINDER)
            .setWhen(r.at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
            .setShowWhen(true)
            .setAutoCancel(true)
            .setContentIntent(openApp(c, MainActivity.TAB_REMINDERS))
            .addAction(Notification.Action.Builder(null, c.getString(R.string.action_done), action(c, ReminderReceiver.ACTION_DONE, r.id)).build())
            .addAction(Notification.Action.Builder(null, c.getString(R.string.action_snooze), action(c, ReminderReceiver.ACTION_SNOOZE, r.id)).build())
            .build()
        c.getSystemService(NotificationManager::class.java).notify(idFor(r.id), n)
    }

    /** Extras that carry a suggested reminder to Add (receiver) or Edit (the panel). */
    const val EXTRA_S_TITLE = "s_title"
    const val EXTRA_S_DAY = "s_day"
    const val EXTRA_S_MINUTE = "s_minute"
    const val EXTRA_S_REPEAT = "s_repeat"
    const val EXTRA_S_NOTIFY = "s_notify"

    fun putOffer(i: Intent, o: Suggest.Offer, notifyId: Int): Intent = i
        .putExtra(EXTRA_S_TITLE, o.title)
        .putExtra(EXTRA_S_DAY, o.date.toEpochDay())
        .putExtra(EXTRA_S_MINUTE, o.time.hour * 60 + o.time.minute)
        .putExtra(EXTRA_S_REPEAT, o.repeat.name)
        .putExtra(EXTRA_S_NOTIFY, notifyId)

    /** The offer in [i], or null if it carries none. */
    fun offerOf(i: Intent): Suggest.Offer? {
        val title = i.getStringExtra(EXTRA_S_TITLE) ?: return null
        val minute = i.getIntExtra(EXTRA_S_MINUTE, -1).takeIf { it >= 0 } ?: return null
        return Suggest.Offer(
            title = title,
            date = java.time.LocalDate.ofEpochDay(i.getLongExtra(EXTRA_S_DAY, 0)),
            time = java.time.LocalTime.of(minute / 60, minute % 60),
            repeat = runCatching { com.geminidate.app.core.Repeat.valueOf(i.getStringExtra(EXTRA_S_REPEAT) ?: "") }
                .getOrDefault(com.geminidate.app.core.Repeat.NONE),
        )
    }

    /** "Add reminder? Dentist · Fri 1 Jan 15:00 · from WhatsApp", with Add and Edit. */
    fun suggest(c: Context, o: Suggest.Offer, app: String) {
        ensureChannels(c)
        val id = 5000 + ((o.title + o.date + o.time).hashCode() and 0x3FF)
        val is24 = DateFormat.is24HourFormat(c)
        val today = java.time.LocalDate.now()
        val whenText = DayText.due(o.date, today) + " " + DayText.clock(o.time.hour, o.time.minute, is24)
        val add = PendingIntent.getBroadcast(
            c, id,
            putOffer(Intent(c, ReminderReceiver::class.java).setAction(ReminderReceiver.ACTION_SUGGEST_ADD), o, id)
                .setData(Uri.parse("geminidate://suggest/$id/add")),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val edit = PendingIntent.getActivity(
            c, id,
            putOffer(Intent(c, MainActivity::class.java), o, id)
                .setData(Uri.parse("geminidate://suggest/$id/edit"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = Notification.Builder(c, CHANNEL_SUGGEST)
            .setSmallIcon(R.drawable.ic_stat)
            .setColor(c.getColor(com.walkalarm.shared.R.color.red))
            .setContentTitle(c.getString(R.string.suggest_title))
            .setContentText(c.getString(R.string.suggest_text, o.title, whenText))
            .setSubText(c.getString(R.string.suggest_from, app))
            .setContentIntent(edit)
            .setAutoCancel(true)
            // An offer about today goes stale; drop it after a day at most.
            .setTimeoutAfter(24 * 60 * 60_000L)
            .addAction(Notification.Action.Builder(null, c.getString(R.string.suggest_add), add).build())
            .addAction(Notification.Action.Builder(null, c.getString(R.string.suggest_edit), edit).build())
            .build()
        c.getSystemService(NotificationManager::class.java).notify(id, n)
    }

    /** After Add: a quiet confirmation that goes away by itself. */
    fun confirmAdded(c: Context, notifyId: Int, r: Reminder) {
        val is24 = DateFormat.is24HourFormat(c)
        val whenText = DayText.due(r.date, java.time.LocalDate.now()) + " " + DayText.clock(r.time.hour, r.time.minute, is24)
        val n = Notification.Builder(c, CHANNEL_SUGGEST)
            .setSmallIcon(R.drawable.ic_stat)
            .setColor(c.getColor(com.walkalarm.shared.R.color.red))
            .setContentTitle(c.getString(R.string.suggest_added))
            .setContentText(c.getString(R.string.suggest_text, r.title, whenText))
            .setContentIntent(openApp(c, MainActivity.TAB_REMINDERS))
            .setAutoCancel(true)
            .setTimeoutAfter(5_000)
            .build()
        c.getSystemService(NotificationManager::class.java).notify(notifyId, n)
    }

    fun cancel(c: Context, reminderId: Long) {
        c.getSystemService(NotificationManager::class.java).cancel(idFor(reminderId))
    }

    fun openApp(c: Context, tab: Int): PendingIntent =
        PendingIntent.getActivity(
            c, tab,
            Intent(c, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_TAB, tab)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun action(c: Context, act: String, id: Long): PendingIntent =
        PendingIntent.getBroadcast(
            c, 0,
            Intent(c, ReminderReceiver::class.java)
                .setAction(act)
                // Distinct data per reminder and action, so the intents don't collapse into one.
                .setData(Uri.parse("geminidate://reminder/$id/${act.substringAfterLast('.')}"))
                .putExtra(ReminderReceiver.EXTRA_ID, id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}
