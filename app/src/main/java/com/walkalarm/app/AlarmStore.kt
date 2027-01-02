package com.walkalarm.app

import android.content.Context
import android.content.SharedPreferences

/**
 * Settings kept in device-protected storage, so they can be read after a
 * reboot before the phone is first unlocked.
 */
class AlarmStore(context: Context) {

    private val prefs: SharedPreferences =
        context.createDeviceProtectedStorageContext()
            .getSharedPreferences("walk_alarm", Context.MODE_PRIVATE)

    var hour: Int
        get() = prefs.getInt(KEY_HOUR, 7)
        set(v) = prefs.edit().putInt(KEY_HOUR, v).apply()

    var minute: Int
        get() = prefs.getInt(KEY_MINUTE, 0)
        set(v) = prefs.edit().putInt(KEY_MINUTE, v).apply()

    var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, false)
        set(v) = prefs.edit().putBoolean(KEY_ENABLED, v).apply()

    /** Days the alarm rings on (see AlarmDays). Every day by default. */
    var days: Int
        get() = prefs.getInt(KEY_DAYS, com.walkalarm.app.core.AlarmDays.EVERY_DAY)
        set(v) = prefs.edit().putInt(KEY_DAYS, v).apply()

    /** Alarm-stream volume from before ringing, or -1 if none is saved. */
    var savedVolume: Int
        get() = prefs.getInt(KEY_SAVED_VOLUME, -1)
        set(v) = prefs.edit().putInt(KEY_SAVED_VOLUME, v).commit().let { }

    /**
     * When the wake alarm was last walked off (wall clock ms), until the
     * ringing screen has opened GeminiDate's morning brief for it; 0 if none.
     */
    var walkDoneAt: Long
        get() = prefs.getLong("walk_done_at", 0)
        set(v) = prefs.edit().putLong("walk_done_at", v).commit().let { }

    /** GeminiDate walk reminders to ring, one occurrence each. */
    var walkReminders: List<com.walkalarm.app.core.WalkReminder>
        get() = com.walkalarm.app.core.WalkReminders.decode(prefs.getString("walk_reminders", null))
        set(v) = prefs.edit().putString("walk_reminders", com.walkalarm.app.core.WalkReminders.encode(v)).commit().let { }

    /** The walk reminder ringing now, so a restart mid-ring can bring it back; null for the wake alarm. */
    var ringingReminder: com.walkalarm.app.core.WalkReminder?
        get() = prefs.getLong("rr_id", -1).takeIf { it > 0 }?.let {
            com.walkalarm.app.core.WalkReminder(it, prefs.getLong("rr_at", 0), prefs.getString("rr_title", "") ?: "")
        }
        set(v) = prefs.edit().putLong("rr_id", v?.id ?: -1).putLong("rr_at", v?.at ?: 0)
            .putString("rr_title", v?.title ?: "").commit().let { }

    /** True while an alarm should be ringing, so a restarted service resumes it. */
    var ringing: Boolean
        get() = prefs.getBoolean(KEY_RINGING, false)
        set(v) = prefs.edit().putBoolean(KEY_RINGING, v).commit().let { }

    /** A wake time for one date only, set from GeminiDate; null if none. */
    var wakeOnce: com.walkalarm.app.core.WakeOnce?
        get() {
            val day = prefs.getLong(KEY_ONCE_DAY, -1)
            if (day < 0) return null
            return com.walkalarm.app.core.WakeOnce(
                java.time.LocalDate.ofEpochDay(day), prefs.getInt(KEY_ONCE_HOUR, 7), prefs.getInt(KEY_ONCE_MINUTE, 0),
            )
        }
        set(v) {
            prefs.edit().apply {
                if (v == null) remove(KEY_ONCE_DAY).remove(KEY_ONCE_HOUR).remove(KEY_ONCE_MINUTE)
                else putLong(KEY_ONCE_DAY, v.date.toEpochDay()).putInt(KEY_ONCE_HOUR, v.hour).putInt(KEY_ONCE_MINUTE, v.minute)
            }.commit()
        }

    /** How the wake alarm rings and what turns it off. Walk unless changed in Settings. */
    var style: com.walkalarm.app.core.AlarmStyle
        get() = com.walkalarm.app.core.AlarmStyle.from(prefs.getString(KEY_STYLE, null))
        set(v) = prefs.edit().putString(KEY_STYLE, v.key).apply()

    /** Walk style: metres to walk. */
    var walkMetres: Int
        get() = com.walkalarm.app.core.AlarmStyle.walkMetres(prefs.getInt(KEY_WALK_METRES, 0))
        set(v) = prefs.edit().putInt(KEY_WALK_METRES, v).apply()

    /** Gentle style: snooze length, minutes. */
    var snoozeMinutes: Int
        get() = com.walkalarm.app.core.AlarmStyle.snoozeMinutes(prefs.getInt(KEY_SNOOZE_MIN, 0))
        set(v) = prefs.edit().putInt(KEY_SNOOZE_MIN, v).apply()

    /** Sums style: Difficult instead of Normal. */
    var sumsHard: Boolean
        get() = prefs.getBoolean(KEY_SUMS_HARD, false)
        set(v) = prefs.edit().putBoolean(KEY_SUMS_HARD, v).apply()

    /** Gentle style: which sound it rings with. */
    var gentleSound: com.walkalarm.app.core.GentleSound
        get() = com.walkalarm.app.core.GentleSound.from(prefs.getString(KEY_GENTLE_SOUND, null))
        set(v) = prefs.edit().putString(KEY_GENTLE_SOUND, v.key).apply()

    /** The user has picked an alarm type themselves; until then setup asks for one. */
    var styleChosen: Boolean
        get() = prefs.getBoolean(KEY_STYLE_CHOSEN, false)
        set(v) = prefs.edit().putBoolean(KEY_STYLE_CHOSEN, v).apply()

    /** When a snoozed alarm rings again (wall clock ms); 0 if none. */
    var snoozeAt: Long
        get() = prefs.getLong(KEY_SNOOZE_AT, 0)
        set(v) = prefs.edit().putLong(KEY_SNOOZE_AT, v).commit().let { }

    /** Xiaomi pages can't be checked, so they count as done once opened. */
    var autostartOpened: Boolean
        get() = prefs.getBoolean(KEY_AUTOSTART, false)
        set(v) = prefs.edit().putBoolean(KEY_AUTOSTART, v).apply()

    var xiaomiPermsOpened: Boolean
        get() = prefs.getBoolean(KEY_XIAOMI_PERMS, false)
        set(v) = prefs.edit().putBoolean(KEY_XIAOMI_PERMS, v).apply()

    private companion object {
        const val KEY_STYLE = "style"
        const val KEY_SUMS_HARD = "sums_hard"
        const val KEY_GENTLE_SOUND = "gentle_sound"
        const val KEY_STYLE_CHOSEN = "style_chosen"
        const val KEY_WALK_METRES = "walk_metres"
        const val KEY_SNOOZE_MIN = "snooze_min"
        const val KEY_SNOOZE_AT = "snooze_at"
        const val KEY_AUTOSTART = "autostart_opened"
        const val KEY_XIAOMI_PERMS = "xiaomi_perms_opened"
        const val KEY_DAYS = "days"
        const val KEY_HOUR = "hour"
        const val KEY_MINUTE = "minute"
        const val KEY_ENABLED = "enabled"
        const val KEY_SAVED_VOLUME = "saved_volume"
        const val KEY_RINGING = "ringing"
        const val KEY_ONCE_DAY = "once_day"
        const val KEY_ONCE_HOUR = "once_hour"
        const val KEY_ONCE_MINUTE = "once_minute"
    }
}
