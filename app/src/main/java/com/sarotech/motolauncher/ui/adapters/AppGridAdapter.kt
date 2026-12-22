package com.sarotech.motolauncher.ui.adapters

import android.annotation.SuppressLint
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.sarotech.motolauncher.LauncherApp
import com.sarotech.motolauncher.R
import com.sarotech.motolauncher.data.AppEntry
import com.sarotech.motolauncher.data.FolderData
import com.sarotech.motolauncher.data.LauncherSettings
import com.sarotech.motolauncher.services.BadgeNotificationListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed class GridCell {
    data class AppCell(val entry: AppEntry) : GridCell()
    data class FolderCell(val folder: FolderData, val firstEntry: AppEntry?) : GridCell()
}

enum class CellZone { HOME, DOCK, DRAWER, FOLDER }

class AppGridAdapter(
    private val scope: CoroutineScope,
    private val zone: CellZone,
    private var settings: LauncherSettings,
    private val isListMode: Boolean = false,
    private val onAppClick: (AppEntry) -> Unit,
    private val onAppLongClick: (AppEntry, View) -> Unit,
    private val onAppSwipeUp: ((AppEntry) -> Unit)? = null,
    private val onFolderClick: ((FolderData) -> Unit)? = null
) : RecyclerView.Adapter<AppGridAdapter.VH>() {

    private var items: List<GridCell> = emptyList()
    private var selectedPackages: Set<String> = emptySet()
    private var customTypeface: Typeface? = null

    init {
        reloadCustomFont()
    }

    fun updateData(newItems: List<GridCell>, newSettings: LauncherSettings, selected: Set<String> = emptySet()) {
        items = newItems
        settings = newSettings
        selectedPackages = selected
        reloadCustomFont()
        notifyDataSetChanged()
    }

    private fun reloadCustomFont() {
        val path = settings.customFontUri
        customTypeface = if (!LauncherApp.instance.prefs.isSafeMode() && !path.isNullOrBlank()) {
            try {
                val f = File(path)
                if (f.exists()) Typeface.createFromFile(f) else null
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val layoutId = if (isListMode) R.layout.item_app_list else R.layout.item_app_icon
        val view = LayoutInflater.from(parent.context).inflate(layoutId, parent, false)
        return VH(view)
    }

    override fun getItemCount(): Int = items.size

    @SuppressLint("ClickableViewAccessibility")
    override fun onBindViewHolder(holder: VH, position: Int) {
        val cell = items[position]
        val prefs = LauncherApp.instance.prefs
        val renderer = LauncherApp.instance.iconRenderer
        val density = holder.itemView.resources.displayMetrics.density

        holder.loadJob?.cancel()
        holder.tvBadge.visibility = View.GONE
        holder.ivSelected?.visibility = View.GONE
        holder.viewNewDot?.visibility = View.GONE

        val baseScale = when (zone) {
            CellZone.HOME -> settings.homeIconScale
            CellZone.DOCK -> settings.dockIconScale
            CellZone.DRAWER -> settings.drawerIconScale
            CellZone.FOLDER -> settings.folderIconScale
        }
        val showLabel = when (zone) {
            CellZone.HOME -> settings.showHomeLabels
            CellZone.DOCK -> settings.showDockLabels
            CellZone.DRAWER -> settings.showDrawerLabels
            CellZone.FOLDER -> true
        }

        when (cell) {
            is GridCell.AppCell -> {
                val entry = cell.entry
                val ov = prefs.getOverride(entry.packageName)
                val finalScale = (ov?.overrideScale ?: baseScale).coerceIn(0.6f, 1.4f)
                val iconDp = if (isListMode) 40f else (52f * finalScale)
                val lp = holder.ivIcon.layoutParams
                lp.width = (iconDp * density).toInt()
                lp.height = (iconDp * density).toInt()
                holder.ivIcon.layoutParams = lp

                val rawLabel = ov?.customLabel?.takeIf { it.isNotBlank() } ?: entry.label
                val finalLabel = if (settings.labelUppercase) rawLabel.uppercase() else rawLabel
                if (!isListMode && (!showLabel || ov?.hideLabel == true)) {
                    holder.tvLabel.visibility = View.GONE
                } else {
                    holder.tvLabel.visibility = View.VISIBLE
                    holder.tvLabel.text = finalLabel
                    holder.tvLabel.textSize = settings.labelSizeSp.coerceIn(8f, 18f)
                    holder.tvLabel.maxLines = settings.labelMaxLines.coerceIn(1, 2)
                    customTypeface?.let { holder.tvLabel.typeface = it }
                    val lightText = zone == CellZone.HOME || zone == CellZone.DOCK
                    if (lightText) {
                        holder.tvLabel.setTextColor(Color.WHITE)
                        holder.tvLabel.setShadowLayer(4f, 0f, 1f, Color.parseColor("#B3000000"))
                    }
                }

                // Notification Badge
                val count = BadgeNotificationListener.getCount(entry.packageName)
                if (count > 0 && settings.badgeMode != "OFF") {
                    holder.tvBadge.visibility = View.VISIBLE
                    holder.tvBadge.text = if (settings.badgeMode == "COUNT") count.coerceAtMost(99).toString() else ""
                    val blp = holder.tvBadge.layoutParams
                    if (blp is FrameLayout.LayoutParams) {
                        blp.gravity = if (settings.badgeCorner == "TOP_START") Gravity.TOP or Gravity.START else Gravity.TOP or Gravity.END
                        holder.tvBadge.layoutParams = blp
                    }
                }

                // New dot indicator (drawer only)
                if (zone == CellZone.DRAWER && settings.showNewDot) {
                    val isNew = !prefs.loadSeenPackages().contains(entry.packageName) &&
                        (System.currentTimeMillis() - entry.installTime) < 7L * 24 * 60 * 60 * 1000L
                    if (isNew) holder.viewNewDot?.visibility = View.VISIBLE
                }

                // Multi-select check
                if (selectedPackages.contains(entry.packageName)) {
                    holder.ivSelected?.visibility = View.VISIBLE
                }

                // Fast memory cache hit first
                val cached = renderer.getCached(entry.packageName, settings, ov)
                if (cached != null) {
                    holder.ivIcon.setImageBitmap(cached)
                } else {
                    holder.ivIcon.setImageDrawable(null)
                    holder.loadJob = scope.launch {
                        val bmp = renderer.loadIcon(entry, settings, ov)
                        withContext(Dispatchers.Main) {
                            if (holder.bindingAdapterPosition == position) {
                                holder.ivIcon.setImageBitmap(bmp)
                            }
                        }
                    }
                }

                // Optional swipe-up dual-action on icon
                if (onAppSwipeUp != null && !ov?.swipeUpPackage.isNullOrBlank()) {
                    var startY = 0f
                    var triggered = false
                    holder.itemView.setOnTouchListener { _, ev ->
                        when (ev.actionMasked) {
                            MotionEvent.ACTION_DOWN -> {
                                startY = ev.y
                                triggered = false
                            }
                            MotionEvent.ACTION_MOVE -> {
                                if (!triggered && startY - ev.y > 75f) {
                                    triggered = true
                                    onAppSwipeUp.invoke(entry)
                                    return@setOnTouchListener true
                                }
                            }
                        }
                        false
                    }
                } else {
                    holder.itemView.setOnTouchListener(null)
                }

                holder.itemView.setOnClickListener { onAppClick(entry) }
                holder.itemView.setOnLongClickListener { v ->
                    onAppLongClick(entry, v)
                    true
                }
            }

            is GridCell.FolderCell -> {
                val folder = cell.folder
                holder.ivIcon.setImageResource(R.drawable.ic_folder)
                val iconDp = 50f * baseScale.coerceIn(0.6f, 1.3f)
                val lp = holder.ivIcon.layoutParams
                lp.width = (iconDp * density).toInt()
                lp.height = (iconDp * density).toInt()
                holder.ivIcon.layoutParams = lp
                holder.ivIcon.setPadding(12, 12, 12, 12)
                holder.ivIcon.setBackgroundResource(R.drawable.bg_card_flat)

                holder.tvLabel.visibility = if (showLabel) View.VISIBLE else View.GONE
                holder.tvLabel.text = folder.name
                holder.tvLabel.textSize = settings.labelSizeSp.coerceIn(8f, 18f)
                holder.tvLabel.setTextColor(Color.WHITE)
                holder.itemView.setOnTouchListener(null)
                holder.itemView.setOnClickListener { onFolderClick?.invoke(folder) }
                holder.itemView.setOnLongClickListener {
                    onFolderClick?.invoke(folder)
                    true
                }
            }
        }
    }

    class VH(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val ivIcon: ImageView = itemView.findViewById(R.id.ivIcon)
        val tvLabel: TextView = itemView.findViewById(R.id.tvLabel)
        val tvBadge: TextView = itemView.findViewById(R.id.tvBadge)
        val ivSelected: ImageView? = itemView.findViewById(R.id.ivSelected)
        val viewNewDot: View? = itemView.findViewById(R.id.viewNewDot)
        var loadJob: Job? = null
    }
}
