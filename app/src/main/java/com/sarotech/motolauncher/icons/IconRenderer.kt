package com.sarotech.motolauncher.icons

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import com.sarotech.motolauncher.data.AppEntry
import com.sarotech.motolauncher.data.AppOverride
import com.sarotech.motolauncher.data.LauncherSettings
import com.sarotech.motolauncher.data.PrefsStore
import com.sarotech.motolauncher.util.ThemeHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar

class IconRenderer(
    private val context: Context,
    private val prefs: PrefsStore
) {
    val packParser = IconPackParser(context)

    // 20 MB Bitmap LruCache for zero-lag Moto G31 drawer scrolling
    private val maxBytes = 20 * 1024 * 1024
    private val cache = object : LruCache<String, Bitmap>(maxBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    private val sizePx: Int = (context.resources.displayMetrics.density * 64f).toInt().coerceIn(96, 224)

    fun cacheSizeKb(): Int = cache.size() / 1024

    fun clearCache() {
        cache.evictAll()
        packParser.clearCache()
    }

    fun getCached(pkg: String, settings: LauncherSettings, override: AppOverride?): Bitmap? {
        val key = buildCacheKey(pkg, settings, override)
        return cache.get(key)
    }

    suspend fun loadIcon(
        entry: AppEntry,
        settings: LauncherSettings,
        override: AppOverride?,
        forcePauseGreyscale: Boolean = false
    ): Bitmap = withContext(Dispatchers.Default) {
        val key = buildCacheKey(entry.packageName, settings, override) + if (forcePauseGreyscale) ":pg" else ""
        cache.get(key)?.let { return@withContext it }

        val bmp = renderInternal(entry, settings, override, forcePauseGreyscale)
        cache.put(key, bmp)
        bmp
    }

    suspend fun loadIconForPreview(
        entry: AppEntry,
        settings: LauncherSettings,
        override: AppOverride? = null
    ): Bitmap = withContext(Dispatchers.Default) {
        renderInternal(entry, settings, override, false)
    }

    private fun buildCacheKey(pkg: String, s: LauncherSettings, o: AppOverride?): String {
        val dayKey = if (s.dynamicCalendar && isCalendarApp(pkg)) Calendar.getInstance().get(Calendar.DAY_OF_MONTH) else 0
        return listOf(
            pkg,
            s.iconPackPackage.orEmpty(),
            s.builtInIconStyle,
            s.iconShape,
            s.cornerRadiusPercent,
            s.innerIconZoom,
            s.maskUnthemedApps,
            s.unthemedBackplate,
            s.borderWidthDp,
            s.auraGlowIntensity,
            s.themedTintMode,
            s.iconAlphaPercent,
            dayKey,
            o?.customIconUri.orEmpty(),
            o?.overrideShape.orEmpty(),
            o?.overrideAlpha ?: -1,
            o?.isPaused ?: false
        ).joinToString("|")
    }

    private fun renderInternal(
        entry: AppEntry,
        s: LauncherSettings,
        o: AppOverride?,
        forcePauseGreyscale: Boolean
    ): Bitmap {
        val safe = prefs.prefsSafeModeCheck()

        // Priority 1: Per-app custom image or pack key
        var rawDrawable: Drawable? = null
        var isThemedFromPack = false
        if (!safe && !o?.customIconUri.isNullOrBlank()) {
            val uri = o!!.customIconUri!!
            if (uri.startsWith("pack:")) {
                val parts = uri.removePrefix("pack:").split(":")
                if (parts.size == 2) {
                    rawDrawable = packParser.loadPackDrawableByName(parts[0], parts[1])
                    isThemedFromPack = rawDrawable != null
                }
            } else {
                val file = File(uri)
                if (file.exists()) {
                    val decoded = BitmapFactory.decodeFile(file.absolutePath)
                    if (decoded != null) {
                        rawDrawable = BitmapDrawable(context.resources, decoded)
                        isThemedFromPack = true
                    }
                }
            }
        }

        // Priority 2: Selected 3rd-party icon pack
        val packPkg = s.iconPackPackage
        if (!safe && rawDrawable == null && !packPkg.isNullOrBlank()) {
            rawDrawable = packParser.getDrawableForApp(packPkg, entry.packageName, entry.className)
            isThemedFromPack = rawDrawable != null
        }

        // Priority 5: Original system icon
        if (rawDrawable == null) {
            rawDrawable = try {
                context.packageManager.getApplicationIcon(entry.packageName)
            } catch (_: Exception) {
                context.getDrawable(android.R.drawable.sym_def_app_icon)
            }
        }

        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val sizeF = sizePx.toFloat()

        val activeShape = o?.overrideShape ?: s.iconShape
        val shapePath = IconShapeHelper.buildShapePath(activeShape, sizeF, s.cornerRadiusPercent)

        // Optional subtle Aura Glow behind icon
        val glow = if (safe) 0 else s.auraGlowIntensity.coerceIn(0, 100)
        if (glow > 0 || (!safe && s.builtInIconStyle == "AURA_GLOW")) {
            val accent = ThemeHelper.extractWallpaperAccent(context)
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    sizeF / 2f, sizeF / 2f, sizeF * 0.50f,
                    Color.argb((glow.coerceAtLeast(35) * 1.6f).toInt().coerceAtMost(180), Color.red(accent), Color.green(accent), Color.blue(accent)),
                    Color.TRANSPARENT,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawCircle(sizeF / 2f, sizeF / 2f, sizeF * 0.49f, glowPaint)
        }

        // Prepare source bitmap
        val srcBmp = drawableToBitmap(rawDrawable, sizePx, s.innerIconZoom, safe)

        val contentLayer = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val lc = Canvas(contentLayer)

        // Apply uniform backplate for unthemed / legacy icons or built-in styles
        val shouldApplyPlate = !safe && (
            (!isThemedFromPack && s.maskUnthemedApps) ||
                s.builtInIconStyle in listOf("GLASS", "NEOMORPH", "AURA_GLOW", "MONO")
            )

        if (shouldApplyPlate) {
            val platePaint = Paint(Paint.ANTI_ALIAS_FLAG)
            when {
                s.builtInIconStyle == "GLASS" || s.unthemedBackplate == "GLASS" -> {
                    platePaint.shader = LinearGradient(
                        0f, 0f, sizeF, sizeF,
                        Color.argb(145, 255, 255, 255),
                        Color.argb(55, 148, 163, 184),
                        Shader.TileMode.CLAMP
                    )
                }
                s.builtInIconStyle == "NEOMORPH" -> {
                    platePaint.shader = LinearGradient(
                        0f, 0f, sizeF, sizeF,
                        Color.parseColor("#2A2D34"),
                        Color.parseColor("#16181D"),
                        Shader.TileMode.CLAMP
                    )
                }
                s.unthemedBackplate == "BLACK" -> platePaint.color = Color.parseColor("#121214")
                s.unthemedBackplate == "WHITE" -> platePaint.color = Color.parseColor("#F3F4F6")
                else -> platePaint.color = Color.parseColor("#1E293B")
            }
            lc.drawPath(shapePath, platePaint)
        }

        // Clip source bitmap into active shape (when not already custom pack freeform)
        val masked = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val mc = Canvas(masked)
        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        if (!safe) {
            mc.drawPath(shapePath, maskPaint)
            maskPaint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        }

        val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val applyGrey = forcePauseGreyscale || (o?.isPaused == true) ||
            (!safe && (s.builtInIconStyle == "MONO" || s.themedTintMode == "GREYSCALE"))
        if (applyGrey) {
            val cm = ColorMatrix().apply { setSaturation(0f) }
            iconPaint.colorFilter = ColorMatrixColorFilter(cm)
        } else if (!safe && s.themedTintMode in listOf("MATERIAL_YOU", "ACCENT")) {
            val tintColor = if (s.themedTintMode == "MATERIAL_YOU") {
                ThemeHelper.extractWallpaperAccent(context)
            } else {
                Color.parseColor("#60A5FA")
            }
            val cm = ColorMatrix().apply { setSaturation(0.15f) }
            iconPaint.colorFilter = ColorMatrixColorFilter(cm)
            mc.drawColor(Color.argb(42, Color.red(tintColor), Color.green(tintColor), Color.blue(tintColor)))
        }

        val inset = if (shouldApplyPlate && !isThemedFromPack) (sizeF * 0.10f) else (sizeF * 0.02f)
        val dst = Rect(inset.toInt(), inset.toInt(), (sizeF - inset).toInt(), (sizeF - inset).toInt())
        mc.drawBitmap(srcBmp, null, dst, iconPaint)
        srcBmp.recycle()

        lc.drawBitmap(masked, 0f, 0f, null)
        masked.recycle()

        // Dynamic Calendar live date badge overlay
        if (!safe && s.dynamicCalendar && isCalendarApp(entry.packageName)) {
            val day = Calendar.getInstance().get(Calendar.DAY_OF_MONTH).toString()
            val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F8FAFC") }
            lc.drawRoundRect(
                sizeF * 0.25f, sizeF * 0.30f, sizeF * 0.75f, sizeF * 0.78f,
                sizeF * 0.10f, sizeF * 0.10f, badgePaint
            )
            val txtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = sizeF * 0.30f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val fm = txtPaint.fontMetrics
            val baseline = sizeF * 0.56f - (fm.ascent + fm.descent) / 2f
            lc.drawText(day, sizeF / 2f, baseline, txtPaint)
        }

        // Optional crisp stroke border
        if (!safe && s.borderWidthDp > 0) {
            val strokePx = s.borderWidthDp * context.resources.displayMetrics.density * 0.65f
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokePx
                color = Color.argb(120, 255, 255, 255)
            }
            lc.drawPath(shapePath, borderPaint)
        }

        // Apply opacity override
        val alphaPct = (o?.overrideAlpha ?: s.iconAlphaPercent).coerceIn(25, 100)
        val outPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            alpha = (alphaPct * 255) / 100
        }
        canvas.drawBitmap(contentLayer, 0f, 0f, outPaint)
        contentLayer.recycle()
        return out
    }

    private fun drawableToBitmap(drawable: Drawable?, size: Int, zoom: Float, safe: Boolean): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        if (drawable == null) return bmp
        val z = if (safe) 1.0f else zoom.coerceIn(0.70f, 1.25f)
        val halfExtra = ((size * z) - size) / 2f

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && drawable is AdaptiveIconDrawable) {
            drawable.setBounds(
                (-halfExtra).toInt(),
                (-halfExtra).toInt(),
                (size + halfExtra).toInt(),
                (size + halfExtra).toInt()
            )
            drawable.draw(canvas)
        } else {
            drawable.setBounds(
                (-halfExtra).toInt(),
                (-halfExtra).toInt(),
                (size + halfExtra).toInt(),
                (size + halfExtra).toInt()
            )
            drawable.draw(canvas)
        }
        return bmp
    }

    private fun isCalendarApp(pkg: String): Boolean {
        val p = pkg.lowercase()
        return p.contains("calendar") || p == "com.google.android.calendar"
    }

    private fun PrefsStore.prefsSafeModeCheck(): Boolean = this.isSafeMode()
}
