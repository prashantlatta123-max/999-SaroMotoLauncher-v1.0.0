package com.sarotech.motolauncher.ui.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import androidx.recyclerview.widget.RecyclerView
import com.sarotech.motolauncher.R

sealed class SettingRow {
    data class Header(val title: String) : SettingRow()
    data class Action(
        val iconRes: Int,
        val title: String,
        val subtitle: String,
        val showChevron: Boolean = true,
        val onClick: () -> Unit
    ) : SettingRow()

    data class Toggle(
        val iconRes: Int,
        val title: String,
        val subtitle: String,
        val checked: Boolean,
        val onToggle: (Boolean) -> Unit
    ) : SettingRow()

    data class Slider(
        val title: String,
        val min: Int,
        val max: Int,
        val value: Int,
        val unit: String = "",
        val onChanged: (Int) -> Unit,
        val onFinished: (Int) -> Unit
    ) : SettingRow()
}

class SettingsAdapter(private var rows: List<SettingRow> = emptyList()) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    fun submit(newRows: List<SettingRow>) {
        rows = newRows
        notifyDataSetChanged()
    }

    override fun getItemViewType(position: Int): Int = when (rows[position]) {
        is SettingRow.Header -> TYPE_HEADER
        is SettingRow.Slider -> TYPE_SLIDER
        else -> TYPE_ROW
    }

    override fun getItemCount(): Int = rows.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inf = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_HEADER -> HeaderVH(inf.inflate(R.layout.item_settings_header, parent, false))
            TYPE_SLIDER -> SliderVH(inf.inflate(R.layout.item_settings_slider, parent, false))
            else -> RowVH(inf.inflate(R.layout.item_settings_row, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val row = rows[position]) {
            is SettingRow.Header -> (holder as HeaderVH).tv.text = row.title
            is SettingRow.Action -> {
                val h = holder as RowVH
                h.ivIcon.setImageResource(row.iconRes)
                h.tvTitle.text = row.title
                h.tvSub.text = row.subtitle
                h.sw.visibility = View.GONE
                h.ivChevron.visibility = if (row.showChevron) View.VISIBLE else View.GONE
                h.itemView.setOnClickListener { row.onClick() }
            }
            is SettingRow.Toggle -> {
                val h = holder as RowVH
                h.ivIcon.setImageResource(row.iconRes)
                h.tvTitle.text = row.title
                h.tvSub.text = row.subtitle
                h.ivChevron.visibility = View.GONE
                h.sw.visibility = View.VISIBLE
                h.sw.setOnCheckedChangeListener(null)
                h.sw.isChecked = row.checked
                h.sw.setOnCheckedChangeListener { _, isChecked -> row.onToggle(isChecked) }
                h.itemView.setOnClickListener { h.sw.isChecked = !h.sw.isChecked }
            }
            is SettingRow.Slider -> {
                val h = holder as SliderVH
                h.tvTitle.text = row.title
                h.tvVal.text = "${row.value}${row.unit}"
                h.sb.setOnSeekBarChangeListener(null)
                h.sb.max = (row.max - row.min).coerceAtLeast(1)
                h.sb.progress = (row.value - row.min).coerceIn(0, h.sb.max)
                h.sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                        val realVal = row.min + progress
                        h.tvVal.text = "$realVal${row.unit}"
                        if (fromUser) row.onChanged(realVal)
                    }
                    override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                    override fun onStopTrackingTouch(seekBar: SeekBar?) {
                        val realVal = row.min + (seekBar?.progress ?: 0)
                        row.onFinished(realVal)
                    }
                })
            }
        }
    }

    class HeaderVH(v: View) : RecyclerView.ViewHolder(v) {
        val tv: TextView = v.findViewById(R.id.tvHeader)
    }

    class RowVH(v: View) : RecyclerView.ViewHolder(v) {
        val ivIcon: ImageView = v.findViewById(R.id.ivRowIcon)
        val tvTitle: TextView = v.findViewById(R.id.tvRowTitle)
        val tvSub: TextView = v.findViewById(R.id.tvRowSub)
        val sw: SwitchCompat = v.findViewById(R.id.swRowToggle)
        val ivChevron: ImageView = v.findViewById(R.id.ivRowChevron)
    }

    class SliderVH(v: View) : RecyclerView.ViewHolder(v) {
        val tvTitle: TextView = v.findViewById(R.id.tvSliderTitle)
        val tvVal: TextView = v.findViewById(R.id.tvSliderValue)
        val sb: SeekBar = v.findViewById(R.id.sbSlider)
    }

    companion object {
        private const val TYPE_HEADER = 0
        private const val TYPE_ROW = 1
        private const val TYPE_SLIDER = 2
    }
}
