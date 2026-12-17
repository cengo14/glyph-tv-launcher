package com.glyphtv.launcher.ui

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.glyphtv.launcher.data.AppRepository
import com.glyphtv.launcher.data.GlyphSoundEngine
import com.glyphtv.launcher.data.InstalledApp
import com.glyphtv.launcher.data.LauncherPrefs
import com.glyphtv.launcher.data.SystemTools
import com.glyphtv.launcher.data.ThemeMode
import com.glyphtv.launcher.data.WeatherLocationMode
import com.glyphtv.launcher.data.WeatherService
import com.glyphtv.launcher.data.WeatherState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale

class MainActivity : Activity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val mainHandler = Handler(Looper.getMainLooper())

    private lateinit var prefs: LauncherPrefs
    private lateinit var appRepo: AppRepository
    private val soundEngine by lazy { GlyphSoundEngine() }

    private var installedApps: List<InstalledApp> = emptyList()
    private var weatherState: WeatherState = WeatherService.defaultOfflineState(LauncherPrefs.DEFAULT_CITY.name)
    private var demoWeatherIdx = -1
    private var lastWeatherFetchMs = 0L

    // Root & Home UI Views
    private lateinit var rootFrame: FrameLayout
    private lateinit var mainShell: LinearLayout
    private lateinit var bgGrid: GlyphDotBackgroundView
    private lateinit var brandNameTv: TextView
    private lateinit var brandSubTv: TextView
    private lateinit var ramChip: GlyphPillButton
    private lateinit var wifiChip: GlyphPillButton
    private lateinit var btChip: GlyphPillButton
    private lateinit var sleepChip: GlyphPillButton
    private lateinit var settingsChip: GlyphPillButton

    private lateinit var clockCard: GlyphMatrixCard
    private lateinit var weatherCard: GlyphMatrixCard
    private lateinit var clockView: GlyphClockView
    private lateinit var secondsView: GlyphSecondsBarView
    private lateinit var clockTitleTv: TextView
    private lateinit var clockModeTv: TextView
    private lateinit var clockDividerView: View
    private lateinit var dateTv: TextView

    private lateinit var weatherTitleTv: TextView
    private lateinit var weatherDiscView: GlyphWeatherDiscView
    private lateinit var weatherCityTv: TextView
    private lateinit var weatherBadgeTv: TextView
    private lateinit var weatherTempTv: TextView
    private lateinit var weatherDescTv: TextView
    private lateinit var weatherDividerView: View
    private lateinit var weatherFeelsTv: TextView
    private lateinit var weatherHumidityTv: TextView
    private lateinit var weatherWindTv: TextView
    private val telKeyViews = mutableListOf<TextView>()

    private lateinit var appsTitleTv: TextView
    private lateinit var appsHintsTv: TextView
    private lateinit var favCountTv: TextView
    private lateinit var favoritesRow: LinearLayout
    private lateinit var focusReadoutTv: TextView
    private lateinit var footerRightTv: TextView
    private lateinit var toastTv: TextView

    // Overlays
    private lateinit var allAppsOverlay: AllAppsOverlay
    private lateinit var contextOverlay: AppContextOverlay
    private lateinit var toolsOverlay: SystemToolsOverlay
    private lateinit var weatherForecastOverlay: WeatherForecastOverlay
    private lateinit var cityPickerOverlay: CityPickerOverlay
    private lateinit var settingsOverlay: SettingsOverlay
    private lateinit var screensaverOverlay: ScreensaverOverlay

    private var lastFocusedHomeView: View? = null
    private var contextReturnToDrawer = false
    private var toastHideRunnable: Runnable? = null

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            loadAppsAsync()
        }
    }

    // Lightweight 16fps animation tick for smooth Glyph Weather Disc + live Clock & Seconds
    private var tickCount = 0
    private val frameTick = object : Runnable {
        override fun run() {
            tickCount++
            if (screensaverOverlay.visibility == View.VISIBLE) {
                screensaverOverlay.clockView.invalidate()
                if (tickCount % 110 == 0) {
                    screensaverOverlay.driftRandomly()
                }
                mainHandler.postDelayed(this, 80L)
            } else {
                weatherDiscView.invalidate()
                if (weatherForecastOverlay.visibility == View.VISIBLE) {
                    weatherForecastOverlay.invalidateDiscs()
                }
                if (tickCount % 4 == 0) {
                    clockView.invalidate()
                    secondsView.invalidate()
                    updateDateLabel()
                }
                if (tickCount % 90 == 0) {
                    refreshSystemTopbar()
                }
                // Auto refresh weather every 20 minutes
                if (System.currentTimeMillis() - lastWeatherFetchMs > 20 * 60 * 1000L) {
                    refreshWeatherAsync(force = false)
                }
                mainHandler.postDelayed(this, 62L)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        prefs = LauncherPrefs(this)
        appRepo = AppRepository(this)
        weatherState = WeatherService.defaultOfflineState(prefs.cityName)

        buildUi()
        setContentView(rootFrame)
        applyImmersiveFullscreen()
        applyThemeAndVisuals()
        updateDateLabel()
        updateWeatherUi()
        refreshSystemTopbar()

        loadAppsAsync()
        refreshWeatherAsync(force = true)
        syncLayerFocusability()

        val pkgFilter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        registerReceiver(packageReceiver, pkgFilter)
    }

    override fun onResume() {
        super.onResume()
        applyImmersiveFullscreen()
        refreshSystemTopbar()
        loadAppsAsync()
        mainHandler.removeCallbacks(frameTick)
        mainHandler.post(frameTick)
    }

    override fun onPause() {
        super.onPause()
        mainHandler.removeCallbacks(frameTick)
    }

    override fun onDestroy() {
        super.onDestroy()
        runCatching { unregisterReceiver(packageReceiver) }
        mainHandler.removeCallbacksAndMessages(null)
        scope.cancel()
    }

    @Suppress("DEPRECATION")
    private fun applyImmersiveFullscreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.let { ctrl ->
                ctrl.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                ctrl.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                )
        }
    }

    /* ======================================================================
       UI CONSTRUCTION (1:1 Match to Verified Glyph Matrix TV Prototype)
       ====================================================================== */
    private fun buildUi() {
        rootFrame = FrameLayout(this)

        bgGrid = GlyphDotBackgroundView(this)
        rootFrame.addView(bgGrid, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)

        // Safe-area 16:9 TV container (5% overscan margin)
        mainShell = object : LinearLayout(this) {
            override fun focusSearch(focused: View?, direction: Int): View? {
                val next = android.view.FocusFinder.getInstance().findNextFocus(this, focused, direction)
                return next ?: focused
            }
        }.apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(36f), dp(22f), dp(36f), dp(18f))
            clipChildren = false
            clipToPadding = false
        }

        mainShell.addView(buildTopStatusBar(), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        mainShell.addView(buildWidgetDeck(), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply {
            topMargin = dp(16f)
            bottomMargin = dp(16f)
        })
        mainShell.addView(buildFavoritesSection(), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        mainShell.addView(buildBottomBar(), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(12f)
        })

        rootFrame.addView(mainShell, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)

        // Build overlays stacked cleanly above the home screen
        allAppsOverlay = AllAppsOverlay(
            context = this,
            prefs = prefs,
            onMoveSound = { playMove() },
            onLaunch = { app ->
                allAppsOverlay.visibility = View.GONE
                syncLayerFocusability()
                launchInstalledApp(app)
            },
            onOpenContext = { app -> openAppContextMenu(app, returnToDrawer = true) },
            onClose = { closeAllAppsDrawer() }
        ).apply { visibility = View.GONE }

        contextOverlay = AppContextOverlay(
            context = this,
            onMoveSound = { playMove() },
            onClose = { closeAppContextOverlay() }
        ).apply { visibility = View.GONE }

        toolsOverlay = SystemToolsOverlay(
            context = this,
            onMoveSound = { playMove() },
            onToast = { showToast(it) },
            onRefreshTopbar = { refreshSystemTopbar() },
            onClose = { closeToolsOverlay() }
        ).apply { visibility = View.GONE }

        weatherForecastOverlay = WeatherForecastOverlay(
            context = this,
            onMoveSound = { playMove() },
            onRefreshWeather = {
                playSelect()
                showToast("3 GÜNLÜK TAHMİN GÜNCELLENİYOR...")
                refreshWeatherAsync(force = true)
            },
            onOpenCityPicker = {
                playSelect()
                cityPickerOverlay.show()
                syncLayerFocusability()
            },
            onClose = { closeWeatherForecastOverlay() }
        ).apply { visibility = View.GONE }

        cityPickerOverlay = CityPickerOverlay(
            context = this,
            scope = scope,
            onMoveSound = { playMove() },
            onCitySelected = { city ->
                prefs.weatherLocationMode = WeatherLocationMode.MANUAL
                prefs.setCity(city)
                showToast("KONUM AYARLANDI: ${city.name}")
                refreshWeatherAsync(force = true)
            },
            onToast = { showToast(it) },
            onClose = {
                cityPickerOverlay.visibility = View.GONE
                syncLayerFocusability()
                when {
                    settingsOverlay.visibility == View.VISIBLE -> settingsOverlay.show(focusIndex = 2)
                    weatherForecastOverlay.visibility == View.VISIBLE -> weatherForecastOverlay.show(weatherState, prefs.ledBrightness)
                    else -> restoreHomeFocus()
                }
            }
        ).apply { visibility = View.GONE }

        settingsOverlay = SettingsOverlay(
            context = this,
            prefs = prefs,
            onMoveSound = { playMove() },
            onOpenCityPicker = {
                playSelect()
                cityPickerOverlay.show()
                syncLayerFocusability()
            },
            onSettingsChanged = { reloadApps, reloadWeather ->
                playSelect()
                applyThemeAndVisuals()
                if (reloadApps) {
                    loadAppsAsync()
                } else {
                    renderFavoritesDock()
                    allAppsOverlay.refresh(installedApps)
                }
                if (reloadWeather) refreshWeatherAsync(force = true)
            },
            onClose = { closeSettingsOverlay() }
        ).apply { visibility = View.GONE }

        screensaverOverlay = ScreensaverOverlay(this) {
            exitScreensaver()
        }.apply { visibility = View.GONE }

        // Toast pill
        toastTv = TextView(this).apply {
            setTextColor(GlyphPalette.LED_WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.08f
            setPadding(dp(18f), dp(9f), dp(18f), dp(9f))
            background = GradientDrawable().apply {
                cornerRadius = dpF(999f)
                setColor(0xF2101015.toInt())
                setStroke(dp(1f), 0x44FFFFFF)
            }
            visibility = View.GONE
        }

        rootFrame.addView(allAppsOverlay, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        rootFrame.addView(toolsOverlay, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        rootFrame.addView(weatherForecastOverlay, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        rootFrame.addView(settingsOverlay, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        rootFrame.addView(cityPickerOverlay, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        rootFrame.addView(contextOverlay, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        rootFrame.addView(screensaverOverlay, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        rootFrame.addView(toastTv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = dp(24f)
        })
    }

    private fun buildTopStatusBar(): View {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(0, dp(4f), 0, dp(4f))
        }

        // Left Brand Cluster
        val brandRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val beacon = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(GlyphPalette.LED_RED)
            }
        }
        brandNameTv = TextView(this).apply {
            text = "GLYPH.TV"
            setTextColor(GlyphPalette.TEXT_PRIMARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            letterSpacing = 0.14f
        }
        brandSubTv = TextView(this).apply {
            text = " // ${SystemTools.getDeviceModelLabel()}"
            setTextColor(GlyphPalette.TEXT_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.1f
        }
        brandRow.addView(beacon, LinearLayout.LayoutParams(dp(7f), dp(7f)).apply { marginEnd = dp(9f) })
        brandRow.addView(brandNameTv)
        brandRow.addView(brandSubTv)

        // Right Hardware Controls
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(dp(4f), dp(4f), dp(4f), dp(4f))
        }

        ramChip = GlyphPillButton(this, "RAM --").apply {
            onFocusChangedCallback = { if (it) onHomeFocus("SİSTEM ARAÇLARI // RAM, DEPOLAMA, ADB IP", this) }
            setOnClickListener {
                playSelect()
                toolsOverlay.show()
                syncLayerFocusability()
            }
        }
        wifiChip = GlyphPillButton(this, "WI-FI").apply {
            onFocusChangedCallback = { if (it) onHomeFocus("WI-FI DURUMU // OK: AĞ AYARLARINI AÇ", this) }
            setOnClickListener {
                playSelect()
                SystemTools.openAndroidSettings(this@MainActivity, Settings.ACTION_WIFI_SETTINGS)
            }
        }
        btChip = GlyphPillButton(this, "BT").apply {
            onFocusChangedCallback = { if (it) onHomeFocus("BLUETOOTH // OK: KULAKLIK & KUMANDA AYARLARI", this) }
            setOnClickListener {
                playSelect()
                SystemTools.openAndroidSettings(this@MainActivity, Settings.ACTION_BLUETOOTH_SETTINGS)
            }
        }
        sleepChip = GlyphPillButton(this, "UYKU").apply {
            onFocusChangedCallback = { if (it) onHomeFocus("OLED EKRAN KORUYUCU // OK: BAŞLAT", this) }
            setOnClickListener {
                playSelect()
                openScreensaver()
            }
        }
        settingsChip = GlyphPillButton(this, "AYARLAR").apply {
            onFocusChangedCallback = { if (it) onHomeFocus("GLYPH.TV AYARLARI // İKON, ŞEHİR, OLED TEMA", this) }
            setOnClickListener {
                playSelect()
                settingsOverlay.show()
                syncLayerFocusability()
            }
        }

        val chips = listOf(ramChip, wifiChip, btChip, sleepChip, settingsChip)
        chips.forEachIndexed { idx, chip ->
            controls.addView(chip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                if (idx < chips.lastIndex) marginEnd = dp(8f)
            })
        }

        bar.addView(brandRow, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        bar.addView(controls)
        return bar
    }

    private fun buildWidgetDeck(): View {
        val deck = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            clipChildren = false
            clipToPadding = false
        }

        // LEFT: Dot-Matrix Clock Widget Card (weight 1.3)
        clockCard = GlyphMatrixCard(this, cornerRadiusDp = 20f).apply {
            setPadding(dp(22f), dp(16f), dp(22f), dp(16f))
            onFocusChangedCallback = { if (it) onHomeFocus("SİSTEM SAATİ // OK: 12H-24H DEĞİŞTİR", this) }
            setOnClickListener {
                playSelect()
                prefs.use12hClock = !prefs.use12hClock
                applyThemeAndVisuals()
                showToast("SAAT FORMATI: ${if (prefs.use12hClock) "12 SAAT" else "24 SAAT"}")
            }
        }

        val clockCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val clockHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        clockTitleTv = TextView(this).apply {
            text = "• SİSTEM SAATİ"
            setTextColor(GlyphPalette.TEXT_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.14f
        }
        clockModeTv = TextView(this).apply {
            text = "24H · LED MATRIX"
            setTextColor(GlyphPalette.TEXT_MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.1f
        }
        clockHeader.addView(clockTitleTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        clockHeader.addView(clockModeTv)

        clockView = GlyphClockView(this)
        secondsView = GlyphSecondsBarView(this)
        dateTv = TextView(this).apply {
            setTextColor(GlyphPalette.TEXT_PRIMARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            letterSpacing = 0.1f
        }

        val clockFooter = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8f), 0, 0)
        }
        clockFooter.addView(dateTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        clockFooter.addView(secondsView, LinearLayout.LayoutParams(dp(150f), dp(14f)))

        clockDividerView = View(this).apply { setBackgroundColor(0x16FFFFFF) }
        clockCol.addView(clockHeader)
        clockCol.addView(clockView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply {
            topMargin = dp(8f)
            bottomMargin = dp(8f)
        })
        clockCol.addView(clockDividerView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1f)))
        clockCol.addView(clockFooter)
        clockCard.addView(clockCol, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)

        // RIGHT: Circular Glyph Matrix Weather Card (weight 1.0)
        weatherCard = GlyphMatrixCard(this, cornerRadiusDp = 20f).apply {
            setPadding(dp(22f), dp(16f), dp(22f), dp(16f))
            onFocusChangedCallback = { if (it) onHomeFocus("GLYPH HAVA DURUMU // OK: 3 GÜNLÜK TAHMİN · UZUN OK: ŞEHİR SEÇ", this) }
            setOnClickListener {
                playSelect()
                weatherForecastOverlay.show(weatherState, prefs.ledBrightness)
                syncLayerFocusability()
            }
            setOnLongClickListener {
                playSelect()
                cityPickerOverlay.show()
                syncLayerFocusability()
                true
            }
            setOnKeyListener { _, keyCode, event ->
                if (event.action == KeyEvent.ACTION_UP && keyCode == KeyEvent.KEYCODE_MENU) {
                    demoWeatherIdx = (demoWeatherIdx + 1) % WeatherService.demoCycleStates.size
                    weatherState = WeatherService.demoCycleStates[demoWeatherIdx].copy(cityName = prefs.cityName)
                    updateWeatherUi()
                    showToast("GLYPH ÖNİZLEME: ${weatherState.descriptionTr}")
                    true
                } else false
            }
        }

        val weatherCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val weatherHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val wDot = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(GlyphPalette.LED_RED)
            }
        }
        weatherTitleTv = TextView(this).apply {
            text = "GLYPH HAVA DURUMU"
            setTextColor(GlyphPalette.TEXT_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.12f
        }
        weatherBadgeTv = TextView(this).apply {
            setTextColor(0xFFFF6870.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f)
            typeface = Typeface.MONOSPACE
            setPadding(dp(7f), dp(2f), dp(7f), dp(2f))
            background = GradientDrawable().apply {
                cornerRadius = dpF(999f)
                setColor(0x22D71921)
                setStroke(dp(1f), 0x77D71921)
            }
        }
        weatherHeader.addView(wDot, LinearLayout.LayoutParams(dp(6f), dp(6f)).apply { marginEnd = dp(7f) })
        weatherHeader.addView(weatherTitleTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        weatherHeader.addView(weatherBadgeTv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            marginEnd = dp(10f)
        })

        val weatherBody = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        weatherDiscView = GlyphWeatherDiscView(this)

        val infoCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }
        weatherCityTv = TextView(this).apply {
            setTextColor(GlyphPalette.TEXT_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            letterSpacing = 0.08f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }

        weatherTempTv = TextView(this).apply {
            setTextColor(GlyphPalette.LED_WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 46f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            includeFontPadding = false
        }
        weatherDescTv = TextView(this).apply {
            setTextColor(GlyphPalette.TEXT_PRIMARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.08f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }

        val telRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8f), 0, 0)
        }
        weatherFeelsTv = makeTelBlock(telRow, "HİSSEDİLEN")
        weatherHumidityTv = makeTelBlock(telRow, "NEM")
        weatherWindTv = makeTelBlock(telRow, "RÜZGAR")

        weatherDividerView = View(this).apply { setBackgroundColor(0x16FFFFFF) }
        infoCol.addView(weatherCityTv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        infoCol.addView(weatherTempTv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(2f) })
        infoCol.addView(weatherDescTv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8f) })
        infoCol.addView(weatherDividerView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1f)))
        infoCol.addView(telRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        weatherBody.addView(weatherDiscView, LinearLayout.LayoutParams(dp(134f), dp(134f)).apply { marginEnd = dp(14f) })
        weatherBody.addView(infoCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        weatherCol.addView(weatherHeader)
        weatherCol.addView(weatherBody, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = dp(6f) })
        weatherCard.addView(weatherCol, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)

        deck.addView(clockCard, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.3f).apply { marginEnd = dp(16f) })
        deck.addView(weatherCard, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.0f))
        return deck
    }

    private fun makeTelBlock(parent: LinearLayout, key: String): TextView {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val kTv = TextView(this).apply {
            text = key
            setTextColor(GlyphPalette.TEXT_MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f)
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.08f
        }
        telKeyViews.add(kTv)
        val vTv = TextView(this).apply {
            text = "--"
            setTextColor(GlyphPalette.TEXT_PRIMARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        col.addView(kTv)
        col.addView(vTv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(2f) })
        parent.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        return vTv
    }

    private fun buildFavoritesSection(): View {
        val section = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val dot = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(GlyphPalette.LED_RED)
            }
        }
        appsTitleTv = TextView(this).apply {
            text = "UYGULAMALAR"
            setTextColor(GlyphPalette.TEXT_PRIMARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            letterSpacing = 0.14f
        }
        favCountTv = TextView(this).apply {
            text = "00"
            setTextColor(GlyphPalette.TEXT_MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.MONOSPACE
            setPadding(dp(8f), dp(2f), dp(8f), dp(2f))
            background = GradientDrawable().apply {
                cornerRadius = dpF(999f)
                setStroke(dp(1f), GlyphPalette.BORDER_IDLE)
            }
        }
        appsHintsTv = TextView(this).apply {
            text = "OK: AÇ  ·  UZUN OK: DÜZENLE  ·  ↓ TÜM UYGULAMALAR"
            setTextColor(GlyphPalette.TEXT_MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.06f
        }

        val leftTitle = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        leftTitle.addView(dot, LinearLayout.LayoutParams(dp(6f), dp(6f)).apply { marginEnd = dp(8f) })
        leftTitle.addView(appsTitleTv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8f) })
        leftTitle.addView(favCountTv)

        header.addView(leftTitle, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(appsHintsTv)

        favoritesRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            clipChildren = false
            clipToPadding = false
        }

        section.addView(header, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(10f)
        })
        section.addView(favoritesRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(122f)))
        return section
    }

    private fun buildBottomBar(): View {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        focusReadoutTv = TextView(this).apply {
            text = "HAZIR // REKLAMSIZ ARAYÜZ"
            setTextColor(GlyphPalette.TEXT_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.08f
        }
        footerRightTv = TextView(this).apply {
            text = "${prefs.cityName}  ·  GLYPH OS"
            setTextColor(GlyphPalette.TEXT_MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.08f
        }
        bar.addView(focusReadoutTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        bar.addView(footerRightTv)
        return bar
    }

    /* ======================================================================
       DATA LOADING & RENDERING
       ====================================================================== */
    private fun loadAppsAsync() {
        scope.launch(Dispatchers.IO) {
            val apps = appRepo.loadInstalledApps(prefs.showSideloadedApps)
            if (!prefs.hasSeededPins && apps.isNotEmpty()) {
                prefs.setPinnedPackages(appRepo.seedInitialPins(apps))
                prefs.hasSeededPins = true
            }
            withContext(Dispatchers.Main) {
                installedApps = apps
                renderFavoritesDock()
                allAppsOverlay.refresh(apps)
            }
        }
    }

    private fun renderFavoritesDock() {
        val hiddenSet = prefs.getHiddenPackages()
        val byPkg = installedApps.associateBy { it.packageName }
        val pinnedApps = prefs.getPinnedPackages()
            .filter { it !in hiddenSet }
            .mapNotNull { byPkg[it] }
            .take(AppRepository.MAX_PINNED)

        favCountTv.text = pinnedApps.size.toString().padStart(2, '0')
        favoritesRow.removeAllViews()

        val surfaceColor = GlyphPalette.surfaceColor(prefs.themeMode)
        val iconStyle = prefs.iconStyle
        var firstTile: View? = null

        pinnedApps.forEachIndexed { idx, app ->
            val tile = GlyphAppTileView(this).apply {
                idleFillColor = surfaceColor
                bindApp(
                    indexText = (idx + 1).toString().padStart(2, '0'),
                    label = app.label,
                    icon = app.icon,
                    iconStyle = iconStyle
                )
                onFocusChangedCallback = { focused ->
                    if (focused) onHomeFocus("SEÇİLİ: ${app.label.uppercase(Locale("tr", "TR"))}  //  ${app.packageName}", this)
                }
                setOnClickListener { launchInstalledApp(app) }
                setOnLongClickListener {
                    openAppContextMenu(app, returnToDrawer = false)
                    true
                }
                setOnKeyListener { _, keyCode, event ->
                    if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                        openAllAppsDrawer()
                        true
                    } else if (event.action == KeyEvent.ACTION_UP && keyCode == KeyEvent.KEYCODE_MENU) {
                        openAppContextMenu(app, returnToDrawer = false)
                        true
                    } else false
                }
            }
            favoritesRow.addView(tile, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                marginEnd = dp(10f)
            })
            if (firstTile == null) firstTile = tile
        }

        // Dedicated 7th slot: All Apps 9-dot Glyph tile
        val allTile = GlyphAppTileView(this, dashedIdle = true).apply {
            idleFillColor = surfaceColor
            bindAllAppsTile()
            onFocusChangedCallback = { focused ->
                if (focused) onHomeFocus("TÜM UYGULAMALAR ÇEKMECESİ // ${installedApps.size} KURULU UYGULAMA", this)
            }
            setOnClickListener { openAllAppsDrawer() }
            setOnKeyListener { _, keyCode, event ->
                if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                    openAllAppsDrawer()
                    true
                } else false
            }
        }
        favoritesRow.addView(allTile, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        if (firstTile == null) firstTile = allTile

        if (!isAnyOverlayVisible()) {
            firstTile?.post { firstTile?.requestFocus() }
        }
    }

    private fun refreshWeatherAsync(force: Boolean) {
        if (!force && System.currentTimeMillis() - lastWeatherFetchMs < 15 * 60 * 1000L) return
        lastWeatherFetchMs = System.currentTimeMillis()

        scope.launch(Dispatchers.IO) {
            var targetName = prefs.cityName
            var lat = prefs.cityLat
            var lon = prefs.cityLon
            var badge = "CANLI"

            if (prefs.weatherLocationMode == WeatherLocationMode.AUTO_WIFI_IP) {
                val detected = WeatherService.detectLocationViaWifiIp()
                if (detected != null) {
                    targetName = detected.name
                    lat = detected.lat
                    lon = detected.lon
                    badge = "WI-FI IP"
                } else {
                    badge = "YEREL"
                }
            }

            val fetched = WeatherService.fetchWeather(targetName, lat, lon, badge)
            withContext(Dispatchers.Main) {
                if (fetched != null) {
                    weatherState = fetched
                    updateWeatherUi()
                } else if (!weatherState.isLive) {
                    weatherState = WeatherService.defaultOfflineState(targetName)
                    updateWeatherUi()
                }
            }
        }
    }

    private fun updateWeatherUi() {
        weatherDiscView.condition = weatherState.condition
        weatherCityTv.text = weatherState.cityName
        weatherBadgeTv.text = weatherState.sourceBadge
        weatherTempTv.text = "${weatherState.temperatureC}°"
        weatherDescTv.text = weatherState.descriptionTr
        weatherFeelsTv.text = "${weatherState.feelsLikeC}°"
        weatherHumidityTv.text = "%${weatherState.humidityPct}"
        weatherWindTv.text = "${weatherState.windKmh} KM/S"
        footerRightTv.text = "${weatherState.cityName}  ·  GLYPH OS"
        if (weatherForecastOverlay.visibility == View.VISIBLE) {
            weatherForecastOverlay.bind(weatherState, prefs.ledBrightness)
        }
    }

    private fun refreshSystemTopbar() {
        val t = SystemTools.getTelemetry(this)
        val usedGb = t.ramUsedMb / 1024.0
        val totalGb = t.ramTotalMb / 1024.0
        ramChip.text = String.format(Locale.US, "RAM %.1f/%.1fG", usedGb, totalGb)
        wifiChip.text = if (t.wifiConnected) "WI-FI ${t.wifiBandLabel}" else "AĞ YOK"
        btChip.text = if (t.bluetoothEnabled) "BT AÇIK" else "BT"
    }

    private fun applyThemeAndVisuals() {
        val mode = prefs.themeMode
        GlyphPalette.isLight = mode == ThemeMode.LIGHT

        bgGrid.bgColor = GlyphPalette.bgColor(mode)
        val surface = GlyphPalette.surfaceColor(mode)
        clockCard.idleFillColor = surface
        weatherCard.idleFillColor = surface

        // Adaptive text & divider colors across Light / Dark themes
        brandNameTv.setTextColor(GlyphPalette.textPrimary())
        brandSubTv.setTextColor(GlyphPalette.textSecondary())
        ramChip.refreshTheme()
        wifiChip.refreshTheme()
        btChip.refreshTheme()
        sleepChip.refreshTheme()
        settingsChip.refreshTheme()

        clockTitleTv.setTextColor(GlyphPalette.textSecondary())
        clockModeTv.setTextColor(GlyphPalette.textMuted())
        clockDividerView.setBackgroundColor(GlyphPalette.dividerColor())
        dateTv.setTextColor(GlyphPalette.textPrimary())

        weatherTitleTv.setTextColor(GlyphPalette.textSecondary())
        weatherBadgeTv.setTextColor(if (GlyphPalette.isLight) GlyphPalette.LED_RED else 0xFFFF6870.toInt())
        weatherCityTv.setTextColor(GlyphPalette.textSecondary())
        weatherTempTv.setTextColor(GlyphPalette.textPrimary())
        weatherDescTv.setTextColor(GlyphPalette.textPrimary())
        weatherDividerView.setBackgroundColor(GlyphPalette.dividerColor())
        weatherFeelsTv.setTextColor(GlyphPalette.textPrimary())
        weatherHumidityTv.setTextColor(GlyphPalette.textPrimary())
        weatherWindTv.setTextColor(GlyphPalette.textPrimary())
        telKeyViews.forEach { it.setTextColor(GlyphPalette.textMuted()) }

        appsTitleTv.setTextColor(GlyphPalette.textPrimary())
        appsHintsTv.setTextColor(GlyphPalette.textMuted())
        favCountTv.setTextColor(GlyphPalette.textMuted())
        favCountTv.background = GradientDrawable().apply {
            cornerRadius = dpF(999f)
            setStroke(dp(1f), GlyphPalette.borderIdle())
        }
        focusReadoutTv.setTextColor(GlyphPalette.textSecondary())
        footerRightTv.setTextColor(GlyphPalette.textMuted())

        toastTv.setTextColor(if (GlyphPalette.isLight) Color.WHITE else GlyphPalette.LED_WHITE)
        toastTv.background = GradientDrawable().apply {
            cornerRadius = dpF(999f)
            setColor(if (GlyphPalette.isLight) 0xEE141418.toInt() else 0xF2101015.toInt())
            setStroke(dp(1f), if (GlyphPalette.isLight) 0x44000000 else 0x44FFFFFF)
        }

        clockView.use12h = prefs.use12hClock
        clockView.brightness = prefs.ledBrightness
        secondsView.brightness = prefs.ledBrightness
        weatherDiscView.brightness = prefs.ledBrightness
        clockModeTv.text = "${if (prefs.use12hClock) "12H" else "24H"} · LED MATRIX"
        clockView.invalidate()
        secondsView.invalidate()
        weatherDiscView.invalidate()
        allAppsOverlay.applyTheme()
    }

    private var lastDateRendered = ""
    private fun updateDateLabel() {
        val cal = Calendar.getInstance()
        val days = arrayOf("", "PAZAR", "PAZARTESİ", "SALI", "ÇARŞAMBA", "PERŞEMBE", "CUMA", "CUMARTESİ")
        val months = arrayOf("OCAK", "ŞUBAT", "MART", "NİSAN", "MAYIS", "HAZİRAN", "TEMMUZ", "AĞUSTOS", "EYLÜL", "EKİM", "KASIM", "ARALIK")
        val text = "${days[cal.get(Calendar.DAY_OF_WEEK)]}, ${cal.get(Calendar.DAY_OF_MONTH)} ${months[cal.get(Calendar.MONTH)]} ${cal.get(Calendar.YEAR)}"
        if (text != lastDateRendered) {
            lastDateRendered = text
            dateTv.text = text
        }
    }

    /* ======================================================================
       APP LAUNCH, CONTEXT MENU & OVERLAY LIFECYCLE
       ====================================================================== */
    private fun launchInstalledApp(app: InstalledApp) {
        playSelect()
        val ok = appRepo.launchApp(app.packageName)
        if (!ok) {
            showToast("${app.label} BAŞLATILAMADI")
        }
    }

    private fun openAllAppsDrawer() {
        playSelect()
        allAppsOverlay.show(installedApps)
        syncLayerFocusability()
    }

    private fun closeAllAppsDrawer() {
        playBack()
        allAppsOverlay.visibility = View.GONE
        syncLayerFocusability()
        restoreHomeFocus()
    }

    private fun openAppContextMenu(app: InstalledApp, returnToDrawer: Boolean) {
        playSelect()
        contextReturnToDrawer = returnToDrawer

        val pinned = prefs.getPinnedPackages().toMutableList()
        val hidden = prefs.getHiddenPackages().toMutableSet()
        val isPinned = app.packageName in pinned
        val isHidden = app.packageName in hidden
        val pinnedIdx = pinned.indexOf(app.packageName)

        val actions = mutableListOf<AppContextOverlay.MenuAction>()

        if (!isHidden) {
            actions.add(
                AppContextOverlay.MenuAction(
                    label = if (isPinned) "FAVORİDEN ÇIKAR" else "FAVORİLERE SABİTLE",
                    tag = if (isPinned) "ÇIKAR" else "+ EKLE"
                ) {
                    if (isPinned) {
                        pinned.remove(app.packageName)
                        showToast("${app.label} FAVORİDEN ÇIKARILDI")
                    } else {
                        if (pinned.size >= AppRepository.MAX_PINNED) {
                            showToast("EN FAZLA ${AppRepository.MAX_PINNED} FAVORİ SABİTLENEBİLİR")
                            return@MenuAction
                        }
                        pinned.add(app.packageName)
                        showToast("${app.label} FAVORİLERE EKLENDİ")
                    }
                    prefs.setPinnedPackages(pinned)
                    renderFavoritesDock()
                    allAppsOverlay.refresh(installedApps)
                }
            )

            if (isPinned && pinnedIdx > 0) {
                actions.add(AppContextOverlay.MenuAction("SOLA TAŞI", "←") {
                    val tmp = pinned[pinnedIdx - 1]
                    pinned[pinnedIdx - 1] = pinned[pinnedIdx]
                    pinned[pinnedIdx] = tmp
                    prefs.setPinnedPackages(pinned)
                    renderFavoritesDock()
                    showToast("${app.label} SOLA TAŞINDI")
                })
            }

            if (isPinned && pinnedIdx in 0 until pinned.lastIndex) {
                actions.add(AppContextOverlay.MenuAction("SAĞA TAŞI", "→") {
                    val tmp = pinned[pinnedIdx + 1]
                    pinned[pinnedIdx + 1] = pinned[pinnedIdx]
                    pinned[pinnedIdx] = tmp
                    prefs.setPinnedPackages(pinned)
                    renderFavoritesDock()
                    showToast("${app.label} SAĞA TAŞINDI")
                })
            }

            actions.add(AppContextOverlay.MenuAction("UYGULAMAYI GİZLE (BLOAT TEMİZLİĞİ)", "GİZLE", danger = true) {
                hidden.add(app.packageName)
                pinned.remove(app.packageName)
                prefs.setHiddenPackages(hidden)
                prefs.setPinnedPackages(pinned)
                renderFavoritesDock()
                allAppsOverlay.refresh(installedApps)
                showToast("${app.label} GİZLENDİ")
            })
        } else {
            actions.add(AppContextOverlay.MenuAction("UYGULAMAYI GERİ GÖSTER", "AKTİF ET") {
                hidden.remove(app.packageName)
                prefs.setHiddenPackages(hidden)
                renderFavoritesDock()
                allAppsOverlay.refresh(installedApps)
                showToast("${app.label} GERİ GÖSTERİLDİ")
            })
        }

        actions.add(AppContextOverlay.MenuAction("UYGULAMA BİLGİSİ & ÖNBELLEK", "SİSTEM") {
            appRepo.openAppDetails(app.packageName)
        })

        actions.add(AppContextOverlay.MenuAction("UYGULAMAYI KALDIR", "SİL", danger = true) {
            appRepo.requestUninstall(app.packageName)
        })

        contextOverlay.show(app, actions)
        syncLayerFocusability()
    }

    private fun closeAppContextOverlay() {
        playBack()
        contextOverlay.visibility = View.GONE
        syncLayerFocusability()
        if (contextReturnToDrawer && allAppsOverlay.visibility == View.VISIBLE) {
            allAppsOverlay.refresh(installedApps)
        } else {
            restoreHomeFocus()
        }
    }

    private fun closeToolsOverlay() {
        playBack()
        toolsOverlay.visibility = View.GONE
        syncLayerFocusability()
        restoreHomeFocus()
    }

    private fun closeWeatherForecastOverlay() {
        playBack()
        weatherForecastOverlay.visibility = View.GONE
        syncLayerFocusability()
        weatherCard.post { weatherCard.requestFocus() }
    }

    private fun closeSettingsOverlay() {
        playBack()
        settingsOverlay.visibility = View.GONE
        syncLayerFocusability()
        restoreHomeFocus()
    }

    private fun openScreensaver() {
        val meta = "${weatherState.cityName}  ·  ${weatherState.temperatureC}°  ·  ÇIKMAK İÇİN HERHANGİ BİR TUŞA BAS"
        screensaverOverlay.show(meta, prefs.use12hClock)
        syncLayerFocusability()
    }

    private fun exitScreensaver() {
        playBack()
        screensaverOverlay.visibility = View.GONE
        syncLayerFocusability()
        restoreHomeFocus()
    }

    /**
     * Strictly locks descendant focusability so ONLY the topmost active layer
     * (either one overlay or the home screen) can ever receive D-Pad focus.
     */
    private fun syncLayerFocusability() {
        val layers: List<ViewGroup> = listOf(
            screensaverOverlay,
            contextOverlay,
            cityPickerOverlay,
            settingsOverlay,
            weatherForecastOverlay,
            toolsOverlay,
            allAppsOverlay,
            mainShell
        )
        var foundTopActive = false
        for (layer in layers) {
            val isVisible = layer === mainShell || layer.visibility == View.VISIBLE
            if (!foundTopActive && isVisible) {
                layer.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
                foundTopActive = true
            } else {
                layer.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            }
        }
    }

    private fun isAnyOverlayVisible(): Boolean {
        return screensaverOverlay.visibility == View.VISIBLE
            || contextOverlay.visibility == View.VISIBLE
            || cityPickerOverlay.visibility == View.VISIBLE
            || settingsOverlay.visibility == View.VISIBLE
            || weatherForecastOverlay.visibility == View.VISIBLE
            || toolsOverlay.visibility == View.VISIBLE
            || allAppsOverlay.visibility == View.VISIBLE
    }

    private fun restoreHomeFocus() {
        val target = lastFocusedHomeView ?: favoritesRow.getChildAt(0) ?: clockCard
        target.post { target.requestFocus() }
    }

    private fun onHomeFocus(readout: String, view: View) {
        lastFocusedHomeView = view
        focusReadoutTv.text = readout
        playMove()
    }

    /* ======================================================================
       REMOTE KEY DISPATCHING (BACK & SCREENSAVER WAKE)
       ====================================================================== */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (screensaverOverlay.visibility == View.VISIBLE) {
            if (event.action == KeyEvent.ACTION_UP) {
                exitScreensaver()
            }
            return true
        }
        // Safety net: if focus ever dropped (e.g. returning from Android System Settings), recover it immediately
        if (event.action == KeyEvent.ACTION_DOWN && currentFocus == null) {
            syncLayerFocusability()
            val activeLayer: ViewGroup = when {
                contextOverlay.visibility == View.VISIBLE -> contextOverlay
                cityPickerOverlay.visibility == View.VISIBLE -> cityPickerOverlay
                settingsOverlay.visibility == View.VISIBLE -> settingsOverlay
                weatherForecastOverlay.visibility == View.VISIBLE -> weatherForecastOverlay
                toolsOverlay.visibility == View.VISIBLE -> toolsOverlay
                allAppsOverlay.visibility == View.VISIBLE -> allAppsOverlay
                else -> mainShell
            }
            activeLayer.requestFocus()
        }
        return super.dispatchKeyEvent(event)
    }

    @Deprecated("Handled for Android TV API 24-35 launcher compatibility")
    override fun onBackPressed() {
        when {
            screensaverOverlay.visibility == View.VISIBLE -> exitScreensaver()
            contextOverlay.visibility == View.VISIBLE -> closeAppContextOverlay()
            cityPickerOverlay.visibility == View.VISIBLE -> {
                playBack()
                cityPickerOverlay.visibility = View.GONE
                syncLayerFocusability()
                when {
                    settingsOverlay.visibility == View.VISIBLE -> settingsOverlay.show(2)
                    weatherForecastOverlay.visibility == View.VISIBLE -> weatherForecastOverlay.show(weatherState, prefs.ledBrightness)
                    else -> restoreHomeFocus()
                }
            }
            settingsOverlay.visibility == View.VISIBLE -> closeSettingsOverlay()
            weatherForecastOverlay.visibility == View.VISIBLE -> closeWeatherForecastOverlay()
            toolsOverlay.visibility == View.VISIBLE -> closeToolsOverlay()
            allAppsOverlay.visibility == View.VISIBLE -> closeAllAppsDrawer()
            else -> {
                // Stay on Home Launcher when pressing Back on root screen
            }
        }
    }

    private fun playMove() {
        if (prefs.soundEnabled) soundEngine.playMove()
    }

    private fun playSelect() {
        if (prefs.soundEnabled) soundEngine.playSelect()
    }

    private fun playBack() {
        if (prefs.soundEnabled) soundEngine.playBack()
    }

    private fun showToast(message: String) {
        toastTv.text = message
        toastTv.visibility = View.VISIBLE
        toastHideRunnable?.let { mainHandler.removeCallbacks(it) }
        val hide = Runnable { toastTv.visibility = View.GONE }
        toastHideRunnable = hide
        mainHandler.postDelayed(hide, 2400L)
    }

    private fun dp(value: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics).toInt()

    private fun dpF(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)
}
