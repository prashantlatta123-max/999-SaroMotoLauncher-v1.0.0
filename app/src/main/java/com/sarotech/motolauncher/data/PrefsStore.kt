package com.sarotech.motolauncher.data

import android.content.Context
import android.util.Base64
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

class PrefsStore(context: Context) {

    private val sp = context.getSharedPreferences("saromoto_prefs_v1", Context.MODE_PRIVATE)
    private val gson = Gson()

    private val settingsListeners = mutableSetOf<() -> Unit>()

    fun addChangeListener(listener: () -> Unit) {
        settingsListeners.add(listener)
    }

    fun removeChangeListener(listener: () -> Unit) {
        settingsListeners.remove(listener)
    }

    private fun notifyChanged() {
        settingsListeners.forEach { it.invoke() }
    }

    fun loadSettings(): LauncherSettings {
        val raw = sp.getString(KEY_SETTINGS, null) ?: return LauncherSettings()
        return try {
            gson.fromJson(raw, LauncherSettings::class.java) ?: LauncherSettings()
        } catch (_: Exception) {
            LauncherSettings()
        }
    }

    fun saveSettings(settings: LauncherSettings, pushUndo: Boolean = true) {
        if (pushUndo) {
            pushUndoSnapshot()
        }
        sp.edit().putString(KEY_SETTINGS, gson.toJson(settings)).apply()
        notifyChanged()
    }

    fun loadOverrides(): MutableMap<String, AppOverride> {
        val raw = sp.getString(KEY_OVERRIDES, null) ?: return mutableMapOf()
        return try {
            val type = object : TypeToken<MutableMap<String, AppOverride>>() {}.type
            gson.fromJson<MutableMap<String, AppOverride>>(raw, type) ?: mutableMapOf()
        } catch (_: Exception) {
            mutableMapOf()
        }
    }

    fun getOverride(pkg: String): AppOverride? = loadOverrides()[pkg]

    fun saveOverride(override: AppOverride) {
        val map = loadOverrides()
        map[override.packageName] = override
        sp.edit().putString(KEY_OVERRIDES, gson.toJson(map)).apply()
        notifyChanged()
    }

    fun removeOverride(pkg: String) {
        val map = loadOverrides()
        map.remove(pkg)
        sp.edit().putString(KEY_OVERRIDES, gson.toJson(map)).apply()
        notifyChanged()
    }

    fun clearAllOverrides() {
        pushUndoSnapshot()
        sp.edit().remove(KEY_OVERRIDES).apply()
        notifyChanged()
    }

    fun loadDockPackages(): MutableList<String> {
        val raw = sp.getString(KEY_DOCK, null) ?: return mutableListOf()
        return try {
            val type = object : TypeToken<MutableList<String>>() {}.type
            gson.fromJson<MutableList<String>>(raw, type) ?: mutableListOf()
        } catch (_: Exception) {
            mutableListOf()
        }
    }

    fun saveDockPackages(list: List<String>) {
        sp.edit().putString(KEY_DOCK, gson.toJson(list)).apply()
        notifyChanged()
    }

    fun loadHomePlacements(): MutableList<HomePlacement> {
        val raw = sp.getString(KEY_HOME, null) ?: return mutableListOf()
        return try {
            val type = object : TypeToken<MutableList<HomePlacement>>() {}.type
            gson.fromJson<MutableList<HomePlacement>>(raw, type) ?: mutableListOf()
        } catch (_: Exception) {
            mutableListOf()
        }
    }

    fun saveHomePlacements(list: List<HomePlacement>) {
        sp.edit().putString(KEY_HOME, gson.toJson(list)).apply()
        notifyChanged()
    }

    fun loadFolders(): MutableMap<String, FolderData> {
        val raw = sp.getString(KEY_FOLDERS, null) ?: return mutableMapOf()
        return try {
            val type = object : TypeToken<MutableMap<String, FolderData>>() {}.type
            gson.fromJson<MutableMap<String, FolderData>>(raw, type) ?: mutableMapOf()
        } catch (_: Exception) {
            mutableMapOf()
        }
    }

    fun saveFolders(map: Map<String, FolderData>) {
        sp.edit().putString(KEY_FOLDERS, gson.toJson(map)).apply()
        notifyChanged()
    }

    fun loadProfiles(): MutableList<SavedProfile> {
        val raw = sp.getString(KEY_PROFILES, null) ?: return mutableListOf()
        return try {
            val type = object : TypeToken<MutableList<SavedProfile>>() {}.type
            gson.fromJson<MutableList<SavedProfile>>(raw, type) ?: mutableListOf()
        } catch (_: Exception) {
            mutableListOf()
        }
    }

    fun saveProfiles(list: List<SavedProfile>) {
        sp.edit().putString(KEY_PROFILES, gson.toJson(list)).apply()
    }

    fun recordAppLaunch(pkg: String) {
        val counts = loadUsageCounts()
        counts[pkg] = (counts[pkg] ?: 0) + 1
        sp.edit().putString(KEY_USAGE, gson.toJson(counts)).apply()
        val seen = loadSeenPackages()
        if (seen.add(pkg)) {
            sp.edit().putStringSet(KEY_SEEN_NEW, seen).apply()
        }
    }

    fun loadUsageCounts(): MutableMap<String, Int> {
        val raw = sp.getString(KEY_USAGE, null) ?: return mutableMapOf()
        return try {
            val type = object : TypeToken<MutableMap<String, Int>>() {}.type
            gson.fromJson<MutableMap<String, Int>>(raw, type) ?: mutableMapOf()
        } catch (_: Exception) {
            mutableMapOf()
        }
    }

    fun loadSeenPackages(): MutableSet<String> {
        return sp.getStringSet(KEY_SEEN_NEW, emptySet())?.toMutableSet() ?: mutableSetOf()
    }

    fun getShelfNote(): String = sp.getString(KEY_SHELF_NOTE, "") ?: ""

    fun setShelfNote(note: String) {
        sp.edit().putString(KEY_SHELF_NOTE, note).apply()
    }

    fun isSafeMode(): Boolean = sp.getBoolean(KEY_SAFE_MODE, false)

    fun setSafeMode(active: Boolean) {
        sp.edit().putBoolean(KEY_SAFE_MODE, active).apply()
    }

    fun isSetupSeeded(): Boolean = sp.getBoolean(KEY_SEEDED, false)

    fun setSetupSeeded() {
        sp.edit().putBoolean(KEY_SEEDED, true).apply()
    }

    // Undo last 3 settings snapshots
    private fun pushUndoSnapshot() {
        val current = sp.getString(KEY_SETTINGS, null) ?: return
        val stack = loadUndoStack()
        stack.add(0, current)
        while (stack.size > 3) stack.removeAt(stack.lastIndex)
        sp.edit().putString(KEY_UNDO_STACK, gson.toJson(stack)).apply()
    }

    private fun loadUndoStack(): MutableList<String> {
        val raw = sp.getString(KEY_UNDO_STACK, null) ?: return mutableListOf()
        return try {
            val type = object : TypeToken<MutableList<String>>() {}.type
            gson.fromJson<MutableList<String>>(raw, type) ?: mutableListOf()
        } catch (_: Exception) {
            mutableListOf()
        }
    }

    fun undoLastSettingsChange(): Boolean {
        val stack = loadUndoStack()
        if (stack.isEmpty()) return false
        val previous = stack.removeAt(0)
        sp.edit()
            .putString(KEY_UNDO_STACK, gson.toJson(stack))
            .putString(KEY_SETTINGS, previous)
            .apply()
        notifyChanged()
        return true
    }

    // Full JSON Backup & Restore
    fun exportBackupJson(): String {
        val backup = LauncherBackup(
            version = 1,
            settings = loadSettings(),
            overrides = loadOverrides(),
            dockPackages = loadDockPackages(),
            homePlacements = loadHomePlacements(),
            folders = loadFolders(),
            profiles = loadProfiles(),
            shelfNote = getShelfNote()
        )
        return gson.toJson(backup)
    }

    fun importBackupJson(json: String): Boolean {
        return try {
            val backup = gson.fromJson(json, LauncherBackup::class.java) ?: return false
            sp.edit()
                .putString(KEY_SETTINGS, gson.toJson(backup.settings))
                .putString(KEY_OVERRIDES, gson.toJson(backup.overrides))
                .putString(KEY_DOCK, gson.toJson(backup.dockPackages))
                .putString(KEY_HOME, gson.toJson(backup.homePlacements))
                .putString(KEY_FOLDERS, gson.toJson(backup.folders))
                .putString(KEY_PROFILES, gson.toJson(backup.profiles))
                .putString(KEY_SHELF_NOTE, backup.shelfNote)
                .apply()
            notifyChanged()
            true
        } catch (_: Exception) {
            false
        }
    }

    // Compact shareable look preset code
    fun exportPresetCode(): String {
        val json = gson.toJson(loadSettings())
        return "SAROMOTO:" + Base64.encodeToString(json.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
    }

    fun importPresetCode(code: String): Boolean {
        return try {
            val clean = code.trim().removePrefix("SAROMOTO:")
            val json = String(Base64.decode(clean, Base64.DEFAULT), Charsets.UTF_8)
            val settings = gson.fromJson(json, LauncherSettings::class.java) ?: return false
            saveSettings(settings)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun resetIconsOnly() {
        val s = loadSettings()
        saveSettings(
            s.copy(
                iconPackPackage = null,
                builtInIconStyle = "SYSTEM",
                iconShape = "SQUIRCLE",
                cornerRadiusPercent = 28,
                innerIconZoom = 1.0f,
                maskUnthemedApps = true,
                unthemedBackplate = "AUTO",
                borderWidthDp = 0,
                auraGlowIntensity = 0,
                homeIconScale = 1.0f,
                dockIconScale = 1.0f,
                drawerIconScale = 0.95f,
                folderIconScale = 0.90f,
                iconAlphaPercent = 100,
                themedTintMode = "OFF",
                iconShadow = false,
                customFontUri = null
            )
        )
    }

    fun resetAll() {
        sp.edit().clear().apply()
        notifyChanged()
    }

    companion object {
        private const val KEY_SETTINGS = "settings_json"
        private const val KEY_OVERRIDES = "overrides_json"
        private const val KEY_DOCK = "dock_json"
        private const val KEY_HOME = "home_json"
        private const val KEY_FOLDERS = "folders_json"
        private const val KEY_PROFILES = "profiles_json"
        private const val KEY_USAGE = "usage_json"
        private const val KEY_SEEN_NEW = "seen_new_set"
        private const val KEY_SHELF_NOTE = "shelf_note"
        private const val KEY_SAFE_MODE = "safe_mode"
        private const val KEY_SEEDED = "setup_seeded"
        private const val KEY_UNDO_STACK = "undo_stack_json"
    }
}
