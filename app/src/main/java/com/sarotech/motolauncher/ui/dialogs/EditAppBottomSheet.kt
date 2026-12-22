package com.sarotech.motolauncher.ui.dialogs

import android.content.Context
import android.view.LayoutInflater
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.TextView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.sarotech.motolauncher.LauncherApp
import com.sarotech.motolauncher.R
import com.sarotech.motolauncher.data.AppEntry
import com.sarotech.motolauncher.data.AppOverride
import com.sarotech.motolauncher.data.AppRepository
import com.sarotech.motolauncher.icons.IconShapeHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object EditAppBottomSheet {

    fun show(
        context: Context,
        scope: CoroutineScope,
        entry: AppEntry,
        onRequestGalleryIcon: (String) -> Unit,
        onSaved: () -> Unit
    ) {
        val prefs = LauncherApp.instance.prefs
        val renderer = LauncherApp.instance.iconRenderer
        val settings = prefs.loadSettings()
        val existing = prefs.getOverride(entry.packageName) ?: AppOverride(packageName = entry.packageName)

        var pendingIconUri: String? = existing.customIconUri
        var pendingShape: String? = existing.overrideShape
        var pendingScale: Float? = existing.overrideScale
        var pendingAlpha: Int? = existing.overrideAlpha
        var pendingSwipePkg: String? = existing.swipeUpPackage

        val view = LayoutInflater.from(context).inflate(R.layout.dialog_edit_app, null)
        val dialog = BottomSheetDialog(context)
        dialog.setContentView(view)

        val ivPreview: ImageView = view.findViewById(R.id.ivEditPreview)
        val tvOrigName: TextView = view.findViewById(R.id.tvEditOrigName)
        val tvPkgMeta: TextView = view.findViewById(R.id.tvEditPkgMeta)
        val etLabel: EditText = view.findViewById(R.id.etCustomLabel)
        val btnGallery: Button = view.findViewById(R.id.btnPickGalleryIcon)
        val btnPack: Button = view.findViewById(R.id.btnPickPackIcon)
        val btnShape: Button = view.findViewById(R.id.btnPickShape)
        val tvScale: TextView = view.findViewById(R.id.tvOverrideScale)
        val sbScale: SeekBar = view.findViewById(R.id.sbOverrideScale)
        val tvAlpha: TextView = view.findViewById(R.id.tvOverrideAlpha)
        val sbAlpha: SeekBar = view.findViewById(R.id.sbOverrideAlpha)
        val btnSwipe: Button = view.findViewById(R.id.btnPickSwipeUp)
        val cbHideLabel: CheckBox = view.findViewById(R.id.cbHideLabel)
        val cbHideApp: CheckBox = view.findViewById(R.id.cbHideApp)
        val cbLockApp: CheckBox = view.findViewById(R.id.cbLockApp)
        val cbPauseApp: CheckBox = view.findViewById(R.id.cbPauseApp)
        val btnReset: Button = view.findViewById(R.id.btnResetAppOverride)
        val btnSave: Button = view.findViewById(R.id.btnSaveAppOverride)

        tvOrigName.text = entry.label
        tvPkgMeta.text = "${entry.packageName} • v${entry.versionName}"
        etLabel.setText(existing.customLabel ?: "")
        cbHideLabel.isChecked = existing.hideLabel
        cbHideApp.isChecked = existing.isHidden
        cbLockApp.isChecked = existing.isLocked
        cbPauseApp.isChecked = existing.isPaused

        btnShape.text = "Override Shape: ${pendingShape ?: "Global"}"
        btnSwipe.text = "Swipe-Up Shortcut: ${pendingSwipePkg ?: "None"}"

        val initScalePct = ((pendingScale ?: 1.0f) * 100f).toInt().coerceIn(70, 130)
        sbScale.progress = initScalePct - 70
        tvScale.text = "Scale: $initScalePct%"

        val initAlphaPct = (pendingAlpha ?: settings.iconAlphaPercent).coerceIn(25, 100)
        sbAlpha.progress = initAlphaPct - 25
        tvAlpha.text = "Opacity: $initAlphaPct%"

        fun refreshPreview() {
            val tempOv = existing.copy(
                customIconUri = pendingIconUri,
                overrideShape = pendingShape,
                overrideScale = pendingScale,
                overrideAlpha = pendingAlpha,
                isPaused = cbPauseApp.isChecked
            )
            scope.launch {
                val bmp = renderer.loadIconForPreview(entry, settings, tempOv)
                withContext(Dispatchers.Main) { ivPreview.setImageBitmap(bmp) }
            }
        }
        refreshPreview()

        btnGallery.setOnClickListener {
            dialog.dismiss()
            onRequestGalleryIcon(entry.packageName)
        }

        btnPack.setOnClickListener {
            IconPackPickerDialog.show(context) { key ->
                pendingIconUri = key
                refreshPreview()
            }
        }

        btnShape.setOnClickListener {
            val options = (listOf("GLOBAL") + IconShapeHelper.ALL_SHAPES).toTypedArray()
            MaterialAlertDialogBuilder(context)
                .setTitle("Per-App Shape")
                .setItems(options) { _, idx ->
                    val chosen = options[idx]
                    pendingShape = if (chosen == "GLOBAL") null else chosen
                    btnShape.text = "Override Shape: ${pendingShape ?: "Global"}"
                    refreshPreview()
                }
                .show()
        }

        sbScale.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                val pct = 70 + p
                tvScale.text = "Scale: $pct%"
                pendingScale = pct / 100f
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) { refreshPreview() }
        })

        sbAlpha.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                val pct = 25 + p
                tvAlpha.text = "Opacity: $pct%"
                pendingAlpha = pct
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) { refreshPreview() }
        })

        btnSwipe.setOnClickListener {
            val allApps = AppRepository(context).getAllApps()
            val names = (listOf("None") + allApps.map { it.label }).toTypedArray()
            MaterialAlertDialogBuilder(context)
                .setTitle("Swipe-Up Shortcut App")
                .setItems(names) { _, idx ->
                    pendingSwipePkg = if (idx == 0) null else allApps[idx - 1].packageName
                    btnSwipe.text = "Swipe-Up Shortcut: ${if (idx == 0) "None" else names[idx]}"
                }
                .show()
        }

        cbPauseApp.setOnCheckedChangeListener { _, _ -> refreshPreview() }

        btnReset.setOnClickListener {
            prefs.removeOverride(entry.packageName)
            renderer.clearCache()
            dialog.dismiss()
            onSaved()
        }

        btnSave.setOnClickListener {
            val customLabel = etLabel.text.toString().trim().ifEmpty { null }
            prefs.saveOverride(
                AppOverride(
                    packageName = entry.packageName,
                    customLabel = customLabel,
                    hideLabel = cbHideLabel.isChecked,
                    customIconUri = pendingIconUri,
                    overrideShape = pendingShape,
                    overrideScale = pendingScale,
                    overrideAlpha = pendingAlpha,
                    swipeUpPackage = pendingSwipePkg,
                    isHidden = cbHideApp.isChecked,
                    isLocked = cbLockApp.isChecked,
                    isPaused = cbPauseApp.isChecked
                )
            )
            renderer.clearCache()
            dialog.dismiss()
            onSaved()
        }

        dialog.show()
    }
}
