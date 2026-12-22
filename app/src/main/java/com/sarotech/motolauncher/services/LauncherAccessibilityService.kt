package com.sarotech.motolauncher.services

import android.accessibilityservice.AccessibilityService
import android.os.Build
import android.view.accessibility.AccessibilityEvent
import java.lang.ref.WeakReference

class LauncherAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instanceRef = WeakReference(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Lightweight: only used for explicit user gestures
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        instanceRef = null
        super.onDestroy()
    }

    companion object {
        private var instanceRef: WeakReference<LauncherAccessibilityService>? = null

        fun isRunning(): Boolean = instanceRef?.get() != null

        fun lockScreen(): Boolean {
            val svc = instanceRef?.get() ?: return false
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                svc.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
            } else {
                false
            }
        }

        fun expandNotifications(): Boolean {
            val svc = instanceRef?.get() ?: return false
            return svc.performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
        }
    }
}
