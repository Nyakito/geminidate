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
 * Opens the settings pages the alarm needs. Xiaomi pages are tried first and
 * fall back to the app's normal info page if they can't be opened.
 *
 * Intents are launched in try/catch instead of being checked with resolveActivity(),
 * which returns null for other apps' activities on Android 11+ without a <queries> block.
 */
object PhoneSetup {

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
