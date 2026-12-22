package com.sarotech.motolauncher.ui

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.LauncherApps
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.sarotech.motolauncher.LauncherApp
import com.sarotech.motolauncher.R
import com.sarotech.motolauncher.data.AppEntry
import com.sarotech.motolauncher.data.AppRepository
import com.sarotech.motolauncher.data.FolderData
import com.sarotech.motolauncher.data.HomePlacement
import com.sarotech.motolauncher.data.InstantSearchResult
import com.sarotech.motolauncher.data.LauncherSettings
import com.sarotech.motolauncher.search.UniversalSearchEngine
import com.sarotech.motolauncher.services.BadgeNotificationListener
import com.sarotech.motolauncher.services.LauncherAccessibilityService
import com.sarotech.motolauncher.ui.adapters.AppGridAdapter
import com.sarotech.motolauncher.ui.adapters.CellZone
import com.sarotech.motolauncher.ui.adapters.GridCell
import com.sarotech.motolauncher.ui.adapters.HomePagerAdapter
import com.sarotech.motolauncher.ui.dialogs.EditAppBottomSheet
import com.sarotech.motolauncher.ui.dialogs.FolderDialog
import com.sarotech.motolauncher.util.GestureHelper
import com.sarotech.motolauncher.util.HapticsHelper
import com.sarotech.motolauncher.util.ThemeHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.abs

class MainActivity : AppCompatActivity() {

    private val prefs get() = LauncherApp.instance.prefs
    private val renderer get() = LauncherApp.instance.iconRenderer
    private lateinit var repo: AppRepository
    private lateinit var searchEngine: UniversalSearchEngine
    private lateinit var gestureHelper: GestureHelper

    private var settings = LauncherSettings()
    private var allApps: List<AppEntry> = emptyList()
    private var drawerOpen = false
    private var activeTab = "All"
    private var currentSearchQuery = ""
    private var currentInstant: InstantSearchResult? = null
    private val selectedPackages = mutableSetOf<String>()
    private var multiSelectMode = false
    private var pendingGalleryPkg: String? = null

    private lateinit var rootContainer: FrameLayout
    private lateinit var wallpaperDimOverlay: View
    private lateinit var homePager: ViewPager2
    private lateinit var safeModeBanner: TextView
    private lateinit var multiSelectBar: LinearLayout
    private lateinit var tvSelectedCount: TextView
    private lateinit var pageIndicatorRow: LinearLayout
    private lateinit var dockPill: LinearLayout
    private lateinit var dockRecycler: RecyclerView
    private lateinit var homeSearchPill: LinearLayout
    private lateinit var appDrawerOverlay: FrameLayout
    private lateinit var drawerBackdrop: View
    private lateinit var drawerContent: LinearLayout
    private lateinit var drawerSearchBarTop: LinearLayout
    private lateinit var etDrawerSearchTop: EditText
    private lateinit var btnDrawerClearTop: ImageView
    private lateinit var drawerSearchBarBottom: LinearLayout
    private lateinit var etDrawerSearchBottom: EditText
    private lateinit var btnDrawerClearBottom: ImageView
    private lateinit var instantResultCard: LinearLayout
    private lateinit var tvInstantTitle: TextView
    private lateinit var tvInstantSub: TextView
    private lateinit var drawerTabsRecycler: RecyclerView
    private lateinit var suggestedAppsRecycler: RecyclerView
    private lateinit var drawerAppsRecycler: RecyclerView
    private lateinit var tvDrawerEmpty: TextView
    private lateinit var azFastScroller: TextView
    private lateinit var tvFastScrollBubble: TextView

    private lateinit var homePagerAdapter: HomePagerAdapter
    private lateinit var dockAdapter: AppGridAdapter
    private lateinit var suggestedAdapter: AppGridAdapter
    private var drawerAdapter: AppGridAdapter? = null

    private val galleryPicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val pkg = pendingGalleryPkg ?: return@registerForActivityResult
        pendingGalleryPkg = null
        if (uri != null) {
            saveCustomIconFromUri(pkg, uri)
        }
    }

    private val prefsListener: () -> Unit = {
        runOnUiThread {
            reloadUiState()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        settings = prefs.loadSettings()
        ThemeHelper.applyAppTheme(this, settings, isHome = true)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        repo = AppRepository(this)
        searchEngine = UniversalSearchEngine(this)

        bindViews()
        ThemeHelper.configureEdgeToEdge(this, rootContainer, settings.hideStatusBar)

        gestureHelper = GestureHelper(
            context = this,
            onDoubleTap = { executeAction(settings.gestureDoubleTap) },
            onSwipeUp = { executeAction(settings.gestureSwipeUp) },
            onSwipeDown = { executeAction(settings.gestureSwipeDown) },
            onPinchIn = { executeAction(settings.gesturePinchIn) },
            onTwoFingerSwipe = { executeAction(settings.gestureTwoFinger) }
        )

        setupBackHandler()
        setupListeners()
        loadAppsAsync(forceRefresh = true)

        prefs.addChangeListener(prefsListener)
        BadgeNotificationListener.onCountsUpdated = {
            runOnUiThread { refreshVisibleListsOnly() }
        }
    }

    override fun onResume() {
        super.onResume()
        val latest = prefs.loadSettings()
        if (latest.themeMode != settings.themeMode || latest.language != settings.language) {
            recreate()
            return
        }
        settings = latest
        requestedOrientation = if (settings.autoRotateHome) {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        loadAppsAsync(forceRefresh = true)
    }

    override fun onDestroy() {
        prefs.removeChangeListener(prefsListener)
        BadgeNotificationListener.onCountsUpdated = null
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (drawerOpen) {
            closeDrawer()
        } else {
            val offset = if (settings.showPersonalShelf) 1 else 0
            val defaultIdx = (settings.defaultHomePage + offset).coerceIn(0, (homePagerAdapter.itemCount - 1).coerceAtLeast(0))
            if (homePager.currentItem == defaultIdx) {
                executeAction(settings.gestureHomeOnDefault)
            } else {
                homePager.setCurrentItem(defaultIdx, true)
            }
        }
    }

    private fun bindViews() {
        rootContainer = findViewById(R.id.rootContainer)
        wallpaperDimOverlay = findViewById(R.id.wallpaperDimOverlay)
        homePager = findViewById(R.id.homePager)
        safeModeBanner = findViewById(R.id.safeModeBanner)
        multiSelectBar = findViewById(R.id.multiSelectBar)
        tvSelectedCount = findViewById(R.id.tvSelectedCount)
        pageIndicatorRow = findViewById(R.id.pageIndicatorRow)
        dockPill = findViewById(R.id.dockPill)
        dockRecycler = findViewById(R.id.dockRecycler)
        homeSearchPill = findViewById(R.id.homeSearchPill)
        appDrawerOverlay = findViewById(R.id.appDrawerOverlay)
        drawerBackdrop = findViewById(R.id.drawerBackdrop)
        drawerContent = findViewById(R.id.drawerContent)
        drawerSearchBarTop = findViewById(R.id.drawerSearchBarTop)
        etDrawerSearchTop = findViewById(R.id.etDrawerSearchTop)
        btnDrawerClearTop = findViewById(R.id.btnDrawerClearTop)
        drawerSearchBarBottom = findViewById(R.id.drawerSearchBarBottom)
        etDrawerSearchBottom = findViewById(R.id.etDrawerSearchBottom)
        btnDrawerClearBottom = findViewById(R.id.btnDrawerClearBottom)
        instantResultCard = findViewById(R.id.instantResultCard)
        tvInstantTitle = findViewById(R.id.tvInstantTitle)
        tvInstantSub = findViewById(R.id.tvInstantSub)
        drawerTabsRecycler = findViewById(R.id.drawerTabsRecycler)
        suggestedAppsRecycler = findViewById(R.id.suggestedAppsRecycler)
        drawerAppsRecycler = findViewById(R.id.drawerAppsRecycler)
        tvDrawerEmpty = findViewById(R.id.tvDrawerEmpty)
        azFastScroller = findViewById(R.id.azFastScroller)
        tvFastScrollBubble = findViewById(R.id.tvFastScrollBubble)

        homePagerAdapter = HomePagerAdapter(
            context = this,
            scope = lifecycleScope,
            settings = settings,
            pagesData = emptyList(),
            selectedPackages = selectedPackages,
            onAppClick = { handleAppTap(it) },
            onAppLongClick = { entry, anchor -> showAppContextMenu(entry, anchor) },
            onAppSwipeUp = { entry -> handleAppSwipeUp(entry) },
            onFolderClick = { folder -> openFolder(folder) },
            onToggleFocus = { enabled ->
                prefs.saveSettings(settings.copy(focusMode = enabled))
            }
        )
        homePager.adapter = homePagerAdapter

        dockAdapter = AppGridAdapter(
            scope = lifecycleScope,
            zone = CellZone.DOCK,
            settings = settings,
            isListMode = false,
            onAppClick = { handleAppTap(it) },
            onAppLongClick = { entry, anchor -> showAppContextMenu(entry, anchor) },
            onAppSwipeUp = { entry -> handleAppSwipeUp(entry) }
        )
        dockRecycler.adapter = dockAdapter

        suggestedAdapter = AppGridAdapter(
            scope = lifecycleScope,
            zone = CellZone.DRAWER,
            settings = settings,
            isListMode = false,
            onAppClick = { handleAppTap(it) },
            onAppLongClick = { entry, anchor -> showAppContextMenu(entry, anchor) }
        )
        suggestedAppsRecycler.adapter = suggestedAdapter
    }

    private fun setupBackHandler() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    multiSelectMode -> cancelMultiSelect()
                    drawerOpen -> closeDrawer()
                    else -> {
                        val offset = if (settings.showPersonalShelf) 1 else 0
                        val target = (settings.defaultHomePage + offset).coerceIn(0, (homePagerAdapter.itemCount - 1).coerceAtLeast(0))
                        if (homePager.currentItem != target) homePager.setCurrentItem(target, true)
                    }
                }
            }
        })
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupListeners() {
        safeModeBanner.setOnClickListener {
            MaterialAlertDialogBuilder(this)
                .setTitle("Safe Mode")
                .setMessage("Repeated crashes were detected, so custom icons, fonts, and blur were paused. Exit Safe Mode after checking Settings.")
                .setPositiveButton("Exit Safe Mode") { _, _ ->
                    prefs.setSafeMode(false)
                    safeModeBanner.visibility = View.GONE
                    reloadUiState()
                }
                .setNegativeButton("Open About") { _, _ ->
                    startActivity(Intent(this, AboutActivity::class.java))
                }
                .show()
        }

        findViewById<View>(R.id.btnCancelMulti).setOnClickListener { cancelMultiSelect() }
        findViewById<View>(R.id.btnRemoveSelected).setOnClickListener {
            val list = prefs.loadHomePlacements().filterNot { it.packageName != null && selectedPackages.contains(it.packageName) }
            prefs.saveHomePlacements(list)
            cancelMultiSelect()
        }
        findViewById<View>(R.id.btnMoveToFolder).setOnClickListener {
            if (selectedPackages.isNotEmpty()) {
                val id = UUID.randomUUID().toString()
                val folders = prefs.loadFolders()
                folders[id] = FolderData(id = id, name = "Folder", packages = selectedPackages.toList())
                prefs.saveFolders(folders)
                val placements = prefs.loadHomePlacements().filterNot { it.packageName != null && selectedPackages.contains(it.packageName) }.toMutableList()
                val curPage = (homePager.currentItem - if (settings.showPersonalShelf) 1 else 0).coerceAtLeast(0)
                placements.add(HomePlacement(id = UUID.randomUUID().toString(), page = curPage, type = "FOLDER", folderId = id))
                prefs.saveHomePlacements(placements)
                cancelMultiSelect()
            }
        }

        homeSearchPill.setOnClickListener { openDrawer(focusSearch = true) }
        findViewById<View>(R.id.btnHomeSettings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        findViewById<View>(R.id.btnDrawerSettingsTop).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        findViewById<View>(R.id.btnDrawerSettingsBottom).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        findViewById<View>(R.id.drawerHandle).setOnClickListener { closeDrawer() }

        btnDrawerClearTop.setOnClickListener {
            etDrawerSearchTop.setText("")
            etDrawerSearchBottom.setText("")
        }
        btnDrawerClearBottom.setOnClickListener {
            etDrawerSearchTop.setText("")
            etDrawerSearchBottom.setText("")
        }

        val searchWatcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val q = s?.toString() ?: ""
                if (q != currentSearchQuery) {
                    currentSearchQuery = q
                    btnDrawerClearTop.visibility = if (q.isEmpty()) View.GONE else View.VISIBLE
                    btnDrawerClearBottom.visibility = if (q.isEmpty()) View.GONE else View.VISIBLE
                    refreshDrawer()
                }
            }
        }
        etDrawerSearchTop.addTextChangedListener(searchWatcher)
        etDrawerSearchBottom.addTextChangedListener(searchWatcher)

        val editorAction = TextView.OnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                currentInstant?.let { handleInstantResult(it) }
                true
            } else {
                false
            }
        }
        etDrawerSearchTop.setOnEditorActionListener(editorAction)
        etDrawerSearchBottom.setOnEditorActionListener(editorAction)

        instantResultCard.setOnClickListener {
            currentInstant?.let { handleInstantResult(it) }
        }

        // Auto-dismiss keyboard when scrolling drawer list
        drawerAppsRecycler.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                if (newState == RecyclerView.SCROLL_STATE_DRAGGING) {
                    hideKeyboard()
                }
            }
        })

        // A-Z Haptic Fast Scroller
        azFastScroller.setOnTouchListener { v, event ->
            val h = v.height.coerceAtLeast(1)
            val idx = ((event.y / h) * 26f).toInt().coerceIn(0, 25)
            val letter = ('A' + idx)
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    tvFastScrollBubble.visibility = View.VISIBLE
                    if (tvFastScrollBubble.text.toString() != letter.toString()) {
                        tvFastScrollBubble.text = letter.toString()
                        HapticsHelper.perform(this, settings.hapticLevel)
                        scrollDrawerToLetter(letter)
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    tvFastScrollBubble.visibility = View.GONE
                    true
                }
                else -> false
            }
        }

        homePager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                updatePageIndicators(position)
            }
        })
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (!drawerOpen && !multiSelectMode) {
            gestureHelper.onTouchEvent(ev)
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun loadAppsAsync(forceRefresh: Boolean) {
        lifecycleScope.launch {
            val loaded = withContext(Dispatchers.Default) {
                repo.getAllApps(forceRefresh)
            }
            allApps = loaded
            if (!prefs.isSetupSeeded() && loaded.isNotEmpty()) {
                seedInitialLayout(loaded)
                prefs.setSetupSeeded()
            }
            reloadUiState()
        }
    }

    private fun seedInitialLayout(apps: List<AppEntry>) {
        // Pick common default dock apps first
        val preferredDock = listOf("dialer", "phone", "messaging", "mms", "chrome", "camera", "whatsapp")
        val dock = mutableListOf<String>()
        for (kw in preferredDock) {
            val match = apps.firstOrNull {
                !dock.contains(it.packageName) &&
                    (it.packageName.lowercase().contains(kw) || it.label.lowercase().contains(kw))
            }
            if (match != null) dock.add(match.packageName)
            if (dock.size >= 5) break
        }
        if (dock.size < 4) {
            apps.take(5).forEach { if (!dock.contains(it.packageName)) dock.add(it.packageName) }
        }
        prefs.saveDockPackages(dock)

        // Seed 8 clean apps on page 0
        val homePkgs = apps.map { it.packageName }.filterNot { dock.contains(it) }.take(8)
        val placements = homePkgs.map { pkg ->
            HomePlacement(id = UUID.randomUUID().toString(), page = 0, type = "APP", packageName = pkg)
        }
        prefs.saveHomePlacements(placements)
    }

    private fun reloadUiState() {
        settings = prefs.loadSettings()
        val saverActive = ThemeHelper.isBatterySaverTriggered(this, settings)

        safeModeBanner.visibility = if (prefs.isSafeMode()) View.VISIBLE else View.GONE

        // Wallpaper dim overlay
        val dimAlpha = if (settings.themeMode == "LIGHT") 0f else (settings.wallpaperDimPercent / 100f).coerceIn(0f, 0.65f)
        wallpaperDimOverlay.alpha = dimAlpha

        // Apply PageTransformer transitions
        applyPageTransformer(if (saverActive) "SLIDE" else settings.pageTransition)

        // Dock styling
        dockPill.visibility = if (settings.showDock) View.VISIBLE else View.GONE
        homeSearchPill.visibility = if (settings.showHomeSearchBar) View.VISIBLE else View.GONE
        val dockBg = dockPill.background?.mutate()
        dockBg?.alpha = ((settings.dockBgAlphaPercent * 255) / 100).coerceIn(0, 255)

        val dockList = prefs.loadDockPackages()
            .take(settings.dockCount.coerceIn(4, 7))
            .mapNotNull { pkg -> allApps.firstOrNull { it.packageName == pkg } }
            .map { GridCell.AppCell(it) }
        dockRecycler.layoutManager = GridLayoutManager(this, dockList.size.coerceAtLeast(1))
        dockAdapter.updateData(dockList, settings, selectedPackages)

        // Build Home Pages
        val folders = prefs.loadFolders()
        val placements = prefs.loadHomePlacements()
        val pageCount = settings.homePageCount.coerceIn(1, 5)
        val pages = (0 until pageCount).map { pageIdx ->
            placements.filter { it.page == pageIdx }.mapNotNull { p ->
                when (p.type) {
                    "FOLDER" -> {
                        val f = p.folderId?.let { folders[it] } ?: return@mapNotNull null
                        val first = f.packages.firstOrNull()?.let { pkg -> allApps.firstOrNull { it.packageName == pkg } }
                        GridCell.FolderCell(f, first)
                    }
                    else -> {
                        val entry = p.packageName?.let { pkg -> allApps.firstOrNull { it.packageName == pkg } }
                            ?: return@mapNotNull null
                        if (prefs.getOverride(entry.packageName)?.isHidden == true) return@mapNotNull null
                        GridCell.AppCell(entry)
                    }
                }
            }
        }
        homePagerAdapter.updateAll(settings, pages, selectedPackages)
        updatePageIndicators(homePager.currentItem)

        // Search bar position inside drawer
        val bottomSearch = settings.searchBarPosition == "BOTTOM"
        drawerSearchBarBottom.visibility = if (bottomSearch) View.VISIBLE else View.GONE
        drawerSearchBarTop.visibility = if (bottomSearch) View.GONE else View.VISIBLE

        // A-Z scroller side
        val azLp = azFastScroller.layoutParams
        if (azLp is FrameLayout.LayoutParams) {
            azLp.gravity = (if (settings.azScrollerSide == "LEFT") Gravity.START else Gravity.END) or Gravity.CENTER_VERTICAL
            azFastScroller.layoutParams = azLp
        }

        // Bezel-less backdrop radial glow & dark AMOLED vignette
        val vigAlpha = ((settings.drawerVignettePercent * 255) / 100).coerceIn(100, 255)
        val accent = ThemeHelper.extractWallpaperAccent(this)
        val centerAlpha = ((settings.drawerCenterTintPercent * 255) / 100).coerceIn(0, 120)
        val edgeColor = if (settings.themeMode == "LIGHT") {
            Color.argb(vigAlpha, 248, 250, 252)
        } else {
            Color.argb(vigAlpha, 0, 0, 0)
        }
        val centerColor = Color.argb(centerAlpha, Color.red(accent), Color.green(accent), Color.blue(accent))
        drawerBackdrop.background = GradientDrawable().apply {
            gradientType = GradientDrawable.RADIAL_GRADIENT
            gradientRadius = resources.displayMetrics.heightPixels * 0.6f
            colors = intArrayOf(centerColor, edgeColor)
        }

        // Optional Android 12 RenderEffect real blur on home behind drawer
        if (!saverActive && !prefs.isSafeMode() && settings.drawerBlurMode == "REAL_BLUR" && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            homePager.setRenderEffect(
                if (drawerOpen) RenderEffect.createBlurEffect(24f, 24f, Shader.TileMode.CLAMP) else null
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            homePager.setRenderEffect(null)
        }

        refreshDrawer()
    }

    private fun refreshVisibleListsOnly() {
        homePagerAdapter.notifyDataSetChanged()
        dockAdapter.notifyDataSetChanged()
        drawerAdapter?.notifyDataSetChanged()
    }

    private fun updatePageIndicators(activePos: Int) {
        pageIndicatorRow.removeAllViews()
        val count = homePagerAdapter.itemCount
        if (count <= 1) return
        val density = resources.displayMetrics.density
        for (i in 0 until count) {
            val dot = View(this)
            val isAct = i == activePos
            val lp = LinearLayout.LayoutParams(
                ((if (isAct) 14 else 6) * density).toInt(),
                (6 * density).toInt()
            ).apply {
                marginStart = (3 * density).toInt()
                marginEnd = (3 * density).toInt()
            }
            dot.layoutParams = lp
            dot.setBackgroundResource(if (isAct) R.drawable.bg_chip_selected else R.drawable.bg_chip)
            pageIndicatorRow.addView(dot)
        }
    }

    private fun applyPageTransformer(type: String) {
        homePager.setPageTransformer { page, pos ->
            when (type) {
                "FADE" -> {
                    page.translationX = -pos * page.width
                    page.alpha = 1f - abs(pos)
                }
                "DEPTH" -> {
                    if (pos <= 0f) {
                        page.alpha = 1f
                        page.translationX = 0f
                        page.scaleX = 1f
                        page.scaleY = 1f
                    } else if (pos <= 1f) {
                        page.alpha = 1f - pos
                        page.translationX = page.width * -pos
                        val scale = 0.85f + (1f - 0.85f) * (1f - abs(pos))
                        page.scaleX = scale
                        page.scaleY = scale
                    }
                }
                "CUBE" -> {
                    page.pivotX = if (pos < 0f) page.width.toFloat() else 0f
                    page.rotationY = -45f * pos
                }
                else -> {
                    page.alpha = 1f
                    page.rotationY = 0f
                    page.scaleX = 1f
                    page.scaleY = 1f
                    page.translationX = 0f
                }
            }
        }
    }

    private fun openDrawer(focusSearch: Boolean = false) {
        if (drawerOpen) return
        drawerOpen = true
        HapticsHelper.perform(this, settings.hapticLevel)
        appDrawerOverlay.visibility = View.VISIBLE
        appDrawerOverlay.alpha = 0f
        drawerContent.translationY = 120f
        val dur = if (settings.launchAnimSpeed == "INSTANT") 0L else 180L
        appDrawerOverlay.animate().alpha(1f).setDuration(dur).start()
        drawerContent.animate().translationY(0f).setDuration(dur).start()

        if (!ThemeHelper.isBatterySaverTriggered(this, settings) && !prefs.isSafeMode() &&
            settings.drawerBlurMode == "REAL_BLUR" && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        ) {
            homePager.setRenderEffect(RenderEffect.createBlurEffect(24f, 24f, Shader.TileMode.CLAMP))
        }

        refreshDrawer()
        if (focusSearch || settings.autoOpenKeyboard) {
            val targetEt = if (settings.searchBarPosition == "BOTTOM") etDrawerSearchBottom else etDrawerSearchTop
            targetEt.requestFocus()
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(targetEt, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun closeDrawer() {
        if (!drawerOpen) return
        drawerOpen = false
        hideKeyboard()
        val dur = if (settings.launchAnimSpeed == "INSTANT") 0L else 150L
        appDrawerOverlay.animate().alpha(0f).setDuration(dur).withEndAction {
            appDrawerOverlay.visibility = View.GONE
            etDrawerSearchTop.setText("")
            etDrawerSearchBottom.setText("")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                homePager.setRenderEffect(null)
            }
        }.start()
    }

    private fun refreshDrawer() {
        val overrides = prefs.loadOverrides()
        val visibleBase = allApps.filter { entry ->
            val ov = overrides[entry.packageName]
            if (ov?.isHidden == true) return@filter false
            if (settings.focusMode && ov?.isPaused == true) return@filter false
            true
        }

        // Category Tabs
        val tabs = mutableListOf("All")
        if (visibleBase.any { it.isWorkProfile }) tabs.add("Work")
        listOf("Study", "Social", "Media", "Finance", "Tools").forEach { cat ->
            if (visibleBase.any { it.category == cat }) tabs.add(cat)
        }
        if (settings.showDrawerTabs && tabs.size > 1) {
            drawerTabsRecycler.visibility = View.VISIBLE
            drawerTabsRecycler.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
            drawerTabsRecycler.adapter = object : RecyclerView.Adapter<TabVH>() {
                override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TabVH {
                    val v = LayoutInflater.from(parent.context).inflate(R.layout.item_drawer_tab, parent, false)
                    return TabVH(v)
                }
                override fun getItemCount(): Int = tabs.size
                override fun onBindViewHolder(holder: TabVH, position: Int) {
                    val name = tabs[position]
                    holder.tv.text = name
                    val active = name == activeTab
                    holder.tv.setBackgroundResource(if (active) R.drawable.bg_chip_selected else R.drawable.bg_chip)
                    holder.tv.setOnClickListener {
                        activeTab = name
                        refreshDrawer()
                    }
                }
            }
        } else {
            drawerTabsRecycler.visibility = View.GONE
            activeTab = "All"
        }

        // Local Suggested Apps Row
        val usage = prefs.loadUsageCounts()
        if (settings.showSuggestedRow && currentSearchQuery.isBlank() && usage.isNotEmpty()) {
            val top = usage.entries.sortedByDescending { it.value }
                .mapNotNull { u -> visibleBase.firstOrNull { it.packageName == u.key } }
                .take(4)
            if (top.isNotEmpty()) {
                suggestedAppsRecycler.visibility = View.VISIBLE
                suggestedAppsRecycler.layoutManager = GridLayoutManager(this, 4)
                suggestedAdapter.updateData(top.map { GridCell.AppCell(it) }, settings)
            } else {
                suggestedAppsRecycler.visibility = View.GONE
            }
        } else {
            suggestedAppsRecycler.visibility = View.GONE
        }

        // Filter & Sort
        val byTab = if (activeTab == "All") visibleBase else visibleBase.filter { it.category == activeTab }
        val filtered = searchEngine.filterApps(byTab, currentSearchQuery) { entry ->
            overrides[entry.packageName]?.customLabel?.takeIf { it.isNotBlank() } ?: entry.label
        }

        val sorted = if (currentSearchQuery.isNotBlank()) filtered else when (settings.drawerSort) {
            "RECENT" -> filtered.sortedByDescending { it.installTime }
            "UPDATED" -> filtered.sortedByDescending { it.updateTime }
            "MOST_USED" -> filtered.sortedByDescending { usage[it.packageName] ?: 0 }
            else -> filtered.sortedBy {
                (overrides[it.packageName]?.customLabel?.takeIf { s -> s.isNotBlank() } ?: it.label).lowercase()
            }
        }

        // Instant Search Card
        currentInstant = searchEngine.evaluateInstant(currentSearchQuery, settings)
        if (currentInstant != null && (currentSearchQuery.isNotBlank() || currentInstant!!.actionType in listOf("URL", "DIAL"))) {
            instantResultCard.visibility = View.VISIBLE
            tvInstantTitle.text = currentInstant!!.title
            tvInstantSub.text = currentInstant!!.subtitle
        } else {
            instantResultCard.visibility = View.GONE
        }

        val isList = settings.drawerLayout == "LIST"
        drawerAppsRecycler.layoutManager = when (settings.drawerLayout) {
            "LIST" -> LinearLayoutManager(this)
            "HORIZONTAL" -> GridLayoutManager(this, 4, GridLayoutManager.HORIZONTAL, false)
            else -> GridLayoutManager(this, settings.homeCols.coerceIn(4, 5))
        }
        drawerAdapter = AppGridAdapter(
            scope = lifecycleScope,
            zone = CellZone.DRAWER,
            settings = settings,
            isListMode = isList,
            onAppClick = { handleAppTap(it) },
            onAppLongClick = { entry, anchor -> showAppContextMenu(entry, anchor) }
        )
        drawerAppsRecycler.adapter = drawerAdapter
        drawerAdapter?.updateData(sorted.map { GridCell.AppCell(it) }, settings)
        tvDrawerEmpty.visibility = if (sorted.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun scrollDrawerToLetter(letter: Char) {
        val overrides = prefs.loadOverrides()
        val visible = allApps.filter { overrides[it.packageName]?.isHidden != true }
        val idx = visible.indexOfFirst {
            val l = overrides[it.packageName]?.customLabel?.takeIf { s -> s.isNotBlank() } ?: it.label
            l.uppercase().startsWith(letter)
        }
        if (idx >= 0) {
            drawerAppsRecycler.scrollToPosition(idx)
        }
    }

    private fun handleInstantResult(res: InstantSearchResult) {
        when (res.actionType) {
            "COPY" -> {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("Result", res.payload))
                Toast.makeText(this, "Copied: ${res.payload}", Toast.LENGTH_SHORT).show()
            }
            "URL" -> {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(res.payload)))
                    closeDrawer()
                } catch (_: Exception) {
                    Toast.makeText(this, "No browser found", Toast.LENGTH_SHORT).show()
                }
            }
            "DIAL" -> {
                startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${res.payload}")))
                closeDrawer()
            }
            "VAULT" -> {
                closeDrawer()
                startActivity(Intent(this, HiddenVaultActivity::class.java))
            }
        }
    }

    private fun handleAppTap(entry: AppEntry) {
        if (multiSelectMode) {
            if (!selectedPackages.add(entry.packageName)) selectedPackages.remove(entry.packageName)
            tvSelectedCount.text = "${selectedPackages.size} selected"
            if (selectedPackages.isEmpty()) cancelMultiSelect() else reloadUiState()
            return
        }

        val ov = prefs.getOverride(entry.packageName)
        if (ov?.isLocked == true && settings.biometricLockEnabled) {
            authenticateAndRun { launchEntry(entry) }
        } else {
            launchEntry(entry)
        }
    }

    private fun launchEntry(entry: AppEntry) {
        HapticsHelper.perform(this, settings.hapticLevel)
        prefs.recordAppLaunch(entry.packageName)
        if (repo.launchApp(entry.packageName, entry.className)) {
            if (drawerOpen) closeDrawer()
        } else {
            Toast.makeText(this, "Unable to launch ${entry.label}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun handleAppSwipeUp(entry: AppEntry) {
        val targetPkg = prefs.getOverride(entry.packageName)?.swipeUpPackage ?: return
        HapticsHelper.perform(this, settings.hapticLevel)
        prefs.recordAppLaunch(targetPkg)
        repo.launchApp(targetPkg)
    }

    private fun showAppContextMenu(entry: AppEntry, @Suppress("UNUSED_PARAMETER") anchor: View) {
        HapticsHelper.perform(this, settings.hapticLevel)
        val options = mutableListOf(
            "Edit icon, label & privacy",
            "Add to Home Screen",
            "Multi-Select",
            "App Info & Version",
            "Uninstall"
        )
        // Add Android native deep shortcuts on API 25+
        val launcherApps = getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
        val shortcuts = try {
            if (launcherApps != null && launcherApps.hasShortcutHostPermission()) {
                val q = LauncherApps.ShortcutQuery().apply {
                    setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST)
                    setPackage(entry.packageName)
                }
                launcherApps.getShortcuts(q, Process.myUserHandle())?.take(3) ?: emptyList()
            } else {
                emptyList()
            }
        } catch (_: Exception) {
            emptyList()
        }
        shortcuts.forEach { sc -> options.add("Shortcut: ${sc.shortLabel}") }

        MaterialAlertDialogBuilder(this)
            .setTitle("${entry.label}  (v${entry.versionName})")
            .setItems(options.toTypedArray()) { _, idx ->
                when (idx) {
                    0 -> EditAppBottomSheet.show(
                        context = this,
                        scope = lifecycleScope,
                        entry = entry,
                        onRequestGalleryIcon = { pkg ->
                            pendingGalleryPkg = pkg
                            galleryPicker.launch("image/*")
                        },
                        onSaved = { reloadUiState() }
                    )
                    1 -> {
                        val placements = prefs.loadHomePlacements()
                        val page = (homePager.currentItem - if (settings.showPersonalShelf) 1 else 0).coerceAtLeast(0)
                        placements.add(HomePlacement(id = UUID.randomUUID().toString(), page = page, type = "APP", packageName = entry.packageName))
                        prefs.saveHomePlacements(placements)
                        Toast.makeText(this, "Added to Home", Toast.LENGTH_SHORT).show()
                    }
                    2 -> {
                        multiSelectMode = true
                        selectedPackages.clear()
                        selectedPackages.add(entry.packageName)
                        multiSelectBar.visibility = View.VISIBLE
                        tvSelectedCount.text = "1 selected"
                        if (drawerOpen) closeDrawer()
                        reloadUiState()
                    }
                    3 -> {
                        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${entry.packageName}")))
                    }
                    4 -> {
                        startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${entry.packageName}")))
                    }
                    else -> {
                        val sc = shortcuts.getOrNull(idx - 5)
                        if (sc != null) {
                            try {
                                launcherApps?.startShortcut(sc.getPackage(), sc.id, null, null, Process.myUserHandle())
                            } catch (_: Exception) {}
                        }
                    }
                }
            }
            .show()
    }

    private fun openFolder(folder: FolderData) {
        FolderDialog.show(
            context = this,
            scope = lifecycleScope,
            folder = folder,
            allApps = allApps,
            onAppClick = { handleAppTap(it) },
            onAppLongClick = { entry, anchor -> showAppContextMenu(entry, anchor) },
            onUpdated = { reloadUiState() }
        )
    }

    private fun cancelMultiSelect() {
        multiSelectMode = false
        selectedPackages.clear()
        multiSelectBar.visibility = View.GONE
        reloadUiState()
    }

    private fun executeAction(action: String) {
        when (action) {
            "DRAWER" -> openDrawer(focusSearch = false)
            "SEARCH" -> openDrawer(focusSearch = true)
            "SETTINGS" -> startActivity(Intent(this, SettingsActivity::class.java))
            "VAULT" -> startActivity(Intent(this, HiddenVaultActivity::class.java))
            "LOCK_SCREEN" -> {
                if (!LauncherAccessibilityService.lockScreen()) {
                    Toast.makeText(this, "Enable SaroMoto Gestures in Accessibility for fingerprint-safe lock", Toast.LENGTH_LONG).show()
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
            }
            "NOTIFICATIONS" -> {
                if (!LauncherAccessibilityService.expandNotifications()) {
                    try {
                        @Suppress("WrongConstant")
                        val sb = getSystemService("statusbar")
                        sb?.javaClass?.getMethod("expandNotificationsPanel")?.invoke(sb)
                    } catch (_: Exception) {}
                }
            }
        }
    }

    private fun authenticateAndRun(onSuccess: () -> Unit) {
        val bm = BiometricManager.from(this)
        val canAuth = bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
        if (canAuth != BiometricManager.BIOMETRIC_SUCCESS) {
            onSuccess()
            return
        }
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock App")
            .setSubtitle("Verify with fingerprint or PIN")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
            .build()
        prompt.authenticate(info)
    }

    private fun saveCustomIconFromUri(pkg: String, uri: Uri) {
        try {
            val dir = File(filesDir, "custom_icons").apply { mkdirs() }
            val outFile = File(dir, "$pkg.png")
            contentResolver.openInputStream(uri)?.use { input ->
                outFile.outputStream().use { output -> input.copyTo(output) }
            }
            val existing = prefs.getOverride(pkg) ?: com.sarotech.motolauncher.data.AppOverride(packageName = pkg)
            prefs.saveOverride(existing.copy(customIconUri = outFile.absolutePath))
            renderer.clearCache()
            reloadUiState()
        } catch (_: Exception) {
            Toast.makeText(this, "Could not load image", Toast.LENGTH_SHORT).show()
        }
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        currentFocus?.let { imm?.hideSoftInputFromWindow(it.windowToken, 0) }
    }

    private class TabVH(v: View) : RecyclerView.ViewHolder(v) {
        val tv: TextView = v.findViewById(R.id.tvTab)
    }
}
