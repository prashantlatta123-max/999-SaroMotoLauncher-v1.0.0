package com.sarotech.motolauncher.util

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

object HapticsHelper {

    fun perform(context: Context, level: String) {
        if (level == "OFF") return
        try {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator?.hasVibrator() != true) return
            val ms = if (level == "CRISP") 18L else 8L
            val amp = if (level == "CRISP") 140 else 65
            vibrator.vibrate(VibrationEffect.createOneShot(ms, amp))
        } catch (_: Exception) {
            // Safe ignore
        }
    }
}
