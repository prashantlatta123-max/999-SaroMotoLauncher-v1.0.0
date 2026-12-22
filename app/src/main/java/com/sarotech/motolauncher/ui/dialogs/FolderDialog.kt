package com.sarotech.motolauncher.ui.dialogs

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.sarotech.motolauncher.LauncherApp
import com.sarotech.motolauncher.R
import com.sarotech.motolauncher.data.AppEntry
import com.sarotech.motolauncher.data.FolderData
import com.sarotech.motolauncher.ui.adapters.AppGridAdapter
import com.sarotech.motolauncher.ui.adapters.CellZone
import com.sarotech.motolauncher.ui.adapters.GridCell
import kotlinx.coroutines.CoroutineScope

object FolderDialog {

    fun show(
        context: Context,
        scope: CoroutineScope,
        folder: FolderData,
        allApps: List<AppEntry>,
        onAppClick: (AppEntry) -> Unit,
        onAppLongClick: (AppEntry, View) -> Unit,
        onUpdated: () -> Unit
    ) {
        val prefs = LauncherApp.instance.prefs
        val settings = prefs.loadSettings()
        val view = LayoutInflater.from(context).inflate(R.layout.dialog_folder, null)
        val etName: EditText = view.findViewById(R.id.etFolderName)
        val btnBatch: ImageView = view.findViewById(R.id.btnBatchEditFolder)
        val rv: RecyclerView = view.findViewById(R.id.folderGridRecycler)

        etName.setText(folder.name)
        rv.layoutManager = GridLayoutManager(context, 3)

        val entries = folder.packages.mapNotNull { pkg -> allApps.firstOrNull { it.packageName == pkg } }
        val adapter = AppGridAdapter(
            scope = scope,
            zone = CellZone.FOLDER,
            settings = settings,
            isListMode = false,
            onAppClick = { entry -> onAppClick(entry) },
            onAppLongClick = { entry, anchor -> onAppLongClick(entry, anchor) }
        )
        rv.adapter = adapter
        adapter.updateData(entries.map { GridCell.AppCell(it) }, settings)

        val dialog = MaterialAlertDialogBuilder(context)
            .setView(view)
            .setOnDismissListener {
                val newName = etName.text.toString().trim().ifEmpty { folder.name }
                if (newName != folder.name) {
                    val map = prefs.loadFolders()
                    map[folder.id] = folder.copy(name = newName)
                    prefs.saveFolders(map)
                    onUpdated()
                }
            }
            .create()

        btnBatch.setOnClickListener {
            val labels = allApps.map { it.label }.toTypedArray()
            val selected = BooleanArray(allApps.size) { idx -> folder.packages.contains(allApps[idx].packageName) }
            MaterialAlertDialogBuilder(context)
                .setTitle("Edit Folder Apps")
                .setMultiChoiceItems(labels, selected) { _, which, isChecked ->
                    selected[which] = isChecked
                }
                .setPositiveButton("Save") { _, _ ->
                    val newPkgs = allApps.filterIndexed { idx, _ -> selected[idx] }.map { it.packageName }
                    val map = prefs.loadFolders()
                    if (newPkgs.isEmpty()) {
                        map.remove(folder.id)
                    } else {
                        map[folder.id] = folder.copy(
                            name = etName.text.toString().trim().ifEmpty { folder.name },
                            packages = newPkgs
                        )
                    }
                    prefs.saveFolders(map)
                    dialog.dismiss()
                    onUpdated()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        dialog.show()
    }
}
