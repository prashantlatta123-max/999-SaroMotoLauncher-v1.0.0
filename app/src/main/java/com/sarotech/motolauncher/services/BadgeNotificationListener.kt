package com.sarotech.motolauncher.services

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.util.concurrent.ConcurrentHashMap

class BadgeNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        refreshAllCounts()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        refreshAllCounts()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        refreshAllCounts()
    }

    private fun refreshAllCounts() {
        try {
            val active = activeNotifications ?: return
            val map = HashMap<String, Int>()
            active.forEach { n ->
                if (!n.isOngoing) {
                    val pkg = n.packageName
                    map[pkg] = (map[pkg] ?: 0) + 1
                }
            }
            counts.clear()
            counts.putAll(map)
            onCountsUpdated?.invoke()
        } catch (_: Exception) {
            // Ignore transient system IPC errors
        }
    }

    companion object {
        private val counts = ConcurrentHashMap<String, Int>()
        var onCountsUpdated: (() -> Unit)? = null

        fun getCount(pkg: String): Int = counts[pkg] ?: 0
    }
}
