package com.sarotech.motolauncher.data

import androidx.annotation.Keep

@Keep
data class LauncherSettings(
    // Theme & Display
    val themeMode: String = "AMOLED",              // LIGHT, DARK, AMOLED
    val wallpaperDimPercent: Int = 18,             // 0..60
    val hideStatusBar: Boolean = false,
    val language: String = "en",                   // en, hi
    val batterySaverAuto: Boolean = true,
    val focusMode: Boolean = false,

    // Icons & Labels
    val iconPackPackage: String? = null,
    val builtInIconStyle: String = "SYSTEM",       // SYSTEM, MONO, AURA_GLOW, GLASS, NEOMORPH
    val iconShape: String = "SQUIRCLE",            // CIRCLE, SQUIRCLE, ROUNDED_SQUARE, TEARDROP, PEBBLE, HEXAGON, PILL, SHIELD, CUSTOM
    val cornerRadiusPercent: Int = 28,             // 0..50
    val innerIconZoom: Float = 1.0f,               // 0.70..1.25
    val maskUnthemedApps: Boolean = true,
    val unthemedBackplate: String = "AUTO",        // AUTO, BLACK, WHITE, GLASS
    val borderWidthDp: Int = 0,                    // 0..4
    val auraGlowIntensity: Int = 0,                // 0..100
    val homeIconScale: Float = 1.0f,               // 0.60..1.40
    val dockIconScale: Float = 1.0f,
    val drawerIconScale: Float = 0.95f,
    val folderIconScale: Float = 0.90f,
    val iconAlphaPercent: Int = 100,               // 25..100
    val themedTintMode: String = "OFF",            // OFF, MATERIAL_YOU, ACCENT, GREYSCALE
    val iconShadow: Boolean = false,
    val dynamicCalendar: Boolean = true,
    val showHomeLabels: Boolean = true,
    val showDockLabels: Boolean = false,
    val showDrawerLabels: Boolean = true,
    val labelSizeSp: Float = 11.5f,                // 8..18
    val labelMaxLines: Int = 1,                    // 1 or 2
    val labelUppercase: Boolean = false,
    val customFontUri: String? = null,

    // Home Screen & Dock
    val homeCols: Int = 4,                         // 4..6
    val homeRows: Int = 6,                         // 4..8
    val homePageCount: Int = 2,
    val defaultHomePage: Int = 0,                  // 0-based index among home pages
    val lockHomeLayout: Boolean = false,
    val showDock: Boolean = true,
    val dockCount: Int = 5,                        // 4..7
    val dockBgAlphaPercent: Int = 70,              // 0..100
    val showHomeSearchBar: Boolean = true,
    val showMotoClock: Boolean = true,
    val showAtAGlance: Boolean = true,
    val pageTransition: String = "SLIDE",          // SLIDE, FADE, DEPTH, CUBE
    val launchAnimSpeed: String = "NORMAL",        // INSTANT, FAST, NORMAL, SLOW
    val showPersonalShelf: Boolean = true,
    val newAppAutoAddHome: Boolean = false,

    // App Drawer & Search
    val drawerLayout: String = "VERTICAL",         // VERTICAL, LIST, HORIZONTAL
    val drawerBlurMode: String = "FAST_TINT",      // FAST_TINT, REAL_BLUR
    val drawerVignettePercent: Int = 88,           // 40..100
    val drawerCenterTintPercent: Int = 12,         // 0..40
    val showDrawerTabs: Boolean = true,
    val showSuggestedRow: Boolean = true,
    val drawerSort: String = "AZ",                 // AZ, RECENT, MOST_USED, UPDATED
    val searchBarPosition: String = "BOTTOM",      // TOP, BOTTOM
    val autoOpenKeyboard: Boolean = false,
    val searchEngine: String = "GOOGLE",           // GOOGLE, DUCKDUCKGO, BRAVE, YOUTUBE
    val azScrollerSide: String = "RIGHT",          // RIGHT, LEFT
    val showNewDot: Boolean = true,

    // Gestures
    val gestureDoubleTap: String = "LOCK_SCREEN",  // NONE, LOCK_SCREEN, SEARCH, SETTINGS, DRAWER, NOTIFICATIONS
    val gestureSwipeDown: String = "NOTIFICATIONS",
    val gestureSwipeUp: String = "DRAWER",
    val gestureTwoFinger: String = "VAULT",
    val gesturePinchIn: String = "SETTINGS",
    val gestureHomeOnDefault: String = "SEARCH",

    // Smart & Privacy
    val badgeMode: String = "DOT",                 // OFF, DOT, COUNT
    val badgeCorner: String = "TOP_END",           // TOP_END, TOP_START
    val biometricLockEnabled: Boolean = true,
    val secretSearchKeyword: String = "vault",

    // System
    val hapticLevel: String = "LIGHT",             // OFF, LIGHT, CRISP
    val autoRotateHome: Boolean = false
)

@Keep
data class AppOverride(
    val packageName: String,
    val customLabel: String? = null,
    val hideLabel: Boolean = false,
    val customIconUri: String? = null,             // file path or "pack:<packPkg>:<resName>"
    val overrideShape: String? = null,
    val overrideScale: Float? = null,
    val overrideAlpha: Int? = null,
    val swipeUpPackage: String? = null,
    val isHidden: Boolean = false,
    val isLocked: Boolean = false,
    val isPaused: Boolean = false
)

@Keep
data class FolderData(
    val id: String,
    val name: String,
    val packages: List<String> = emptyList(),
    val coverPackage: String? = null
)

@Keep
data class HomePlacement(
    val id: String,
    val page: Int,
    val type: String = "APP",                      // APP or FOLDER
    val packageName: String? = null,
    val folderId: String? = null
)

@Keep
data class SavedProfile(
    val name: String,
    val settings: LauncherSettings
)

@Keep
data class LauncherBackup(
    val version: Int = 1,
    val settings: LauncherSettings = LauncherSettings(),
    val overrides: Map<String, AppOverride> = emptyMap(),
    val dockPackages: List<String> = emptyList(),
    val homePlacements: List<HomePlacement> = emptyList(),
    val folders: Map<String, FolderData> = emptyMap(),
    val profiles: List<SavedProfile> = emptyList(),
    val shelfNote: String = ""
)

data class AppEntry(
    val packageName: String,
    val className: String,
    val label: String,
    val category: String,
    val installTime: Long,
    val updateTime: Long,
    val isWorkProfile: Boolean = false,
    val versionName: String = ""
)

sealed class DrawerItem {
    data class App(val entry: AppEntry) : DrawerItem()
}

data class InstantSearchResult(
    val title: String,
    val subtitle: String,
    val actionType: String,                        // COPY, URL, VAULT, DIAL
    val payload: String
)
