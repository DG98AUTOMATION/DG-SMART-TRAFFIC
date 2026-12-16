package com.dgautomation.smarttraffic

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.content.Context
import android.os.Bundle

/**
 * Opt-in, on-device diagnostic bridge.
 * It only inspects notifications posted by G Navigation and never uploads content.
 */
class GNavigationNotificationProbe : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName != TARGET_PACKAGE) return
        val extras: Bundle? = sbn.notification.extras
        val title = extras?.getCharSequence("android.title")?.toString().orEmpty()
        val text = extras?.getCharSequence("android.text")?.toString().orEmpty()
        val bigText = extras?.getCharSequence("android.bigText")?.toString().orEmpty()
        val subText = extras?.getCharSequence("android.subText")?.toString().orEmpty()
        val lines = extras?.getCharSequenceArray("android.textLines")
            ?.joinToString(" | ") { it.toString() }.orEmpty()
        getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong("last_seen", System.currentTimeMillis())
            .putString("package", sbn.packageName)
            .putString("title", title)
            .putString("text", text)
            .putString("big_text", bigText)
            .putString("sub_text", subText)
            .putString("lines", lines)
            .apply()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) = Unit

    companion object {
        const val TARGET_PACKAGE = "com.gnavigation.mobile"
        const val PREFS = "gnavigation_probe_local"
    }
}
