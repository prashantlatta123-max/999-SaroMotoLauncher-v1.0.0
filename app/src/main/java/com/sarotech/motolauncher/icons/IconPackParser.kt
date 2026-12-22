package com.sarotech.motolauncher.icons

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.util.concurrent.ConcurrentHashMap

data class InstalledIconPack(
    val packageName: String,
    val label: String
)

class IconPackParser(private val context: Context) {

    private val componentMapCache = ConcurrentHashMap<String, Map<String, String>>()

    fun getInstalledIconPacks(): List<InstalledIconPack> {
        val pm = context.packageManager
        val actions = listOf(
            "org.adw.launcher.THEMES",
            "com.novalauncher.THEME",
            "com.teslacoilsw.launcher.THEME",
            "com.anddoes.launcher.THEME"
        )
        val seen = mutableSetOf<String>()
        val result = mutableListOf<InstalledIconPack>()
        actions.forEach { action ->
            val intent = Intent(action)
            val resolved = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.queryIntentActivities(intent, 0)
                }
            } catch (_: Exception) {
                emptyList()
            }
            resolved.forEach { ri ->
                val pkg = ri.activityInfo.packageName
                if (seen.add(pkg)) {
                    val label = ri.loadLabel(pm).toString().ifEmpty { pkg }
                    result.add(InstalledIconPack(pkg, label))
                }
            }
        }
        return result.sortedBy { it.label.lowercase() }
    }

    fun getComponentMap(packPkg: String): Map<String, String> {
        componentMapCache[packPkg]?.let { return it }
        val map = mutableMapOf<String, String>()
        try {
            val res = context.packageManager.getResourcesForApplication(packPkg)
            val xmlResId = res.getIdentifier("appfilter", "xml", packPkg)
            val parser: XmlPullParser? = if (xmlResId != 0) {
                res.getXml(xmlResId)
            } else {
                try {
                    val assetStream = res.assets.open("appfilter.xml")
                    val factory = XmlPullParserFactory.newInstance()
                    factory.newPullParser().apply { setInput(assetStream, "UTF-8") }
                } catch (_: Exception) {
                    null
                }
            }

            if (parser != null) {
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    if (event == XmlPullParser.START_TAG && parser.name == "item") {
                        val comp = parser.getAttributeValue(null, "component")
                        val drawable = parser.getAttributeValue(null, "drawable")
                        if (!comp.isNullOrBlank() && !drawable.isNullOrBlank()) {
                            // Extract package name from ComponentInfo{pkg/cls}
                            val inner = comp.removePrefix("ComponentInfo{").removeSuffix("}")
                            val pkgOnly = inner.substringBefore("/")
                            map[inner] = drawable
                            if (pkgOnly.isNotBlank() && !map.containsKey(pkgOnly)) {
                                map[pkgOnly] = drawable
                            }
                        }
                    }
                    event = parser.next()
                }
            }
        } catch (_: Exception) {
            // Safe fallback
        }
        componentMapCache[packPkg] = map
        return map
    }

    fun getDrawableForApp(packPkg: String, targetPkg: String, targetCls: String?): Drawable? {
        val map = getComponentMap(packPkg)
        val fullKey = if (!targetCls.isNullOrBlank()) "$targetPkg/$targetCls" else ""
        val drawableName = (if (fullKey.isNotEmpty()) map[fullKey] else null) ?: map[targetPkg] ?: return null
        return loadPackDrawableByName(packPkg, drawableName)
    }

    fun loadPackDrawableByName(packPkg: String, drawableName: String): Drawable? {
        return try {
            val res = context.packageManager.getResourcesForApplication(packPkg)
            val id = res.getIdentifier(drawableName, "drawable", packPkg)
            if (id != 0) res.getDrawable(id, null) else null
        } catch (_: Exception) {
            null
        }
    }

    fun getSampleDrawableNames(packPkg: String, limit: Int = 120): List<String> {
        return getComponentMap(packPkg).values.distinct().sorted().take(limit)
    }

    fun clearCache() {
        componentMapCache.clear()
    }
}
