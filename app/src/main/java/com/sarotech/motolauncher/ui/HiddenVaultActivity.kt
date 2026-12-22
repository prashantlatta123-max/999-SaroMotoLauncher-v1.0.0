package com.sarotech.motolauncher.ui

import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.sarotech.motolauncher.LauncherApp
import com.sarotech.motolauncher.R
import com.sarotech.motolauncher.data.AppRepository
import com.sarotech.motolauncher.ui.adapters.AppGridAdapter
import com.sarotech.motolauncher.ui.adapters.CellZone
import com.sarotech.motolauncher.ui.adapters.GridCell
import com.sarotech.motolauncher.ui.dialogs.EditAppBottomSheet
import com.sarotech.motolauncher.util.ThemeHelper

class HiddenVaultActivity : AppCompatActivity() {

    private val prefs get() = LauncherApp.instance.prefs
    private lateinit var repo: AppRepository
    private lateinit var rv: RecyclerView
    private lateinit var tvEmpty: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        val settings = prefs.loadSettings()
        ThemeHelper.applyAppTheme(this, settings)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_hidden_vault)

        repo = AppRepository(this)
        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }
        rv = findViewById(R.id.vaultRecycler)
        tvEmpty = findViewById(R.id.tvVaultEmpty)
        rv.layoutManager = GridLayoutManager(this, 4)

        if (settings.biometricLockEnabled) {
            authenticate()
        } else {
            loadHiddenApps()
        }
    }

    private fun authenticate() {
        val bm = BiometricManager.from(this)
        val ok = bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
        if (ok != BiometricManager.BIOMETRIC_SUCCESS) {
            loadHiddenApps()
            return
        }
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    loadHiddenApps()
                }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    finish()
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(getString(R.string.hidden_vault))
            .setSubtitle(getString(R.string.vault_subtitle))
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
            .build()
        prompt.authenticate(info)
    }

    private fun loadHiddenApps() {
        val s = prefs.loadSettings()
        val overrides = prefs.loadOverrides()
        val hidden = repo.getAllApps().filter { overrides[it.packageName]?.isHidden == true }
        tvEmpty.visibility = if (hidden.isEmpty()) View.VISIBLE else View.GONE

        val adapter = AppGridAdapter(
            scope = lifecycleScope,
            zone = CellZone.DRAWER,
            settings = s,
            isListMode = false,
            onAppClick = { entry ->
                prefs.recordAppLaunch(entry.packageName)
                repo.launchApp(entry.packageName, entry.className)
            },
            onAppLongClick = { entry, _ ->
                EditAppBottomSheet.show(
                    context = this,
                    scope = lifecycleScope,
                    entry = entry,
                    onRequestGalleryIcon = {},
                    onSaved = { loadHiddenApps() }
                )
            }
        )
        rv.adapter = adapter
        adapter.updateData(hidden.map { GridCell.AppCell(it) }, s)
    }
}
