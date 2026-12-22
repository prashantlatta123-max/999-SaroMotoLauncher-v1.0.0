package com.sarotech.motolauncher.ui.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.sarotech.motolauncher.LauncherApp
import com.sarotech.motolauncher.R
import com.sarotech.motolauncher.data.AppEntry
import com.sarotech.motolauncher.data.LauncherSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AppManagerAdapter(
    private val scope: CoroutineScope,
    private var settings: LauncherSettings,
    private val onAppClick: (AppEntry) -> Unit
) : RecyclerView.Adapter<AppManagerAdapter.VH>() {

    private var list: List<AppEntry> = emptyList()

    fun update(newList: List<AppEntry>, newSettings: LauncherSettings) {
        list = newList
        settings = newSettings
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_app_manager, parent, false)
        return VH(v)
    }

    override fun getItemCount(): Int = list.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val entry = list[position]
        val prefs = LauncherApp.instance.prefs
        val renderer = LauncherApp.instance.iconRenderer
        val ov = prefs.getOverride(entry.packageName)

        holder.tvName.text = ov?.customLabel?.takeIf { it.isNotBlank() } ?: entry.label
        holder.tvMeta.text = "${entry.packageName} • v${entry.versionName}"

        val tag = when {
            ov?.isHidden == true -> "Hidden"
            ov?.isLocked == true -> "Locked"
            ov?.isPaused == true -> "Paused"
            ov != null -> "Edited"
            else -> null
        }
        if (tag != null) {
            holder.tvTag.visibility = View.VISIBLE
            holder.tvTag.text = tag
        } else {
            holder.tvTag.visibility = View.GONE
        }

        holder.job?.cancel()
        val cached = renderer.getCached(entry.packageName, settings, ov)
        if (cached != null) {
            holder.ivIcon.setImageBitmap(cached)
        } else {
            holder.ivIcon.setImageDrawable(null)
            holder.job = scope.launch {
                val bmp = renderer.loadIcon(entry, settings, ov)
                withContext(Dispatchers.Main) {
                    if (holder.bindingAdapterPosition == position) {
                        holder.ivIcon.setImageBitmap(bmp)
                    }
                }
            }
        }

        holder.itemView.setOnClickListener { onAppClick(entry) }
    }

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val ivIcon: ImageView = v.findViewById(R.id.ivAppIcon)
        val tvName: TextView = v.findViewById(R.id.tvAppName)
        val tvMeta: TextView = v.findViewById(R.id.tvAppMeta)
        val tvTag: TextView = v.findViewById(R.id.tvAppTag)
        var job: Job? = null
    }
}
