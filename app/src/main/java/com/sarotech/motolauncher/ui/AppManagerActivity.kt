package com.sarotech.motolauncher.ui

import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.sarotech.motolauncher.LauncherApp
import com.sarotech.motolauncher.R
import com.sarotech.motolauncher.data.AppEntry
import com.sarotech.motolauncher.data.AppOverride
import com.sarotech.motolauncher.data.AppRepository
import com.sarotech.motolauncher.ui.adapters.AppManagerAdapter
import com.sarotech.motolauncher.ui.dialogs.EditAppBottomSheet
import com.sarotech.motolauncher.util.ThemeHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class AppManagerActivity : AppCompatActivity() {

    private val prefs get() = LauncherApp.instance.prefs
    private val renderer get() = LauncherApp.instance.iconRenderer
    private var allApps: List<AppEntry> = emptyList()
    private var activeFilter = "All"
    private var query = ""
    private var pendingGalleryPkg: String? = null
    private lateinit var adapter: AppManagerAdapter

    private val galleryPicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val pkg = pendingGalleryPkg ?: return@registerForActivityResult
        pendingGalleryPkg = null
        if (uri != null) {
            saveCustomIcon(pkg, uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val s = prefs.loadSettings()
        ThemeHelper.applyAppTheme(this, s)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_app_manager)

        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }

        val rv: RecyclerView = findViewById(R.id.appManagerRecycler)
        rv.layoutManager = LinearLayoutManager(this)
        adapter = AppManagerAdapter(lifecycleScope, s) { entry ->
            EditAppBottomSheet.show(
                context = this,
                scope = lifecycleScope,
                entry = entry,
                onRequestGalleryIcon = { pkg ->
                    pendingGalleryPkg = pkg
                    galleryPicker.launch("image/*")
                },
                onSaved = { applyFilter() }
            )
        }
        rv.adapter = adapter

        val filters = listOf("All", "Edited", "Hidden", "Locked", "Paused")
        val chipRv: RecyclerView = findViewById(R.id.filterChipsRecycler)
        chipRv.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        chipRv.adapter = object : RecyclerView.Adapter<ChipVH>() {
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ChipVH {
                return ChipVH(LayoutInflater.from(parent.context).inflate(R.layout.item_drawer_tab, parent, false))
            }
            override fun getItemCount(): Int = filters.size
            override fun onBindViewHolder(holder: ChipVH, position: Int) {
                val f = filters[position]
                holder.tv.text = f
                holder.tv.setBackgroundResource(if (f == activeFilter) R.drawable.bg_chip_selected else R.drawable.bg_chip)
                holder.tv.setOnClickListener {
                    activeFilter = f
                    notifyDataSetChanged()
                    applyFilter()
                }
            }
        }

        findViewById<EditText>(R.id.etSearchManager).addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                query = s?.toString()?.trim()?.lowercase().orEmpty()
                applyFilter()
            }
        })

        lifecycleScope.launch {
            allApps = withContext(Dispatchers.Default) { AppRepository(this@AppManagerActivity).getAllApps(true) }
            applyFilter()
        }
    }

    private fun applyFilter() {
        val ovMap = prefs.loadOverrides()
        val list = allApps.filter { entry ->
            val ov = ovMap[entry.packageName]
            val passFilter = when (activeFilter) {
                "Edited" -> ov != null
                "Hidden" -> ov?.isHidden == true
                "Locked" -> ov?.isLocked == true
                "Paused" -> ov?.isPaused == true
                else -> true
            }
            val label = (ov?.customLabel ?: entry.label).lowercase()
            passFilter && (query.isEmpty() || label.contains(query) || entry.packageName.lowercase().contains(query))
        }
        adapter.update(list, prefs.loadSettings())
    }

    private fun saveCustomIcon(pkg: String, uri: Uri) {
        try {
            val dir = File(filesDir, "custom_icons").apply { mkdirs() }
            val out = File(dir, "$pkg.png")
            contentResolver.openInputStream(uri)?.use { inp -> out.outputStream().use { it.write(inp.readBytes()) } }
            val existing = prefs.getOverride(pkg) ?: AppOverride(packageName = pkg)
            prefs.saveOverride(existing.copy(customIconUri = out.absolutePath))
            renderer.clearCache()
            applyFilter()
        } catch (_: Exception) {
            Toast.makeText(this, "Could not load image", Toast.LENGTH_SHORT).show()
        }
    }

    private class ChipVH(v: View) : RecyclerView.ViewHolder(v) {
        val tv: TextView = v.findViewById(R.id.tvTab)
    }
}
