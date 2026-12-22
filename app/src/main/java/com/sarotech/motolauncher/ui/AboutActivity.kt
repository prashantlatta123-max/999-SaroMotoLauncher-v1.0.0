package com.sarotech.motolauncher.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.sarotech.motolauncher.LauncherApp
import com.sarotech.motolauncher.R
import com.sarotech.motolauncher.data.AppRepository
import com.sarotech.motolauncher.util.ThemeHelper

class AboutActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        val prefs = LauncherApp.instance.prefs
        val renderer = LauncherApp.instance.iconRenderer
        ThemeHelper.applyAppTheme(this, prefs.loadSettings())
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_about)

        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }

        val tvDiag: TextView = findViewById(R.id.tvDiagnostics)
        fun refreshDiag() {
            val apps = AppRepository(this).getAllApps().size
            val edits = prefs.loadOverrides().size
            val cacheKb = renderer.cacheSizeKb()
            tvDiag.text = buildString {
                append("Device: ${Build.MANUFACTURER} ${Build.MODEL}\n")
                append("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n")
                append("Installed Apps: $apps\n")
                append("Per-App Overrides: $edits\n")
                append("Icon Memory Cache: ${cacheKb} KB / 20480 KB\n")
                append("Safe Mode: ${if (prefs.isSafeMode()) "ACTIVE" else "Off"}")
            }
        }
        refreshDiag()

        findViewById<Button>(R.id.btnClearCache).setOnClickListener {
            renderer.clearCache()
            Toast.makeText(this, "Icon cache cleared", Toast.LENGTH_SHORT).show()
            refreshDiag()
        }

        findViewById<Button>(R.id.btnCopyCrashLog).setOnClickListener {
            val log = LauncherApp.instance.getLastCrashLog()
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("SaroMoto Crash Log", log))
            Toast.makeText(this, "Crash log copied to clipboard", Toast.LENGTH_SHORT).show()
        }
    }
}
