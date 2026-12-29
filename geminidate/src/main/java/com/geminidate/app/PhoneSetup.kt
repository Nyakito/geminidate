package com.geminidate.app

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
import com.geminidate.app.reminders.TimeListener

/**
 * The settings reminders need, as in Walk Clock. Xiaomi pages are tried first
 * and fall back to the app's info page. Intents are launched in try/catch:
 * resolveActivity() can't see other apps' activities without a <queries> block.
 */
object PhoneSetup {

    enum class Item { NOTIFICATIONS, FULL_SCREEN, BATTERY, AUTOSTART, XIAOMI_LOCK_SCREEN, SUGGESTIONS }

    private const val PREFS = "setup"
    /** HyperOS's own app-ops: Autostart and Show on Lock screen. */
    private const val OP_AUTOSTART = 10008
    private const val OP_SHOW_WHEN_LOCKED = 10020

    /**
     * Whether HyperOS allows one of its own app-ops for this app, or null if it
     * can't be read (not HyperOS, or the hidden method is blocked).
     */
    private fun miuiOp(c: Context, op: Int): Boolean? = runCatching {
        val ops = c.getSystemService(android.app.AppOpsManager::class.java)
        val m = android.app.AppOpsManager::class.java.getMethod(
            "checkOpNoThrow", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, String::class.java,
        )
        (m.invoke(ops, op, android.os.Process.myUid(), c.packageName) as Int) == android.app.AppOpsManager.MODE_ALLOWED
    }.onFailure { Log.w("GeminiDate", "can't read HyperOS op $op", it) }.getOrNull()

    val isXiaomi: Boolean get() = Build.MANUFACTURER.equals("Xiaomi", ignoreCase = true)

    /** What still needs doing, most important first. Suggestions are optional and listed last. */
    fun missing(c: Context): List<Item> = buildList {
        if (!c.getSystemService(NotificationManager::class.java).areNotificationsEnabled()) add(Item.NOTIFICATIONS)
        if (Build.VERSION.SDK_INT >= 34 && !c.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()) add(Item.FULL_SCREEN)
        if (!c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)) add(Item.BATTERY)
        if (isXiaomi) {
            val prefs = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            // Without Autostart, HyperOS silently drops a reminder's alarm once it has
            // killed the app in the background. Read it where HyperOS allows; if it
            // can't be read, ask until the page has been opened once.
            if (miuiOp(c, OP_AUTOSTART) ?: prefs.getBoolean("autostart_opened", false) == false) add(Item.AUTOSTART)
            // Walk reminders open over the lock screen; HyperOS blocks that until allowed.
            // Pop-ups from the background can't be read, so that half waits for one visit.
            if (miuiOp(c, OP_SHOW_WHEN_LOCKED) == false || !prefs.getBoolean("xiaomi_perms_opened", false)) add(Item.XIAOMI_LOCK_SCREEN)
        }
        if (!listenerOn(c)) add(Item.SUGGESTIONS)
    }

    fun listenerOn(c: Context): Boolean {
        val flat = Settings.Secure.getString(c.contentResolver, "enabled_notification_listeners") ?: return false
        val me = ComponentName(c, TimeListener::class.java)
        return flat.split(':').any { ComponentName.unflattenFromString(it) == me }
    }

    fun open(a: MainActivity, item: Item) {
        when (item) {
            Item.NOTIFICATIONS -> a.askNotifications()
            Item.FULL_SCREEN -> launch(a, Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${a.packageName}")))
            Item.BATTERY -> launch(
                a,
                Intent().setComponent(ComponentName("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"))
                    .putExtra("package_name", a.packageName)
                    .putExtra("package_label", a.getString(R.string.app_name)),
            )
            Item.AUTOSTART -> {
                a.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("autostart_opened", true).apply()
                launch(a, Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")))
            }
            Item.XIAOMI_LOCK_SCREEN -> {
                a.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("xiaomi_perms_opened", true).apply()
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
            Item.SUGGESTIONS -> {
                val list = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                if (Build.VERSION.SDK_INT >= 30) launch(
                    a,
                    Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                        .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, ComponentName(a, TimeListener::class.java).flattenToString()),
                    list,
                ) else launch(a, list)
            }
        }
    }

    private fun launch(a: Activity, vararg intents: Intent) {
        for (i in intents) {
            try {
                a.startActivity(i)
                return
            } catch (e: ActivityNotFoundException) {
                Log.i("GeminiDate", "Not available: $i")
            } catch (e: SecurityException) {
                Log.i("GeminiDate", "Not allowed: $i")
            }
        }
        a.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.packageName}")))
    }
}
