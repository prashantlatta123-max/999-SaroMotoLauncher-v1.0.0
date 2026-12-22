package com.sarotech.motolauncher.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.os.Build
import android.os.UserManager
import java.util.Locale

class AppRepository(private val context: Context) {

    @Volatile
    private var cachedApps: List<AppEntry> = emptyList()

    fun getAllApps(forceRefresh: Boolean = false): List<AppEntry> {
        if (cachedApps.isNotEmpty() && !forceRefresh) return cachedApps

        val pm = context.packageManager
        val list = mutableListOf<AppEntry>()
        val myPkg = context.packageName
        val seenKeys = mutableSetOf<String>()

        try {
            val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
            val userManager = context.getSystemService(Context.USER_SERVICE) as? UserManager
            if (launcherApps != null && userManager != null) {
                val profiles = userManager.userProfiles
                profiles.forEachIndexed { idx, userHandle ->
                    val isWork = idx > 0
                    val activities = try {
                        launcherApps.getActivityList(null, userHandle)
                    } catch (_: Exception) {
                        emptyList()
                    }
                    activities.forEach { info ->
                        val pkg = info.componentName.packageName
                        if (pkg == myPkg) return@forEach
                        val key = "$pkg:$isWork"
                        if (!seenKeys.add(key)) return@forEach

                        val appInfo = info.applicationInfo
                        val pkgInfo = try {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
                            } else {
                                @Suppress("DEPRECATION")
                                pm.getPackageInfo(pkg, 0)
                            }
                        } catch (_: Exception) {
                            null
                        }
                        val label = info.label?.toString()?.trim().orEmpty().ifEmpty { pkg }
                        list.add(
                            AppEntry(
                                packageName = pkg,
                                className = info.componentName.className,
                                label = label,
                                category = categorize(pkg, label, appInfo, isWork),
                                installTime = pkgInfo?.firstInstallTime ?: 0L,
                                updateTime = pkgInfo?.lastUpdateTime ?: 0L,
                                isWorkProfile = isWork,
                                versionName = pkgInfo?.versionName ?: ""
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            // Fallback below
        }

        if (list.isEmpty()) {
            val intent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, 0)
            }
            resolved.forEach { ri ->
                val pkg = ri.activityInfo.packageName
                if (pkg == myPkg || !seenKeys.add("$pkg:false")) return@forEach
                val label = ri.loadLabel(pm).toString().trim().ifEmpty { pkg }
                val pkgInfo = try {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkg, 0)
                } catch (_: Exception) {
                    null
                }
                list.add(
                    AppEntry(
                        packageName = pkg,
                        className = ri.activityInfo.name,
                        label = label,
                        category = categorize(pkg, label, ri.activityInfo.applicationInfo, false),
                        installTime = pkgInfo?.firstInstallTime ?: 0L,
                        updateTime = pkgInfo?.lastUpdateTime ?: 0L,
                        isWorkProfile = false,
                        versionName = pkgInfo?.versionName ?: ""
                    )
                )
            }
        }

        cachedApps = list.sortedBy { it.label.lowercase(Locale.ROOT) }
        return cachedApps
    }

    fun getAppByPackage(pkg: String): AppEntry? {
        return getAllApps().firstOrNull { it.packageName == pkg }
    }

    fun launchApp(pkg: String, className: String? = null): Boolean {
        return try {
            val intent = if (!className.isNullOrBlank()) {
                Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_LAUNCHER)
                    setClassName(pkg, className)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            } else {
                context.packageManager.getLaunchIntentForPackage(pkg)?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            if (intent != null) {
                context.startActivity(intent)
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun categorize(pkg: String, label: String, info: ApplicationInfo?, isWork: Boolean): String {
        if (isWork) return "Work"
        val p = pkg.lowercase(Locale.ROOT)
        val l = label.lowercase(Locale.ROOT)

        if (p.contains("bank") || p.contains("upi") || p.contains("pay") ||
            p.contains("phonepe") || p.contains("paytm") || p.contains("gpay") ||
            p.contains("cred") || p.contains("bhim") || l.contains("bank")
        ) return "Finance"

        if (p.contains("study") || p.contains("edu") || p.contains("kindle") ||
            p.contains("books") || p.contains("pdf") || p.contains("note") ||
            p.contains("docs") || p.contains("drive") || p.contains("anki") ||
            p.contains("classroom") || l.contains("notes") || l.contains("study")
        ) return "Study"

        if (p.contains("whatsapp") || p.contains("telegram") || p.contains("instagram") ||
            p.contains("facebook") || p.contains("twitter") || p.contains("snapchat") ||
            p.contains("signal") || p.contains("reddit") || p.contains("discord") ||
            p.contains("messaging") || p.contains("dialer") || p.contains("contacts")
        ) return "Social"

        if (p.contains("youtube") || p.contains("music") || p.contains("spotify") ||
            p.contains("netflix") || p.contains("gallery") || p.contains("photos") ||
            p.contains("camera") || p.contains("vlc") || p.contains("video")
        ) return "Media"

        if (info != null) {
            return when (info.category) {
                ApplicationInfo.CATEGORY_SOCIAL -> "Social"
                ApplicationInfo.CATEGORY_VIDEO,
                ApplicationInfo.CATEGORY_AUDIO,
                ApplicationInfo.CATEGORY_IMAGE -> "Media"
                ApplicationInfo.CATEGORY_GAME -> "Media"
                ApplicationInfo.CATEGORY_PRODUCTIVITY -> "Tools"
                else -> "Tools"
            }
        }
        return "Tools"
    }
}
