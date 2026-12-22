package com.sarotech.motolauncher.ui.dialogs

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.Toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.sarotech.motolauncher.R

object GradientWallpaperDialog {

    fun show(context: Context) {
        val view = LayoutInflater.from(context).inflate(R.layout.dialog_gradient_wall, null)
        val preview: View = view.findViewById(R.id.gradientPreviewBox)
        val btnAmoled: Button = view.findViewById(R.id.btnPalAmoled)
        val btnSlate: Button = view.findViewById(R.id.btnPalSlate)
        val btnMoss: Button = view.findViewById(R.id.btnPalMoss)
        val btnCancel: Button = view.findViewById(R.id.btnCancelWall)
        val btnApply: Button = view.findViewById(R.id.btnApplyWall)

        var colors = intArrayOf(Color.parseColor("#000000"), Color.parseColor("#0F172A"), Color.parseColor("#1E293B"))

        fun updatePreview() {
            preview.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, colors).apply {
                cornerRadius = 24f
            }
        }
        updatePreview()

        btnAmoled.setOnClickListener {
            colors = intArrayOf(Color.parseColor("#000000"), Color.parseColor("#0A0A0D"), Color.parseColor("#18181B"))
            updatePreview()
        }
        btnSlate.setOnClickListener {
            colors = intArrayOf(Color.parseColor("#0F172A"), Color.parseColor("#1E293B"), Color.parseColor("#334155"))
            updatePreview()
        }
        btnMoss.setOnClickListener {
            colors = intArrayOf(Color.parseColor("#0D1B1E"), Color.parseColor("#1B3B3A"), Color.parseColor("#2E5339"))
            updatePreview()
        }

        val dialog = MaterialAlertDialogBuilder(context)
            .setView(view)
            .create()

        btnCancel.setOnClickListener { dialog.dismiss() }
        btnApply.setOnClickListener {
            try {
                val dm = context.resources.displayMetrics
                val bmp = Bitmap.createBitmap(dm.widthPixels, dm.heightPixels, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, 0f, 0f, dm.heightPixels.toFloat(),
                        colors, null, Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, dm.widthPixels.toFloat(), dm.heightPixels.toFloat(), paint)
                WallpaperManager.getInstance(context).setBitmap(bmp)
                bmp.recycle()
                Toast.makeText(context, "Minimal wallpaper applied", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            } catch (_: Exception) {
                Toast.makeText(context, "Unable to set wallpaper", Toast.LENGTH_SHORT).show()
            }
        }

        dialog.show()
    }
}
