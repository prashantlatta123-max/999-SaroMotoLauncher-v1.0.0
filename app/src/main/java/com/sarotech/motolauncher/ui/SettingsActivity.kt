package com.sarotech.motolauncher.ui

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.sarotech.motolauncher.LauncherApp
import com.sarotech.motolauncher.R
import com.sarotech.motolauncher.ui.adapters.SettingRow
import com.sarotech.motolauncher.ui.adapters.SettingsAdapter
import com.sarotech.motolauncher.util.ThemeHelper

class SettingsActivity : AppCompatActivity() {

    private lateinit var adapter: SettingsAdapter
    private var allRows: List<SettingRow.Action> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        val settings = LauncherApp.instance.prefs.loadSettings()
        ThemeHelper.applyAppTheme(this, settings)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }

        val rv: RecyclerView = findViewById(R.id.settingsRecycler)
        rv.layoutManager = LinearLayoutManager(this)
        adapter = SettingsAdapter()
        rv.adapter = adapter

        allRows = listOf(
            row(R.drawable.ic_theme, getString(R.string.cat_look), getString(R.string.cat_look_sub), "LOOK"),
            row(R.drawable.ic_icons, getString(R.string.cat_icons), getString(R.string.cat_icons_sub), "ICONS"),
            row(R.drawable.ic_home, getString(R.string.cat_home), getString(R.string.cat_home_sub), "HOME"),
            row(R.drawable.ic_drawer, getString(R.string.cat_drawer), getString(R.string.cat_drawer_sub), "DRAWER"),
            row(R.drawable.ic_gesture, getString(R.string.cat_gestures), getString(R.string.cat_gestures_sub), "GESTURES"),
            row(R.drawable.ic_smart, getString(R.string.cat_smart), getString(R.string.cat_smart_sub), "SMART"),
            row(R.drawable.ic_lock, getString(R.string.cat_privacy), getString(R.string.cat_privacy_sub), "PRIVACY"),
            row(R.drawable.ic_speed, getString(R.string.cat_system), getString(R.string.cat_system_sub), "SYSTEM"),
            row(R.drawable.ic_backup, getString(R.string.cat_backup), getString(R.string.cat_backup_sub), "BACKUP"),
            SettingRow.Action(
                iconRes = R.drawable.ic_info,
                title = getString(R.string.about_title),
                subtitle = getString(R.string.cat_about_sub),
                showChevron = true
            ) {
                startActivity(Intent(this, AboutActivity::class.java))
            }
        )
        adapter.submit(allRows)

        val etSearch: EditText = findViewById(R.id.etSettingsSearch)
        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val q = s?.toString()?.trim()?.lowercase().orEmpty()
                if (q.isEmpty()) {
                    adapter.submit(allRows)
                } else {
                    adapter.submit(allRows.filter {
                        it.title.lowercase().contains(q) || it.subtitle.lowercase().contains(q)
                    })
                }
            }
        })
    }

    private fun row(icon: Int, title: String, sub: String, section: String): SettingRow.Action {
        return SettingRow.Action(icon, title, sub, true) {
            startActivity(
                Intent(this, SettingsSubActivity::class.java)
                    .putExtra(SettingsSubActivity.EXTRA_SECTION, section)
                    .putExtra(SettingsSubActivity.EXTRA_TITLE, title)
            )
        }
    }
}
