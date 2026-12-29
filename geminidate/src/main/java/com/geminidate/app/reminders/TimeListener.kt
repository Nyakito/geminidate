package com.geminidate.app.reminders

import android.app.Notification
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.geminidate.app.core.Suggest
import java.time.LocalDateTime

/**
 * Reads other apps' notifications, only to notice times in them ("dentist
 * Friday 3pm") and offer a reminder. Off until the user allows notification
 * access in Settings. Nothing is stored except a short list of message keys
 * already offered, and nothing leaves the phone.
 */
class TimeListener : NotificationListenerService() {

    companion object {
        private const val TAG = "GeminiDate"
        private const val KEEP_KEYS = 100
        /** Never read: ourselves, Walk Clock, and the system. */
        private val SKIP_PACKAGES = setOf("com.walkalarm.app", "android", "com.android.systemui")
        private val SKIP_CATEGORIES = setOf(
            Notification.CATEGORY_CALL, Notification.CATEGORY_ALARM, Notification.CATEGORY_TRANSPORT,
            Notification.CATEGORY_PROGRESS, Notification.CATEGORY_SERVICE, Notification.CATEGORY_SYSTEM,
            Notification.CATEGORY_NAVIGATION, Notification.CATEGORY_STOPWATCH, Notification.CATEGORY_STATUS,
        )
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        try {
            check(sbn)
        } catch (e: Exception) {
            // Another app's odd notification must never crash the listener.
            Log.w(TAG, "skipped a notification", e)
        }
    }

    private fun check(sbn: StatusBarNotification) {
        val pkg = sbn.packageName
        if (pkg == packageName || pkg in SKIP_PACKAGES) return
        val n = sbn.notification
        if (sbn.isOngoing || n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (n.category in SKIP_CATEGORIES) return
        val extras = n.extras ?: return
        if (extras.getString(Notification.EXTRA_TEMPLATE)?.contains("MediaStyle") == true) return

        val from = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString() ?: return
        val offer = Suggest.offer(from, text, LocalDateTime.now()) ?: return
        if (!firstTime(Suggest.key(pkg, text))) return

        val app = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault(pkg)
        Log.i(TAG, "offering a reminder from $pkg")
        Notifier.suggest(this, offer, app)
    }

    /** True the first time a message is seen; apps often post the same one again. */
    private fun firstTime(key: String): Boolean {
        val prefs = getSharedPreferences("suggest", Context.MODE_PRIVATE)
        val seen = (prefs.getString("seen", "") ?: "").split('\n').filter { it.isNotEmpty() }
        if (key in seen) return false
        prefs.edit().putString("seen", (listOf(key) + seen).take(KEEP_KEYS).joinToString("\n")).apply()
        return true
    }
}
