package com.sarotech.motolauncher.icons

import android.graphics.Path
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

object IconShapeHelper {

    val ALL_SHAPES = listOf(
        "CIRCLE",
        "SQUIRCLE",
        "ROUNDED_SQUARE",
        "TEARDROP",
        "PEBBLE",
        "HEXAGON",
        "PILL",
        "SHIELD",
        "CUSTOM"
    )

    fun buildShapePath(shape: String, size: Float, cornerRadiusPercent: Int): Path {
        val path = Path()
        val pad = size * 0.03f
        val rect = RectF(pad, pad, size - pad, size - pad)
        val cx = size / 2f
        val cy = size / 2f
        val r = (size / 2f) - pad

        when (shape.uppercase()) {
            "CIRCLE" -> path.addOval(rect, Path.Direction.CW)

            "ROUNDED_SQUARE" -> {
                val cr = size * 0.20f
                path.addRoundRect(rect, cr, cr, Path.Direction.CW)
            }

            "SQUIRCLE" -> {
                val cr = size * 0.34f
                path.addRoundRect(rect, cr, cr, Path.Direction.CW)
            }

            "TEARDROP" -> {
                val rad = r * 0.96f
                val corner = size * 0.10f
                path.addRoundRect(
                    rect,
                    floatArrayOf(rad, rad, rad, rad, corner, corner, rad, rad),
                    Path.Direction.CW
                )
            }

            "PEBBLE" -> {
                path.addRoundRect(
                    rect,
                    floatArrayOf(
                        r * 0.95f, r * 0.95f,
                        r * 0.55f, r * 0.55f,
                        r * 0.90f, r * 0.90f,
                        r * 0.60f, r * 0.60f
                    ),
                    Path.Direction.CW
                )
            }

            "HEXAGON" -> {
                for (i in 0 until 6) {
                    val angle = ((60 * i - 30) * PI / 180.0)
                    val x = cx + (r * cos(angle)).toFloat()
                    val y = cy + (r * sin(angle)).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
            }

            "PILL" -> {
                val pillRect = RectF(pad, size * 0.14f, size - pad, size * 0.86f)
                path.addRoundRect(pillRect, pillRect.height() / 2f, pillRect.height() / 2f, Path.Direction.CW)
            }

            "SHIELD" -> {
                path.moveTo(cx, pad)
                path.lineTo(size - pad, size * 0.24f)
                path.quadTo(size - pad, size * 0.72f, cx, size - pad)
                path.quadTo(pad, size * 0.72f, pad, size * 0.24f)
                path.close()
            }

            else -> { // CUSTOM radius
                val frac = (cornerRadiusPercent.coerceIn(0, 50) / 100f)
                val cr = size * frac
                path.addRoundRect(rect, cr, cr, Path.Direction.CW)
            }
        }
        return path
    }
}
