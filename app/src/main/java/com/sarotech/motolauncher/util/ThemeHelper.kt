package com.sarotech.motolauncher.util

import android.app.Activity
import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Color
import android.os.BatteryManager
import android.os.Build
import android.view.View
import android.view.WindowInsetsController
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.sarotech.motolauncher.R
import com.sarotech.motolauncher.data.LauncherSettings
import java.util.Locale

object ThemeHelper {

    fun applyAppTheme(activity: Activity, settings: LauncherSettings, isHome: Boolean = false) {
        val styleRes = when {
            isHome && settings.themeMode == "LIGHT" -> R.style.Theme_SaroMoto_Home_Light
            isHome -> R.style.Theme_SaroMoto_Home
            settings.themeMode == "LIGHT" -> R.style.Theme_SaroMoto_Light
            settings.themeMode == "DARK" -> R.style.Theme_SaroMoto_Dark
            else -> R.style.Theme_SaroMoto_Amoled
        }
        activity.setTheme(styleRes)
        applyLocale(activity, settings.language)
    }

    fun applyLocale(context: Context, languageCode: String) {
        val locale = Locale(if (languageCode == "hi") "hi" else "en")
        Locale.setDefault(locale)
        val config = Configuration(context.resources.configuration)
        config.setLocale(locale)
        @Suppress("DEPRECATION")
        context.resources.updateConfiguration(config, context.resources.displayMetrics)
    }

    fun configureEdgeToEdge(activity: Activity, rootView: View, hideStatusBar: Boolean) {
        WindowCompat.setDecorFitsSystemWindows(activity.window, false)
        ViewCompat.setOnApplyWindowInsetsListener(rootView) { v, insets ->
            val sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(sysBars.left, 0, sysBars.right, sysBars.bottom)
            insets
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val ctrl = activity.window.insetsController
            if (hideStatusBar) {
                ctrl?.hide(android.view.WindowInsets.Type.statusBars())
                ctrl?.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            } else {
                ctrl?.show(android.view.WindowInsets.Type.statusBars())
            }
        }
    }

    fun extractWallpaperAccent(context: Context): Int {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                val wm = WallpaperManager.getInstance(context)
                val colors = wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
                colors?.primaryColor?.toArgb() ?: Color.parseColor("#60A5FA")
            } else {
                Color.parseColor("#60A5FA")
            }
        } catch (_: Exception) {
            Color.parseColor("#60A5FA")
        }
    }

    fun getBatteryPercent(context: Context): Int {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        return if (level >= 0 && scale > 0) (level * 100) / scale else 100
    }

    fun isBatterySaverTriggered(context: Context, settings: LauncherSettings): Boolean {
        return settings.batterySaverAuto && getBatteryPercent(context) <= 20
    }
}
