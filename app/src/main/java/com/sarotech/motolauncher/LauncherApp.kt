package com.sarotech.motolauncher

import android.app.Application
import android.content.Context
import com.sarotech.motolauncher.data.PrefsStore
import com.sarotech.motolauncher.icons.IconRenderer
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class LauncherApp : Application() {

    lateinit var prefs: PrefsStore
        private set

    lateinit var iconRenderer: IconRenderer
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        prefs = PrefsStore(this)
        iconRenderer = IconRenderer(this, prefs)
        installCrashSafeMode()
    }

    private fun installCrashSafeMode() {
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                val logText = "[$ts] Thread: ${thread.name}\n$sw"
                File(filesDir, CRASH_LOG_FILE).writeText(logText)

                val crashPrefs = getSharedPreferences("saromoto_crash", Context.MODE_PRIVATE)
                val now = System.currentTimeMillis()
                val lastCrash = crashPrefs.getLong("last_crash_ts", 0L)
                val count = if (now - lastCrash < 15_000L) {
                    crashPrefs.getInt("crash_count", 0) + 1
                } else {
                    1
                }
                crashPrefs.edit()
                    .putLong("last_crash_ts", now)
                    .putInt("crash_count", count)
                    .apply()

                if (count >= 2) {
                    prefs.setSafeMode(true)
                    val s = prefs.loadSettings()
                    prefs.saveSettings(
                        s.copy(
                            iconPackPackage = null,
                            builtInIconStyle = "SYSTEM",
                            customFontUri = null,
                            drawerBlurMode = "FAST_TINT",
                            auraGlowIntensity = 0
                        ),
                        pushUndo = false
                    )
                }
            } catch (_: Exception) {
                // Avoid secondary crash inside crash handler
            } finally {
                defaultHandler?.uncaughtException(thread, throwable)
            }
        }
    }

    fun getLastCrashLog(): String {
        val file = File(filesDir, CRASH_LOG_FILE)
        return if (file.exists()) file.readText() else "No crash logs recorded."
    }

    companion object {
        const val CRASH_LOG_FILE = "last_crash.txt"
        lateinit var instance: LauncherApp
            private set
    }
}
