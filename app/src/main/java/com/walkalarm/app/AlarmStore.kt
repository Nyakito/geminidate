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

    /** True while an alarm should be ringing, so a restarted service resumes it. */
    var ringing: Boolean
        get() = prefs.getBoolean(KEY_RINGING, false)
        set(v) = prefs.edit().putBoolean(KEY_RINGING, v).commit().let { }

    /** Xiaomi pages can't be checked, so they count as done once opened. */
    var autostartOpened: Boolean
        get() = prefs.getBoolean(KEY_AUTOSTART, false)
        set(v) = prefs.edit().putBoolean(KEY_AUTOSTART, v).apply()

    var xiaomiPermsOpened: Boolean
        get() = prefs.getBoolean(KEY_XIAOMI_PERMS, false)
        set(v) = prefs.edit().putBoolean(KEY_XIAOMI_PERMS, v).apply()

    private companion object {
        const val KEY_AUTOSTART = "autostart_opened"
        const val KEY_XIAOMI_PERMS = "xiaomi_perms_opened"
        const val KEY_DAYS = "days"
        const val KEY_HOUR = "hour"
        const val KEY_MINUTE = "minute"
        const val KEY_ENABLED = "enabled"
        const val KEY_SAVED_VOLUME = "saved_volume"
        const val KEY_RINGING = "ringing"
    }
}
