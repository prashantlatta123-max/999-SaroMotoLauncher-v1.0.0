package com.sarotech.motolauncher.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.sarotech.motolauncher.LauncherApp
import com.sarotech.motolauncher.R
import com.sarotech.motolauncher.data.AppRepository
import com.sarotech.motolauncher.data.LauncherSettings
import com.sarotech.motolauncher.data.SavedProfile
import com.sarotech.motolauncher.icons.IconShapeHelper
import com.sarotech.motolauncher.ui.adapters.SettingRow
import com.sarotech.motolauncher.ui.adapters.SettingsAdapter
import com.sarotech.motolauncher.ui.dialogs.GradientWallpaperDialog
import com.sarotech.motolauncher.util.ThemeHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class SettingsSubActivity : AppCompatActivity() {

    private val prefs get() = LauncherApp.instance.prefs
    private val renderer get() = LauncherApp.instance.iconRenderer
    private lateinit var section: String
    private lateinit var adapter: SettingsAdapter
    private lateinit var previewCard: LinearLayout
    private var previewIcons: List<ImageView> = emptyList()

    private val exportJsonLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            try {
                contentResolver.openOutputStream(uri)?.use { it.write(prefs.exportBackupJson().toByteArray(Charsets.UTF_8)) }
                Toast.makeText(this, "Backup exported", Toast.LENGTH_SHORT).show()
            } catch (_: Exception) {
                Toast.makeText(this, "Export failed", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val importJsonLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                val json = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: return@registerForActivityResult
                if (prefs.importBackupJson(json)) {
                    renderer.clearCache()
                    Toast.makeText(this, "Backup restored", Toast.LENGTH_SHORT).show()
                    rebuild()
                } else {
                    Toast.makeText(this, "Invalid backup file", Toast.LENGTH_SHORT).show()
                }
            } catch (_: Exception) {
                Toast.makeText(this, "Import failed", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val fontPickerLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                val dir = File(filesDir, "fonts").apply { mkdirs() }
                val outFile = File(dir, "custom.ttf")
                contentResolver.openInputStream(uri)?.use { inp ->
                    outFile.outputStream().use { out -> inp.copyTo(out) }
                }
                // Validate font before saving so launcher can never crash-loop
                Typeface.createFromFile(outFile)
                updateSettings(prefs.loadSettings().copy(customFontUri = outFile.absolutePath))
                Toast.makeText(this, "Custom font applied", Toast.LENGTH_SHORT).show()
            } catch (_: Exception) {
                Toast.makeText(this, "Unsupported or corrupted font file", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeHelper.applyAppTheme(this, prefs.loadSettings())
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings_sub)

        section = intent.getStringExtra(EXTRA_SECTION) ?: "LOOK"
        findViewById<TextView>(R.id.tvSubTitle).text = intent.getStringExtra(EXTRA_TITLE) ?: getString(R.string.settings_title)
        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }

        previewCard = findViewById(R.id.iconPreviewCard)
        previewIcons = listOf(
            findViewById(R.id.ivPrev1),
            findViewById(R.id.ivPrev2),
            findViewById(R.id.ivPrev3),
            findViewById(R.id.ivPrev4)
        )

        val rv: RecyclerView = findViewById(R.id.subSettingsRecycler)
        rv.layoutManager = LinearLayoutManager(this)
        adapter = SettingsAdapter()
        rv.adapter = adapter

        rebuild()
    }

    private fun updateSettings(next: LauncherSettings, clearIcons: Boolean = false, recreateSelf: Boolean = false) {
        prefs.saveSettings(next)
        if (clearIcons) renderer.clearCache()
        if (recreateSelf) {
            recreate()
        } else {
            rebuild()
        }
    }

    private fun updateIconPreview(s: LauncherSettings) {
        if (section != "ICONS") {
            previewCard.visibility = View.GONE
            return
        }
        previewCard.visibility = View.VISIBLE
        lifecycleScope.launch {
            val sample = withContext(Dispatchers.Default) {
                AppRepository(this@SettingsSubActivity).getAllApps().take(4)
            }
            sample.forEachIndexed { idx, entry ->
                if (idx < previewIcons.size) {
                    val bmp = renderer.loadIconForPreview(entry, s)
                    previewIcons[idx].setImageBitmap(bmp)
                }
            }
        }
    }

    private fun rebuild() {
        val s = prefs.loadSettings()
        updateIconPreview(s)

        val rows: List<SettingRow> = when (section) {
            "LOOK" -> listOf(
                SettingRow.Header("Theme"),
                choiceRow(R.drawable.ic_theme, "Theme Mode", s.themeMode, listOf("LIGHT", "DARK", "AMOLED")) {
                    updateSettings(s.copy(themeMode = it), recreateSelf = true)
                },
                SettingRow.Action(R.drawable.ic_wallpaper, "Minimal Gradient Wallpaper", "Generate & apply flat AMOLED wallpaper") {
                    GradientWallpaperDialog.show(this)
                },
                SettingRow.Slider("Dark Mode Wallpaper Dim", 0, 60, s.wallpaperDimPercent, "%", {}) {
                    updateSettings(s.copy(wallpaperDimPercent = it))
                },
                SettingRow.Toggle(R.drawable.ic_home, "Hide Status Bar", "Minimal distraction-free top bar", s.hideStatusBar) {
                    updateSettings(s.copy(hideStatusBar = it))
                },
                SettingRow.Toggle(R.drawable.ic_smart, "Focus Mode", "Hide paused apps across drawer & home", s.focusMode) {
                    updateSettings(s.copy(focusMode = it))
                },
                SettingRow.Header("Saved Profiles"),
                SettingRow.Action(R.drawable.ic_add, "Save Current Look as Profile", "Snapshot theme, icons & layout") {
                    val input = EditText(this).apply { hint = "e.g., Night AMOLED" }
                    MaterialAlertDialogBuilder(this)
                        .setTitle("Save Profile")
                        .setView(input)
                        .setPositiveButton("Save") { _, _ ->
                            val name = input.text.toString().trim().ifEmpty { "Profile ${prefs.loadProfiles().size + 1}" }
                            val list = prefs.loadProfiles()
                            list.add(SavedProfile(name, s))
                            prefs.saveProfiles(list)
                            Toast.makeText(this, "Saved: $name", Toast.LENGTH_SHORT).show()
                        }
                        .setNegativeButton("Cancel", null)
                        .show()
                },
                SettingRow.Action(R.drawable.ic_theme, "Apply Saved Profile", "${prefs.loadProfiles().size} saved") {
                    val profiles = prefs.loadProfiles()
                    if (profiles.isEmpty()) {
                        Toast.makeText(this, "No saved profiles yet", Toast.LENGTH_SHORT).show()
                    } else {
                        MaterialAlertDialogBuilder(this)
                            .setTitle("Apply Profile")
                            .setItems(profiles.map { it.name }.toTypedArray()) { _, idx ->
                                updateSettings(profiles[idx].settings, clearIcons = true, recreateSelf = true)
                            }
                            .show()
                    }
                }
            )

            "ICONS" -> listOf(
                SettingRow.Header("Individual Apps"),
                SettingRow.Action(R.drawable.ic_edit, getString(R.string.edit_individual_apps), "Custom icon, label, shape, size, hide & lock") {
                    startActivity(Intent(this, AppManagerActivity::class.java))
                },
                SettingRow.Header("Global Icon Source"),
                SettingRow.Action(R.drawable.ic_icons, "Third-Party Icon Pack", s.iconPackPackage ?: "System Default") {
                    val packs = renderer.packParser.getInstalledIconPacks()
                    val names = (listOf("System Default") + packs.map { it.label }).toTypedArray()
                    MaterialAlertDialogBuilder(this)
                        .setTitle("Select Icon Pack")
                        .setItems(names) { _, idx ->
                            val pkg = if (idx == 0) null else packs[idx - 1].packageName
                            updateSettings(s.copy(iconPackPackage = pkg), clearIcons = true)
                        }
                        .show()
                },
                choiceRow(R.drawable.ic_smart, "Built-in Icon Style", s.builtInIconStyle, listOf("SYSTEM", "MONO", "AURA_GLOW", "GLASS", "NEOMORPH")) {
                    updateSettings(s.copy(builtInIconStyle = it), clearIcons = true)
                },
                choiceRow(R.drawable.ic_icons, "Global Icon Shape", s.iconShape, IconShapeHelper.ALL_SHAPES) {
                    updateSettings(s.copy(iconShape = it), clearIcons = true)
                },
                SettingRow.Slider("Custom Corner Radius", 0, 50, s.cornerRadiusPercent, "%", {
                    updateIconPreview(s.copy(cornerRadiusPercent = it, iconShape = "CUSTOM"))
                }) {
                    updateSettings(s.copy(cornerRadiusPercent = it), clearIcons = true)
                },
                SettingRow.Slider("Inner Icon Zoom", 70, 125, (s.innerIconZoom * 100).toInt(), "%", {
                    updateIconPreview(s.copy(innerIconZoom = it / 100f))
                }) {
                    updateSettings(s.copy(innerIconZoom = it / 100f), clearIcons = true)
                },
                SettingRow.Toggle(R.drawable.ic_icons, "Mask Unthemed Apps", "Apply uniform plate & shape to legacy icons", s.maskUnthemedApps) {
                    updateSettings(s.copy(maskUnthemedApps = it), clearIcons = true)
                },
                choiceRow(R.drawable.ic_theme, "Unthemed Backplate", s.unthemedBackplate, listOf("AUTO", "BLACK", "WHITE", "GLASS")) {
                    updateSettings(s.copy(unthemedBackplate = it), clearIcons = true)
                },
                SettingRow.Slider("Edge Stroke Border", 0, 4, s.borderWidthDp, "dp", {
                    updateIconPreview(s.copy(borderWidthDp = it))
                }) {
                    updateSettings(s.copy(borderWidthDp = it), clearIcons = true)
                },
                SettingRow.Slider("Aura Glow Intensity", 0, 100, s.auraGlowIntensity, "%", {
                    updateIconPreview(s.copy(auraGlowIntensity = it))
                }) {
                    updateSettings(s.copy(auraGlowIntensity = it), clearIcons = true)
                },
                choiceRow(R.drawable.ic_theme, "Themed Tint (Android 12)", s.themedTintMode, listOf("OFF", "MATERIAL_YOU", "ACCENT", "GREYSCALE")) {
                    updateSettings(s.copy(themedTintMode = it), clearIcons = true)
                },
                SettingRow.Toggle(R.drawable.ic_smart, "Dynamic Calendar Date", "Show live day number on calendar icon", s.dynamicCalendar) {
                    updateSettings(s.copy(dynamicCalendar = it), clearIcons = true)
                },
                SettingRow.Header("Icon Size & Opacity"),
                SettingRow.Slider("Home Icon Size", 60, 140, (s.homeIconScale * 100).toInt(), "%", {}) {
                    updateSettings(s.copy(homeIconScale = it / 100f))
                },
                SettingRow.Slider("Dock Icon Size", 60, 140, (s.dockIconScale * 100).toInt(), "%", {}) {
                    updateSettings(s.copy(dockIconScale = it / 100f))
                },
                SettingRow.Slider("Drawer Icon Size", 60, 140, (s.drawerIconScale * 100).toInt(), "%", {}) {
                    updateSettings(s.copy(drawerIconScale = it / 100f))
                },
                SettingRow.Slider("Folder Icon Size", 60, 120, (s.folderIconScale * 100).toInt(), "%", {}) {
                    updateSettings(s.copy(folderIconScale = it / 100f))
                },
                SettingRow.Slider("Global Icon Opacity", 25, 100, s.iconAlphaPercent, "%", {
                    updateIconPreview(s.copy(iconAlphaPercent = it))
                }) {
                    updateSettings(s.copy(iconAlphaPercent = it), clearIcons = true)
                },
                SettingRow.Header("Labels & Typography"),
                SettingRow.Toggle(R.drawable.ic_home, "Show Home Labels", "Show app names on home pages", s.showHomeLabels) {
                    updateSettings(s.copy(showHomeLabels = it))
                },
                SettingRow.Toggle(R.drawable.ic_home, "Show Dock Labels", "Show app names inside dock", s.showDockLabels) {
                    updateSettings(s.copy(showDockLabels = it))
                },
                SettingRow.Toggle(R.drawable.ic_drawer, "Show Drawer Labels", "Show app names in app drawer", s.showDrawerLabels) {
                    updateSettings(s.copy(showDrawerLabels = it))
                },
                SettingRow.Slider("Label Font Size", 8, 18, s.labelSizeSp.toInt(), "sp", {}) {
                    updateSettings(s.copy(labelSizeSp = it.toFloat()))
                },
                SettingRow.Toggle(R.drawable.ic_edit, "Uppercase Labels", "Display labels in capital letters", s.labelUppercase) {
                    updateSettings(s.copy(labelUppercase = it))
                },
                SettingRow.Action(R.drawable.ic_edit, "Import Custom Font (.ttf / .otf)", if (s.customFontUri != null) "Custom font active" else "System default") {
                    fontPickerLauncher.launch(arrayOf("font/ttf", "font/otf", "application/x-font-ttf", "application/octet-stream"))
                },
                SettingRow.Header("Reset Icons"),
                SettingRow.Action(R.drawable.ic_reset, "Reset Global Icon Settings", "Restore shapes, sizes & styles (keeps layout)") {
                    prefs.resetIconsOnly()
                    renderer.clearCache()
                    Toast.makeText(this, "Icons reset to default", Toast.LENGTH_SHORT).show()
                    rebuild()
                },
                SettingRow.Action(R.drawable.ic_delete, "Reset All Per-App Edits", "Clear custom names, icons & overrides") {
                    prefs.clearAllOverrides()
                    renderer.clearCache()
                    Toast.makeText(this, "All per-app edits cleared", Toast.LENGTH_SHORT).show()
                    rebuild()
                }
            )

            "HOME" -> listOf(
                SettingRow.Slider("Home Columns", 4, 6, s.homeCols, "", {}) { updateSettings(s.copy(homeCols = it)) },
                SettingRow.Slider("Home Pages", 1, 5, s.homePageCount, "", {}) { updateSettings(s.copy(homePageCount = it)) },
                SettingRow.Slider("Default Home Page (0-based)", 0, (s.homePageCount - 1).coerceAtLeast(0), s.defaultHomePage.coerceAtMost(s.homePageCount - 1), "", {}) {
                    updateSettings(s.copy(defaultHomePage = it))
                },
                SettingRow.Toggle(R.drawable.ic_lock, "Lock Home Layout", "Prevent accidental moves or changes", s.lockHomeLayout) {
                    updateSettings(s.copy(lockHomeLayout = it))
                },
                SettingRow.Toggle(R.drawable.ic_widgets, "Show Moto Clock Widget", "Minimal ring clock + battery on main page", s.showMotoClock) {
                    updateSettings(s.copy(showMotoClock = it))
                },
                SettingRow.Toggle(R.drawable.ic_smart, "Show At a Glance Strip", "Date & battery summary at top", s.showAtAGlance) {
                    updateSettings(s.copy(showAtAGlance = it))
                },
                SettingRow.Toggle(R.drawable.ic_home, "Show Smart Dock", "Toggle bottom dock bar", s.showDock) {
                    updateSettings(s.copy(showDock = it))
                },
                SettingRow.Slider("Dock Icon Count", 4, 7, s.dockCount, "", {}) { updateSettings(s.copy(dockCount = it)) },
                SettingRow.Slider("Dock Background Opacity", 0, 100, s.dockBgAlphaPercent, "%", {}) { updateSettings(s.copy(dockBgAlphaPercent = it)) },
                SettingRow.Toggle(R.drawable.ic_search, "Show Home Search Bar", "Bottom pill search bar", s.showHomeSearchBar) {
                    updateSettings(s.copy(showHomeSearchBar = it))
                },
                choiceRow(R.drawable.ic_speed, "Page Transition", s.pageTransition, listOf("SLIDE", "FADE", "DEPTH", "CUBE")) {
                    updateSettings(s.copy(pageTransition = it))
                },
                choiceRow(R.drawable.ic_speed, "Animation Speed", s.launchAnimSpeed, listOf("INSTANT", "FAST", "NORMAL")) {
                    updateSettings(s.copy(launchAnimSpeed = it))
                },
                SettingRow.Toggle(R.drawable.ic_home, "Allow Home Auto-Rotate", "Rotate home screen in landscape", s.autoRotateHome) {
                    updateSettings(s.copy(autoRotateHome = it))
                },
                SettingRow.Action(R.drawable.ic_reset, "Clean Orphan Shortcuts", "Remove uninstalled apps from home & dock") {
                    val installed = AppRepository(this).getAllApps(true).map { it.packageName }.toSet()
                    prefs.saveDockPackages(prefs.loadDockPackages().filter { installed.contains(it) })
                    prefs.saveHomePlacements(prefs.loadHomePlacements().filter { it.type == "FOLDER" || installed.contains(it.packageName) })
                    Toast.makeText(this, "Orphan shortcuts cleaned", Toast.LENGTH_SHORT).show()
                }
            )

            "DRAWER" -> listOf(
                choiceRow(R.drawable.ic_drawer, "Drawer Layout", s.drawerLayout, listOf("VERTICAL", "LIST", "HORIZONTAL")) {
                    updateSettings(s.copy(drawerLayout = it))
                },
                choiceRow(R.drawable.ic_theme, "Blur Mode", s.drawerBlurMode, listOf("FAST_TINT", "REAL_BLUR")) {
                    updateSettings(s.copy(drawerBlurMode = it))
                },
                SettingRow.Slider("Bezel-less Vignette Dark", 40, 100, s.drawerVignettePercent, "%", {}) {
                    updateSettings(s.copy(drawerVignettePercent = it))
                },
                SettingRow.Slider("Center Glow Tint", 0, 40, s.drawerCenterTintPercent, "%", {}) {
                    updateSettings(s.copy(drawerCenterTintPercent = it))
                },
                choiceRow(R.drawable.ic_drawer, "Sort Order", s.drawerSort, listOf("AZ", "RECENT", "MOST_USED", "UPDATED")) {
                    updateSettings(s.copy(drawerSort = it))
                },
                SettingRow.Toggle(R.drawable.ic_drawer, "Show Category Tabs", "Offline auto-grouped app tabs", s.showDrawerTabs) {
                    updateSettings(s.copy(showDrawerTabs = it))
                },
                SettingRow.Toggle(R.drawable.ic_smart, "Show Suggested Row", "Top most-used apps (local only)", s.showSuggestedRow) {
                    updateSettings(s.copy(showSuggestedRow = it))
                },
                SettingRow.Toggle(R.drawable.ic_smart, "Show New App Dot", "Highlight recently installed apps", s.showNewDot) {
                    updateSettings(s.copy(showNewDot = it))
                },
                choiceRow(R.drawable.ic_search, "Search Bar Position", s.searchBarPosition, listOf("BOTTOM", "TOP")) {
                    updateSettings(s.copy(searchBarPosition = it))
                },
                SettingRow.Toggle(R.drawable.ic_search, "Auto-Open Keyboard", "Open keyboard immediately with drawer", s.autoOpenKeyboard) {
                    updateSettings(s.copy(autoOpenKeyboard = it))
                },
                choiceRow(R.drawable.ic_search, "Default Search Engine", s.searchEngine, listOf("GOOGLE", "DUCKDUCKGO", "BRAVE", "YOUTUBE")) {
                    updateSettings(s.copy(searchEngine = it))
                },
                choiceRow(R.drawable.ic_drawer, "A–Z Scroller Side", s.azScrollerSide, listOf("RIGHT", "LEFT")) {
                    updateSettings(s.copy(azScrollerSide = it))
                }
            )

            "GESTURES" -> listOf(
                choiceRow(R.drawable.ic_gesture, "Double Tap", s.gestureDoubleTap, listOf("NONE", "LOCK_SCREEN", "SEARCH", "SETTINGS", "DRAWER", "NOTIFICATIONS")) {
                    updateSettings(s.copy(gestureDoubleTap = it))
                },
                choiceRow(R.drawable.ic_gesture, "Swipe Down", s.gestureSwipeDown, listOf("NONE", "NOTIFICATIONS", "SEARCH", "DRAWER", "SETTINGS")) {
                    updateSettings(s.copy(gestureSwipeDown = it))
                },
                choiceRow(R.drawable.ic_gesture, "Swipe Up", s.gestureSwipeUp, listOf("DRAWER", "SEARCH", "NONE", "SETTINGS")) {
                    updateSettings(s.copy(gestureSwipeUp = it))
                },
                choiceRow(R.drawable.ic_gesture, "Pinch In", s.gesturePinchIn, listOf("SETTINGS", "VAULT", "NONE", "SEARCH")) {
                    updateSettings(s.copy(gesturePinchIn = it))
                },
                choiceRow(R.drawable.ic_gesture, "Two-Finger Swipe", s.gestureTwoFinger, listOf("VAULT", "SETTINGS", "LOCK_SCREEN", "NONE")) {
                    updateSettings(s.copy(gestureTwoFinger = it))
                },
                choiceRow(R.drawable.ic_home, "Home Button on Main Page", s.gestureHomeOnDefault, listOf("SEARCH", "DRAWER", "NONE", "SETTINGS")) {
                    updateSettings(s.copy(gestureHomeOnDefault = it))
                },
                SettingRow.Action(R.drawable.ic_lock, "Accessibility Service (Fingerprint-Safe Lock)", "Enable SaroMoto Gestures in Android Settings") {
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
            )

            "SMART" -> listOf(
                choiceRow(R.drawable.ic_smart, "Notification Badges", s.badgeMode, listOf("OFF", "DOT", "COUNT")) {
                    updateSettings(s.copy(badgeMode = it))
                },
                choiceRow(R.drawable.ic_smart, "Badge Corner", s.badgeCorner, listOf("TOP_END", "TOP_START")) {
                    updateSettings(s.copy(badgeCorner = it))
                },
                SettingRow.Action(R.drawable.ic_smart, "Grant Notification Access", "Required for unread badge counts & dots") {
                    startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                },
                SettingRow.Toggle(R.drawable.ic_note, "Enable Personal Shelf", "Lightweight offline leftmost panel", s.showPersonalShelf) {
                    updateSettings(s.copy(showPersonalShelf = it))
                }
            )

            "PRIVACY" -> listOf(
                SettingRow.Action(R.drawable.ic_hidden, "Open Hidden Apps Vault", "Access hidden apps securely") {
                    startActivity(Intent(this, HiddenVaultActivity::class.java))
                },
                SettingRow.Toggle(R.drawable.ic_lock, "Biometric Fingerprint Lock", "Protect locked apps & Hidden Vault", s.biometricLockEnabled) {
                    updateSettings(s.copy(biometricLockEnabled = it))
                },
                SettingRow.Action(R.drawable.ic_search, "Secret Search Keyword", "Current: ${s.secretSearchKeyword}") {
                    val et = EditText(this).apply { setText(s.secretSearchKeyword) }
                    MaterialAlertDialogBuilder(this)
                        .setTitle("Secret Vault Keyword")
                        .setView(et)
                        .setPositiveButton("Save") { _, _ ->
                            val word = et.text.toString().trim().ifEmpty { "vault" }
                            updateSettings(s.copy(secretSearchKeyword = word))
                        }
                        .setNegativeButton("Cancel", null)
                        .show()
                }
            )

            "SYSTEM" -> listOf(
                choiceRow(R.drawable.ic_speed, "Haptic Feedback", s.hapticLevel, listOf("OFF", "LIGHT", "CRISP")) {
                    updateSettings(s.copy(hapticLevel = it))
                },
                SettingRow.Toggle(R.drawable.ic_speed, "Auto Battery Saver (≤ 20%)", "Disable blur & transitions on low battery", s.batterySaverAuto) {
                    updateSettings(s.copy(batterySaverAuto = it))
                },
                choiceRow(R.drawable.ic_info, "Language / भाषा", s.language, listOf("en", "hi")) {
                    updateSettings(s.copy(language = it), recreateSelf = true)
                },
                SettingRow.Action(R.drawable.ic_reset, "Clear Safe Mode Flag", if (prefs.isSafeMode()) "Currently Active" else "Normal Mode") {
                    prefs.setSafeMode(false)
                    Toast.makeText(this, "Safe Mode cleared", Toast.LENGTH_SHORT).show()
                    rebuild()
                }
            )

            else -> listOf( // BACKUP
                SettingRow.Action(R.drawable.ic_reset, "Undo Last Settings Change", "Restore previous settings snapshot") {
                    if (prefs.undoLastSettingsChange()) {
                        renderer.clearCache()
                        Toast.makeText(this, "Reverted last change", Toast.LENGTH_SHORT).show()
                        rebuild()
                    } else {
                        Toast.makeText(this, "Nothing to undo", Toast.LENGTH_SHORT).show()
                    }
                },
                SettingRow.Action(R.drawable.ic_backup, "Export Full Backup (.json)", "Save layout, icons, folders & profiles") {
                    exportJsonLauncher.launch("saromoto-backup.json")
                },
                SettingRow.Action(R.drawable.ic_backup, "Import Backup (.json)", "Restore from previously exported file") {
                    importJsonLauncher.launch(arrayOf("application/json", "*/*"))
                },
                SettingRow.Action(R.drawable.ic_edit, "Copy Preset Share Code", "Copy look/theme settings as compact text") {
                    val code = prefs.exportPresetCode()
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("SaroMoto Preset", code))
                    Toast.makeText(this, "Preset code copied", Toast.LENGTH_SHORT).show()
                },
                SettingRow.Action(R.drawable.ic_edit, "Import Preset Share Code", "Paste a SAROMOTO: preset code") {
                    val et = EditText(this).apply { hint = "SAROMOTO:..." }
                    MaterialAlertDialogBuilder(this)
                        .setTitle("Import Preset Code")
                        .setView(et)
                        .setPositiveButton("Apply") { _, _ ->
                            if (prefs.importPresetCode(et.text.toString())) {
                                renderer.clearCache()
                                Toast.makeText(this, "Preset applied", Toast.LENGTH_SHORT).show()
                                rebuild()
                            } else {
                                Toast.makeText(this, "Invalid preset code", Toast.LENGTH_SHORT).show()
                            }
                        }
                        .setNegativeButton("Cancel", null)
                        .show()
                },
                SettingRow.Action(R.drawable.ic_delete, "Factory Reset Launcher", "Reset all settings, layout & edits") {
                    MaterialAlertDialogBuilder(this)
                        .setTitle("Reset Everything?")
                        .setMessage("This resets all settings, folders, and icon edits inside SaroMoto.")
                        .setPositiveButton("Reset") { _, _ ->
                            prefs.resetAll()
                            renderer.clearCache()
                            recreate()
                        }
                        .setNegativeButton("Cancel", null)
                        .show()
                }
            )
        }

        adapter.submit(rows)
    }

    private fun choiceRow(icon: Int, title: String, current: String, options: List<String>, onPick: (String) -> Unit): SettingRow.Action {
        return SettingRow.Action(icon, title, current, true) {
            MaterialAlertDialogBuilder(this)
                .setTitle(title)
                .setItems(options.toTypedArray()) { _, idx -> onPick(options[idx]) }
                .show()
        }
    }

    companion object {
        const val EXTRA_SECTION = "section"
        const val EXTRA_TITLE = "title"
    }
}
