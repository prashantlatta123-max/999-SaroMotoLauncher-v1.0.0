package com.sarotech.motolauncher.ui.adapters

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.Environment
import android.os.StatFs
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.sarotech.motolauncher.LauncherApp
import com.sarotech.motolauncher.R
import com.sarotech.motolauncher.data.AppEntry
import com.sarotech.motolauncher.data.FolderData
import com.sarotech.motolauncher.data.LauncherSettings
import com.sarotech.motolauncher.ui.HiddenVaultActivity
import com.sarotech.motolauncher.ui.SettingsActivity
import com.sarotech.motolauncher.util.ThemeHelper
import kotlinx.coroutines.CoroutineScope
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class HomePagerAdapter(
    private val context: Context,
    private val scope: CoroutineScope,
    private var settings: LauncherSettings,
    private var pagesData: List<List<GridCell>>,
    private var selectedPackages: Set<String>,
    private val onAppClick: (AppEntry) -> Unit,
    private val onAppLongClick: (AppEntry, View) -> Unit,
    private val onAppSwipeUp: (AppEntry) -> Unit,
    private val onFolderClick: (FolderData) -> Unit,
    private val onToggleFocus: (Boolean) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    fun updateAll(newSettings: LauncherSettings, newPages: List<List<GridCell>>, selected: Set<String>) {
        settings = newSettings
        pagesData = newPages
        selectedPackages = selected
        notifyDataSetChanged()
    }

    override fun getItemViewType(position: Int): Int {
        return if (settings.showPersonalShelf && position == 0) TYPE_SHELF else TYPE_HOME
    }

    override fun getItemCount(): Int {
        val offset = if (settings.showPersonalShelf) 1 else 0
        return pagesData.size + offset
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == TYPE_SHELF) {
            ShelfVH(inflater.inflate(R.layout.view_personal_shelf, parent, false))
        } else {
            HomeVH(inflater.inflate(R.layout.item_home_page, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        if (holder is ShelfVH) {
            bindShelf(holder)
        } else if (holder is HomeVH) {
            val offset = if (settings.showPersonalShelf) 1 else 0
            val homeIdx = (position - offset).coerceAtLeast(0)
            bindHomePage(holder, homeIdx)
        }
    }

    private fun bindShelf(h: ShelfVH) {
        val prefs = LauncherApp.instance.prefs
        val currentNote = prefs.getShelfNote()
        if (h.etNote.text.toString() != currentNote) {
            h.etNote.setText(currentNote)
        }
        h.noteWatcher?.let { h.etNote.removeTextChangedListener(it) }
        val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                prefs.setShelfNote(s?.toString() ?: "")
            }
        }
        h.noteWatcher = watcher
        h.etNote.addTextChangedListener(watcher)

        // RAM usage
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        if (am != null) {
            val mi = ActivityManager.MemoryInfo()
            am.getMemoryInfo(mi)
            val totalGb = mi.totalMem / (1024f * 1024f * 1024f)
            val usedGb = (mi.totalMem - mi.availMem) / (1024f * 1024f * 1024f)
            val pct = ((usedGb / totalGb) * 100f).toInt().coerceIn(0, 100)
            h.tvRam.text = String.format(Locale.US, "Memory: %.1f / %.1f GB (%d%%)", usedGb, totalGb, pct)
            h.pbRam.progress = pct
        }

        // Storage usage
        try {
            val stat = StatFs(Environment.getDataDirectory().path)
            val totalGb = stat.totalBytes / (1024f * 1024f * 1024f)
            val usedGb = (stat.totalBytes - stat.availableBytes) / (1024f * 1024f * 1024f)
            val pct = ((usedGb / totalGb) * 100f).toInt().coerceIn(0, 100)
            h.tvStorage.text = String.format(Locale.US, "Storage: %.1f / %.1f GB (%d%%)", usedGb, totalGb, pct)
            h.pbStorage.progress = pct
        } catch (_: Exception) {
            h.tvStorage.text = "Storage: Unavailable"
        }

        h.swFocus.setOnCheckedChangeListener(null)
        h.swFocus.isChecked = settings.focusMode
        h.swFocus.setOnCheckedChangeListener { _, checked -> onToggleFocus(checked) }

        h.btnVault.setOnClickListener {
            context.startActivity(Intent(context, HiddenVaultActivity::class.java))
        }
        h.btnSettings.setOnClickListener {
            context.startActivity(Intent(context, SettingsActivity::class.java))
        }
    }

    private fun bindHomePage(h: HomeVH, homeIdx: Int) {
        val isMainPage = homeIdx == settings.defaultHomePage.coerceIn(0, (pagesData.size - 1).coerceAtLeast(0))

        // At a Glance strip
        if (isMainPage && settings.showAtAGlance) {
            h.atAGlanceBar.visibility = View.VISIBLE
            val dateStr = SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date())
            val bat = ThemeHelper.getBatteryPercent(context)
            h.tvGlanceDate.text = dateStr
            h.tvGlanceMeta.text = if (settings.focusMode) "Focus Mode ON • Battery $bat%" else "Battery $bat%"
        } else {
            h.atAGlanceBar.visibility = View.GONE
        }

        // Moto circular ring clock
        if (isMainPage && settings.showMotoClock) {
            h.clockInclude.visibility = View.VISIBLE
            val bat = ThemeHelper.getBatteryPercent(context)
            h.clockRing?.progress = bat
            h.tvWidgetBattery?.text = "$bat%"
        } else {
            h.clockInclude.visibility = View.GONE
        }

        val items = pagesData.getOrNull(homeIdx) ?: emptyList()
        h.grid.layoutManager = GridLayoutManager(context, settings.homeCols.coerceIn(4, 6))
        val adapter = AppGridAdapter(
            scope = scope,
            zone = CellZone.HOME,
            settings = settings,
            isListMode = false,
            onAppClick = onAppClick,
            onAppLongClick = onAppLongClick,
            onAppSwipeUp = onAppSwipeUp,
            onFolderClick = onFolderClick
        )
        h.grid.adapter = adapter
        adapter.updateData(items, settings, selectedPackages)
    }

    class ShelfVH(v: View) : RecyclerView.ViewHolder(v) {
        val etNote: EditText = v.findViewById(R.id.etShelfNote)
        val tvRam: TextView = v.findViewById(R.id.tvShelfRam)
        val pbRam: ProgressBar = v.findViewById(R.id.pbShelfRam)
        val tvStorage: TextView = v.findViewById(R.id.tvShelfStorage)
        val pbStorage: ProgressBar = v.findViewById(R.id.pbShelfStorage)
        val swFocus: SwitchCompat = v.findViewById(R.id.swShelfFocus)
        val btnVault: Button = v.findViewById(R.id.btnShelfVault)
        val btnSettings: Button = v.findViewById(R.id.btnShelfSettings)
        var noteWatcher: TextWatcher? = null
    }

    class HomeVH(v: View) : RecyclerView.ViewHolder(v) {
        val atAGlanceBar: LinearLayout = v.findViewById(R.id.atAGlanceBar)
        val tvGlanceDate: TextView = v.findViewById(R.id.tvGlanceDate)
        val tvGlanceMeta: TextView = v.findViewById(R.id.tvGlanceMeta)
        val clockInclude: View = v.findViewById(R.id.motoClockInclude)
        val clockRing: ProgressBar? = v.findViewById(R.id.clockBatteryRing)
        val tvWidgetBattery: TextView? = v.findViewById(R.id.tvWidgetBattery)
        val grid: RecyclerView = v.findViewById(R.id.homeGridRecycler)
    }

    companion object {
        private const val TYPE_SHELF = 0
        private const val TYPE_HOME = 1
    }
}
