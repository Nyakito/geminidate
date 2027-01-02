package com.walkalarm.app

import android.app.Activity
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.util.Log

/**
 * What the alarm needs from the phone, as [steps], and the settings pages that
 * allow each one. The app opens only once every step is done (see SetupActivity).
 * Xiaomi steps show only on Xiaomi, Redmi and POCO phones.
 *
 * Opens the settings pages the alarm needs. Xiaomi pages are tried first and
 * fall back to the app's normal info page if they can't be opened.
 *
 * Intents are launched in try/catch instead of being checked with resolveActivity(),
 * which returns null for other apps' activities on Android 11+ without a <queries> block.
 */
object PhoneSetup {

    enum class Step(val title: Int, val why: Int, val art: List<String>, val checkable: Boolean) {
        NOTIFICATIONS(R.string.setup_notifications, R.string.setup_notifications_why, com.walkalarm.app.ui.DotArt.BELL, true),
        FULL_SCREEN(R.string.setup_fullscreen, R.string.setup_fullscreen_why, com.walkalarm.app.ui.DotArt.SCREEN, true),
        EXACT(R.string.setup_exact, R.string.setup_exact_why, com.walkalarm.app.ui.DotArt.CLOCK_CHECK, true),
        OVERLAY(R.string.setup_overlay, R.string.setup_overlay_why, com.walkalarm.app.ui.DotArt.LAYERS, true),
        BATTERY(R.string.setup_battery, R.string.setup_battery_why, com.walkalarm.app.ui.DotArt.BATTERY, true),
        AUTOSTART(R.string.setup_autostart, R.string.setup_autostart_why, com.walkalarm.app.ui.DotArt.POWER, false),
        XIAOMI(R.string.setup_xiaomi, R.string.setup_xiaomi_why, com.walkalarm.app.ui.DotArt.LOCK, false),
    }

    /** Xiaomi, Redmi and POCO phones (MIUI / HyperOS), which hide alarms without extra pages. */
    val isXiaomi: Boolean by lazy {
        listOf(Build.MANUFACTURER, Build.BRAND).any { it.lowercase() in setOf("xiaomi", "redmi", "poco") }
    }

    /** The steps that apply to this phone, in order. */
    fun steps(c: Context): List<Step> = Step.entries.filter { step ->
        when (step) {
            Step.FULL_SCREEN -> Build.VERSION.SDK_INT >= 34
            // USE_EXACT_ALARM covers 33+; on 31-32 the user can take exact alarms away.
            Step.EXACT -> Build.VERSION.SDK_INT in 31..32
            Step.AUTOSTART, Step.XIAOMI -> isXiaomi
            // Android Go phones (10 and newer) can't grant this at all, so it can't be asked for.
            Step.OVERLAY -> !(Build.VERSION.SDK_INT >= 29 && c.getSystemService(android.app.ActivityManager::class.java).isLowRamDevice)
            else -> true
        }
    }

    fun isDone(c: Context, step: Step, store: AlarmStore = AlarmStore(c)): Boolean = when (step) {
        Step.NOTIFICATIONS -> notificationsOk(c)
        Step.FULL_SCREEN -> fullScreenOk(c) != false
        Step.EXACT -> Build.VERSION.SDK_INT < 31 || c.getSystemService(android.app.AlarmManager::class.java).canScheduleExactAlarms()
        Step.OVERLAY -> Settings.canDrawOverlays(c)
        Step.BATTERY -> batteryOk(c)
        // These pages can't be checked, so they count as done once opened.
        Step.AUTOSTART -> store.autostartOpened
        Step.XIAOMI -> store.xiaomiPermsOpened
    }

    /** The steps still to do on this phone. */
    fun pending(c: Context): List<Step> {
        val store = AlarmStore(c)
        return steps(c).filter { !isDone(c, it, store) }
    }

    fun allDone(c: Context): Boolean = pending(c).isEmpty()

    /**
     * Opens what allows [step]. Notifications are asked for in [Activity.requestPermissions]
     * by the caller first; this is the settings page behind it.
     */
    fun open(a: Activity, step: Step) {
        when (step) {
            Step.NOTIFICATIONS -> openNotificationSettings(a)
            Step.FULL_SCREEN -> openFullScreenSettings(a)
            Step.EXACT -> if (Build.VERSION.SDK_INT >= 31) {
                launch(a, Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${a.packageName}")))
            }
            Step.OVERLAY -> launch(a, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${a.packageName}")))
            Step.BATTERY -> if (isXiaomi) openBattery(a) else requestBattery(a)
            Step.AUTOSTART -> {
                AlarmStore(a).autostartOpened = true
                openAutostart(a)
            }
            Step.XIAOMI -> {
                AlarmStore(a).xiaomiPermsOpened = true
                openXiaomiPermissions(a)
            }
        }
    }

    /** The system's own "Stop optimising battery usage?" question, then the list if that's not offered. */
    @android.annotation.SuppressLint("BatteryLife") // an alarm clock is an allowed use
    private fun requestBattery(a: Activity) {
        launch(
            a,
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${a.packageName}")),
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
        )
    }

    /** null means Android can't tell us. */
    fun notificationsOk(c: Context): Boolean =
        c.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    fun fullScreenOk(c: Context): Boolean? =
        if (Build.VERSION.SDK_INT >= 34) c.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
        else true

    fun batteryOk(c: Context): Boolean =
        c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)

    fun openNotificationSettings(a: Activity) {
        launch(
            a,
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, a.packageName),
        )
    }

    fun openFullScreenSettings(a: Activity) {
        if (Build.VERSION.SDK_INT >= 34) {
            launch(
                a,
                Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${a.packageName}")),
            )
        } else {
            openNotificationSettings(a)
        }
    }

    fun openAutostart(a: Activity) {
        launch(
            a,
            Intent().setComponent(
                ComponentName(
                    "com.miui.securitycenter",
                    "com.miui.permcenter.autostart.AutoStartManagementActivity",
                ),
            ),
        )
    }

    /** Xiaomi "Other permissions": Show on Lock screen, and pop-up windows from the background. */
    fun openXiaomiPermissions(a: Activity) {
        launch(
            a,
            Intent("miui.intent.action.APP_PERM_EDITOR")
                .setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
                .putExtra("extra_pkgname", a.packageName),
            Intent("miui.intent.action.APP_PERM_EDITOR")
                .setPackage("com.miui.securitycenter")
                .putExtra("extra_pkgname", a.packageName),
        )
    }

    /** Battery saver: "No restrictions". */
    fun openBattery(a: Activity) {
        launch(
            a,
            Intent()
                .setComponent(ComponentName("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"))
                .putExtra("package_name", a.packageName)
                .putExtra("package_label", a.getString(R.string.app_name)),
        )
    }

    /** Tries each intent in turn, then the app info page. */
    private fun launch(a: Activity, vararg intents: Intent) {
        for (i in intents) {
            try {
                a.startActivity(i)
                return
            } catch (e: ActivityNotFoundException) {
                Log.i("WalkAlarm", "Not available: $i")
            } catch (e: SecurityException) {
                Log.i("WalkAlarm", "Not allowed: $i")
            }
        }
        a.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.packageName}")),
        )
    }
}
