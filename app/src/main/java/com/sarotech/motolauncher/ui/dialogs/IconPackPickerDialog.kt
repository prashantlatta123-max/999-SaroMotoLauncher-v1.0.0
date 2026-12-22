package com.sarotech.motolauncher.ui.dialogs

import android.content.Context
import android.widget.Toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.sarotech.motolauncher.LauncherApp

object IconPackPickerDialog {

    fun show(context: Context, onPicked: (String) -> Unit) {
        val parser = LauncherApp.instance.iconRenderer.packParser
        val packs = parser.getInstalledIconPacks()
        if (packs.isEmpty()) {
            Toast.makeText(context, "No 3rd-party icon packs installed", Toast.LENGTH_SHORT).show()
            return
        }
        val labels = packs.map { it.label }.toTypedArray()
        MaterialAlertDialogBuilder(context)
            .setTitle("Choose Icon Pack")
            .setItems(labels) { _, which ->
                val pack = packs[which]
                val drawables = parser.getSampleDrawableNames(pack.packageName, 120)
                if (drawables.isEmpty()) {
                    Toast.makeText(context, "No appfilter drawables found", Toast.LENGTH_SHORT).show()
                    return@setItems
                }
                MaterialAlertDialogBuilder(context)
                    .setTitle(pack.label)
                    .setItems(drawables.toTypedArray()) { _, idx ->
                        onPicked("pack:${pack.packageName}:${drawables[idx]}")
                    }
                    .show()
            }
            .show()
    }
}
