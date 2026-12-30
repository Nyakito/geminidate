package com.geminidate.app.reminders

import android.content.Context
import android.os.UserManager
import android.util.Log
import com.geminidate.app.core.Reminder
import com.geminidate.app.core.ReminderLogic
import com.geminidate.app.core.Repeat
import com.geminidate.app.core.TimeParser
import com.geminidate.app.data.TaskStore
import java.time.LocalDateTime

/**
 * Everything that changes a reminder goes through here, so the stored row,
 * its alarms and its notification always agree.
 *
 * The ring path (fire) runs before the phone is first unlocked after a
 * reboot, so it only touches device-protected storage (ReminderStore).
 */
object Reminders {

    private const val TAG = "GeminiDate"
    const val SNOOZE_MINUTES = 10L

    /** A reminder's time came (or its snooze ended). */
    fun fire(c: Context, id: Long, fromSnooze: Boolean) {
        val store = ReminderStore.get(c)
        val r = store.byId(id) ?: return
        Log.i(TAG, "reminder $id rings (snooze=$fromSnooze, walk=${r.walk})")
        if (r.walk) WalkRingService.start(c, id) else Notifier.show(c, r)
        // A snooze only clears itself: the main time already moved on when it first rang.
        val next = if (fromSnooze) ReminderLogic.afterSnooze(r)
        else ReminderLogic.afterFiring(r, LocalDateTime.now(), System.currentTimeMillis())
        store.save(next)
        ReminderScheduler.schedule(c, next)
    }

    /**
     * Walk Clock started ringing walk reminder [id] at [atMs]: move it on as
     * if it had rung here (a repeating one is handed over again for its next
     * time). Walk Clock may ring late (something else was ringing, or after a
     * restart), never early, so a ring before the stored time means the
     * reminder was moved since and it's ignored; so is a deleted one, or a
     * one-off that already rang.
     */
    fun rangInWalkClock(c: Context, id: Long, atMs: Long) {
        val store = ReminderStore.get(c)
        val r = store.byId(id) ?: return
        val due = r.at.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (!r.walk || atMs + 60_000 < due || (r.repeat == Repeat.NONE && r.firedAt != null)) return
        Log.i(TAG, "reminder $id rang in Walk Clock")
        val next = ReminderLogic.afterFiring(r, LocalDateTime.now(), System.currentTimeMillis())
        store.save(next)
        ReminderScheduler.schedule(c, next)
    }

    /**
     * Done: a one-off is finished and goes away; a repeating one has already
     * moved to its next time, so only the notification goes. A reminder made
     * for a task also ticks the task.
     */
    fun done(c: Context, id: Long) {
        Notifier.cancel(c, id)
        val store = ReminderStore.get(c)
        val r = store.byId(id) ?: return
        if (r.repeat == Repeat.NONE) {
            ReminderScheduler.cancel(c, id)
            store.delete(id)
        } else if (r.snoozeUntil != null) {
            val cleared = r.copy(snoozeUntil = null)
            store.save(cleared)
            ReminderScheduler.schedule(c, cleared)
        }
        val taskId = r.taskId ?: return
        // Tasks live in normal storage, which can't be opened before the first unlock.
        if (!c.getSystemService(UserManager::class.java).isUserUnlocked) return
        val tasks = TaskStore.get(c)
        tasks.byId(taskId)?.let { if (!it.isDone) onTaskCompleted(c, taskId, tasks.complete(it)) }
    }

    /**
     * A task was ticked. Its one-off reminder is no longer needed; a repeating
     * one follows the task to its next occurrence ([nextTaskId]).
     */
    fun onTaskCompleted(c: Context, taskId: Long, nextTaskId: Long?) {
        val store = ReminderStore.get(c)
        for (r in forTask(c, taskId)) {
            when {
                r.repeat != Repeat.NONE && nextTaskId != null -> store.save(r.copy(taskId = nextTaskId))
                r.repeat == Repeat.NONE -> delete(c, r.id)
            }
        }
    }

    fun snooze(c: Context, id: Long) {
        Notifier.cancel(c, id)
        val store = ReminderStore.get(c)
        val r = store.byId(id) ?: return
        val s = r.copy(snoozeUntil = System.currentTimeMillis() + SNOOZE_MINUTES * 60_000)
        store.save(s)
        ReminderScheduler.schedule(c, s)
    }

    /** Adds or updates a reminder from the panel. */
    fun save(c: Context, r: Reminder): Reminder {
        val id = ReminderStore.get(c).save(r)
        val saved = r.copy(id = id)
        Notifier.cancel(c, id)
        ReminderScheduler.schedule(c, saved)
        return saved
    }

    fun delete(c: Context, id: Long) {
        // A contact's birthday you delete here stays deleted.
        ReminderStore.get(c).byId(id)?.let { BirthdaySync.skip(c, it) }
        ReminderScheduler.cancel(c, id)
        Notifier.cancel(c, id)
        ReminderStore.get(c).delete(id)
    }

    /** Reminders made for [taskId] (quick add), e.g. to drop them with the task. */
    fun forTask(c: Context, taskId: Long): List<Reminder> =
        ReminderStore.get(c).all().filter { it.taskId == taskId }

    /** Add from a notification's suggestion, as offered. Null if its time has passed since. */
    fun addOffer(c: Context, o: com.geminidate.app.core.Suggest.Offer): Reminder? {
        val date = ReminderLogic.resolve(o.date, o.time, o.repeat, LocalDateTime.now()) ?: return null
        return save(
            c,
            Reminder(title = o.title, date = date, time = o.time, repeat = o.repeat, category = ReminderLogic.guessCategory(o.title)),
        )
    }

    /**
     * Quick add typed a time ("dentist fri 3pm"): ring then, linked to the task.
     * Returns null when there's no time, or a one-off time already passed.
     */
    fun addFromQuickAdd(c: Context, title: String, p: TimeParser.Result, taskId: Long? = null): Reminder? {
        val time = p.time ?: return null
        val date = ReminderLogic.resolve(p.date, time, p.repeat, LocalDateTime.now()) ?: return null
        return save(
            c,
            Reminder(
                title = title,
                date = date,
                time = time,
                repeat = p.repeat,
                category = ReminderLogic.guessCategory(title),
                taskId = taskId,
            ),
        )
    }
}
