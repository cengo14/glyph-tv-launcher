package com.glyphtv.launcher.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.util.TypedValue
import android.view.FocusFinder
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import com.glyphtv.launcher.data.CityOption
import com.glyphtv.launcher.data.DailyForecast
import com.glyphtv.launcher.data.InstalledApp
import com.glyphtv.launcher.data.LauncherPrefs
import com.glyphtv.launcher.data.SystemTools
import com.glyphtv.launcher.data.ThemeMode
import com.glyphtv.launcher.data.WeatherService
import com.glyphtv.launcher.data.WeatherState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Base modal overlay that strictly traps Android TV D-Pad focus inside itself
 * so focus can NEVER escape to views underneath or disappear at menu edges.
 */
open class FocusTrappingOverlay(context: Context) : FrameLayout(context) {
    init {
        isClickable = true
        isFocusable = false
        descendantFocusability = FOCUS_AFTER_DESCENDANTS
    }

    override fun focusSearch(focused: View?, direction: Int): View? {
        val next = FocusFinder.getInstance().findNextFocus(this, focused, direction)
        return next ?: focused
    }
}

private fun styleModalPanel(panel: LinearLayout) {
    panel.background = GradientDrawable().apply {
        cornerRadius = panel.dpF(20f)
        setColor(GlyphPalette.surfaceModal())
        setStroke(panel.dp(1.2f), GlyphPalette.borderStrong())
    }
}

private fun makeModalPanel(context: Context, maxWidthDp: Float): LinearLayout {
    return LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        clipChildren = false
        clipToPadding = false
        setPadding(dp(24f), dp(22f), dp(24f), dp(20f))
        styleModalPanel(this)
        layoutParams = FrameLayout.LayoutParams(
            if (maxWidthDp > 0f) dp(maxWidthDp) else FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        )
    }
}

private fun makeSectionDivider(context: Context): View = View(context).apply {
    setBackgroundColor(GlyphPalette.dividerColor())
    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1f)).apply {
        topMargin = dp(10f)
        bottomMargin = dp(12f)
    }
}

/**
 * High-contrast TV menu row with a glowing Nothing Red left LED indicator when focused,
 * plus an in-place value updater so toggling a setting NEVER drops D-pad focus.
 */
class GlyphMenuRow(
    context: Context,
    title: String,
    subtitle: String? = null,
    valueTag: String = "",
    private val danger: Boolean = false,
    private val onMoveFocus: (() -> Unit)? = null,
    private val onClick: () -> Unit
) : LinearLayout(context) {

    private val ledBar = View(context)
    private val titleTv = TextView(context)
    private val subTv = TextView(context)
    private val valTv = TextView(context)

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        isFocusable = true
        isClickable = true
        setPadding(dp(12f), dp(12f), dp(16f), dp(12f))

        ledBar.background = GradientDrawable().apply {
            cornerRadius = dpF(99f)
            setColor(GlyphPalette.LED_RED)
        }
        addView(ledBar, LayoutParams(dp(4f), dp(28f)).apply { marginEnd = dp(12f) })

        val left = LinearLayout(context).apply { orientation = VERTICAL }
        titleTv.apply {
            text = title
            setTextColor(if (danger) 0xFFFF7A80.toInt() else GlyphPalette.TEXT_PRIMARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        left.addView(titleTv)

        subTv.apply {
            text = subtitle ?: ""
            setTextColor(GlyphPalette.TEXT_MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.MONOSPACE
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            visibility = if (subtitle.isNullOrBlank()) GONE else VISIBLE
        }
        left.addView(subTv, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(2f)
        })

        addView(left, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(12f) })

        valTv.apply {
            text = valueTag
            setTextColor(GlyphPalette.LED_WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setPadding(dp(10f), dp(4f), dp(10f), dp(4f))
            maxLines = 1
            visibility = if (valueTag.isNotEmpty()) VISIBLE else GONE
        }
        addView(valTv)

        applyStyle(false)
        setOnFocusChangeListener { _, hasFocus ->
            applyStyle(hasFocus)
            if (hasFocus) onMoveFocus?.invoke()
        }
        setOnClickListener { onClick() }
    }

    fun updateSubtitle(newSub: String) {
        subTv.text = newSub
        subTv.visibility = if (newSub.isBlank()) GONE else VISIBLE
    }

    fun updateValue(newVal: String) {
        valTv.text = newVal
        valTv.visibility = if (newVal.isEmpty()) GONE else VISIBLE
    }

    fun refreshTheme() {
        applyStyle(isFocused)
    }

    private fun applyStyle(focused: Boolean) {
        ledBar.animate()
            .alpha(if (focused) 1f else 0f)
            .scaleY(if (focused) 1f else 0.25f)
            .setDuration(200)
            .start()
        val idleFill = if (GlyphPalette.isLight) 0xFFFFFFFF.toInt() else GlyphPalette.SURFACE_OLED
        val focusFill = if (GlyphPalette.isLight) 0xFFE8E8E3.toInt() else 0xFF1D1E26.toInt()
        background = GradientDrawable().apply {
            cornerRadius = dpF(12f)
            setColor(if (focused) focusFill else idleFill)
            setStroke(
                dp(if (focused) 2f else 1f),
                when {
                    focused && danger -> GlyphPalette.LED_RED
                    focused -> GlyphPalette.ledPrimary()
                    else -> GlyphPalette.borderIdle()
                }
            )
        }
        valTv.setTextColor(if (focused && GlyphPalette.isLight) GlyphPalette.LED_RED else GlyphPalette.textPrimary())
        valTv.background = GradientDrawable().apply {
            cornerRadius = dpF(999f)
            setColor(if (focused) 0x2AD71921 else if (GlyphPalette.isLight) 0x0C000000 else 0x0EFFFFFF)
            setStroke(dp(1.2f), if (focused) GlyphPalette.LED_RED else GlyphPalette.borderIdle())
        }
        titleTv.setTextColor(
            when {
                danger -> if (GlyphPalette.isLight) 0xFFC4161D.toInt() else if (focused) 0xFFFF8F94.toInt() else 0xFFFF7A80.toInt()
                else -> GlyphPalette.textPrimary()
            }
        )
        subTv.setTextColor(GlyphPalette.textMuted())
    }
}

/**
 * Overlay 1: All Apps Drawer (Active & Hidden tabs, 5-column crisp grid).
 */
class AllAppsOverlay(
    context: Context,
    private val prefs: LauncherPrefs,
    private val onMoveSound: () -> Unit,
    private val onLaunch: (InstalledApp) -> Unit,
    private val onOpenContext: (InstalledApp) -> Unit,
    private val onClose: () -> Unit
) : FocusTrappingOverlay(context) {

    private var showingHidden = false
    private var allApps: List<InstalledApp> = emptyList()

    private val countLabel = TextView(context).apply {
        setTextColor(GlyphPalette.TEXT_MUTED)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        typeface = Typeface.MONOSPACE
    }
    private val tabActive = GlyphPillButton(context, "AKTİF")
    private val tabHidden = GlyphPillButton(context, "GİZLENENLER (0)")
    private val tabClose = GlyphPillButton(context, "KAPAT")
    private val grid = GridLayout(context).apply {
        columnCount = 5
        clipChildren = false
        clipToPadding = false
    }
    private val scrollView = ScrollView(context).apply {
        isVerticalScrollBarEnabled = false
        isFocusable = false
        addView(grid, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    private val panel = makeModalPanel(context, -1f).apply {
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
    }
    private val titleTv = TextView(context).apply {
        text = "TÜM UYGULAMALAR"
        setTextColor(GlyphPalette.TEXT_PRIMARY)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        typeface = Typeface.MONOSPACE
        letterSpacing = 0.12f
    }
    private val footerTv = TextView(context).apply {
        text = "OK: AÇ  ·  UZUN OK veya MENÜ TUŞU: FAVORİYE EKLE / GİZLE / KALDIR  ·  GERİ: KAPAT"
        setTextColor(GlyphPalette.TEXT_MUTED)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
        typeface = Typeface.MONOSPACE
    }

    init {
        setBackgroundColor(0xE0000000.toInt())
        setPadding(dp(42f), dp(28f), dp(42f), dp(28f))

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(0, dp(4f), 0, dp(4f))
        }
        val titleBlock = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val dot = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(GlyphPalette.LED_RED)
            }
        }
        titleBlock.addView(dot, LinearLayout.LayoutParams(dp(8f), dp(8f)).apply { marginEnd = dp(10f) })
        titleBlock.addView(titleTv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(12f) })
        titleBlock.addView(countLabel)

        val tabsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(dp(4f), dp(4f), dp(4f), dp(4f))
        }
        tabActive.onFocusChangedCallback = { if (it) onMoveSound() }
        tabHidden.onFocusChangedCallback = { if (it) onMoveSound() }
        tabClose.onFocusChangedCallback = { if (it) onMoveSound() }
        tabActive.setOnClickListener {
            showingHidden = false
            renderGrid(focusTabs = false)
        }
        tabHidden.setOnClickListener {
            showingHidden = true
            renderGrid(focusTabs = false)
        }
        tabClose.setOnClickListener { onClose() }

        tabsRow.addView(tabActive, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8f) })
        tabsRow.addView(tabHidden, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8f) })
        tabsRow.addView(tabClose)

        header.addView(titleBlock, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(tabsRow)

        panel.addView(header)
        panel.addView(makeSectionDivider(context))
        panel.addView(scrollView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        panel.addView(makeSectionDivider(context))
        panel.addView(footerTv)

        addView(panel)
    }

    fun applyTheme() {
        setBackgroundColor(GlyphPalette.backdropColor())
        styleModalPanel(panel)
        titleTv.setTextColor(GlyphPalette.textPrimary())
        countLabel.setTextColor(GlyphPalette.textMuted())
        footerTv.setTextColor(GlyphPalette.textMuted())
        tabActive.refreshTheme()
        tabHidden.refreshTheme()
        tabClose.refreshTheme()
    }

    fun show(apps: List<InstalledApp>) {
        applyTheme()
        allApps = apps
        showingHidden = false
        visibility = VISIBLE
        renderGrid(focusTabs = false)
    }

    fun refresh(apps: List<InstalledApp>) {
        allApps = apps
        if (visibility == VISIBLE) renderGrid(focusTabs = false)
    }

    private fun renderGrid(focusTabs: Boolean) {
        val hiddenSet = prefs.getHiddenPackages()
        val pinnedSet = prefs.getPinnedPackages().toSet()
        val hiddenCount = allApps.count { it.packageName in hiddenSet }

        tabActive.activeAccent = !showingHidden
        tabHidden.activeAccent = showingHidden
        tabHidden.text = "GİZLENENLER ($hiddenCount)"

        val list = if (showingHidden) {
            allApps.filter { it.packageName in hiddenSet }
        } else {
            allApps.filter { it.packageName !in hiddenSet }
        }

        countLabel.text = "${list.size} UYGULAMA"
        grid.removeAllViews()

        if (list.isEmpty()) {
            val empty = TextView(context).apply {
                text = if (showingHidden) "GİZLENMİŞ UYGULAMA YOK — TERTEMİZ." else "UYGULAMA BULUNAMADI."
                setTextColor(GlyphPalette.TEXT_MUTED)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = Typeface.MONOSPACE
                gravity = Gravity.CENTER
                setPadding(dp(20f), dp(64f), dp(20f), dp(64f))
            }
            val lp = GridLayout.LayoutParams().apply {
                columnSpec = GridLayout.spec(0, 5, 1f)
                width = GridLayout.LayoutParams.MATCH_PARENT
            }
            grid.addView(empty, lp)
            post { (if (showingHidden) tabHidden else tabActive).requestFocus() }
            return
        }

        val tileMargin = dp(6f)
        val tileHeight = dp(116f)
        val iconStyle = prefs.iconStyle
        val surfaceColor = GlyphPalette.surfaceColor(prefs.themeMode)

        val tiles = mutableListOf<View>()
        list.forEachIndexed { idx, app ->
            val tile = GlyphAppTileView(context).apply {
                id = View.generateViewId()
                idleFillColor = surfaceColor
                bindApp(
                    indexText = (idx + 1).toString().padStart(2, '0'),
                    label = app.label,
                    icon = app.icon,
                    iconStyle = iconStyle,
                    showPinBadge = !showingHidden && app.packageName in pinnedSet
                )
                onFocusChangedCallback = { focused ->
                    if (focused) onMoveSound()
                }
                setOnClickListener {
                    if (showingHidden) onOpenContext(app) else onLaunch(app)
                }
                setOnLongClickListener {
                    onOpenContext(app)
                    true
                }
                setOnKeyListener { _, keyCode, event ->
                    if (event.action == KeyEvent.ACTION_UP && keyCode == KeyEvent.KEYCODE_MENU) {
                        onOpenContext(app)
                        true
                    } else false
                }
            }

            val lp = GridLayout.LayoutParams().apply {
                width = 0
                height = tileHeight
                columnSpec = GridLayout.spec(idx % 5, 1f)
                rowSpec = GridLayout.spec(idx / 5)
                setMargins(tileMargin, tileMargin, tileMargin, tileMargin)
            }
            grid.addView(tile, lp)
            tiles.add(tile)
        }

        val target = if (focusTabs) (if (showingHidden) tabHidden else tabActive) else tiles.firstOrNull()
        target?.post { target.requestFocus() }
    }
}

/**
 * Overlay 2: App Context Menu (Pin / Reorder / Hide / App Info / Uninstall).
 */
class AppContextOverlay(
    context: Context,
    private val onMoveSound: () -> Unit,
    private val onClose: () -> Unit
) : FocusTrappingOverlay(context) {

    private val titleTv = TextView(context).apply {
        setTextColor(GlyphPalette.TEXT_PRIMARY)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        typeface = Typeface.MONOSPACE
    }
    private val pkgTv = TextView(context).apply {
        setTextColor(GlyphPalette.TEXT_MUTED)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
        typeface = Typeface.MONOSPACE
    }
    private val actionsContainer = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
    }

    private val panel = makeModalPanel(context, 440f).apply {
        clipChildren = true
        clipToPadding = true
    }

    init {
        setBackgroundColor(0xDC000000.toInt())
        setPadding(dp(36f), dp(26f), dp(36f), dp(26f))

        panel.addView(titleTv)
        panel.addView(pkgTv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(2f)
        })
        panel.addView(makeSectionDivider(context))
        val scroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            isFocusable = false
            clipChildren = true
            clipToPadding = true
            addView(actionsContainer)
        }
        panel.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        val foot = TextView(context).apply {
            text = "GERİ TUŞU: İPTAL"
            setTextColor(GlyphPalette.TEXT_MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.MONOSPACE
            gravity = Gravity.CENTER
        }
        panel.addView(foot, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(10f)
        })

        addView(panel)
    }

    data class MenuAction(
        val label: String,
        val tag: String,
        val danger: Boolean = false,
        val onRun: () -> Unit
    )

    fun show(app: InstalledApp, actions: List<MenuAction>) {
        setBackgroundColor(GlyphPalette.backdropColor())
        styleModalPanel(panel)
        titleTv.setTextColor(GlyphPalette.textPrimary())
        pkgTv.setTextColor(GlyphPalette.textMuted())
        titleTv.text = app.label.uppercase(Locale("tr", "TR"))
        pkgTv.text = app.packageName
        actionsContainer.removeAllViews()

        val rows = mutableListOf<View>()
        actions.forEach { act ->
            val row = GlyphMenuRow(
                context = context,
                title = act.label,
                valueTag = act.tag,
                danger = act.danger,
                onMoveFocus = onMoveSound,
                onClick = {
                    act.onRun()
                    onClose()
                }
            )
            actionsContainer.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8f)
            })
            rows.add(row)
        }

        visibility = VISIBLE
        rows.firstOrNull()?.post { rows.first().requestFocus() }
    }
}

/**
 * Overlay 3: Mi Stick 4K Useful Tools & Telemetry Panel.
 */
class SystemToolsOverlay(
    context: Context,
    private val onMoveSound: () -> Unit,
    private val onToast: (String) -> Unit,
    private val onRefreshTopbar: () -> Unit,
    private val onClose: () -> Unit
) : FocusTrappingOverlay(context) {

    private data class ToolItem(
        val title: String,
        val sub: String,
        val tag: String,
        val action: () -> Unit
    )

    private val ramStatsTv = TextView(context).apply {
        setTextColor(GlyphPalette.TEXT_PRIMARY)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        typeface = Typeface.MONOSPACE
    }
    private val ramBar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
        max = 100
        isFocusable = false
    }
    private val storageStatsTv = TextView(context).apply {
        setTextColor(GlyphPalette.TEXT_PRIMARY)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        typeface = Typeface.MONOSPACE
    }
    private val storageBar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
        max = 100
        isFocusable = false
    }
    private val deviceInfoTv = TextView(context).apply {
        setTextColor(GlyphPalette.TEXT_SECONDARY)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        typeface = Typeface.MONOSPACE
    }
    private val actionsList = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
    }

    private val panel = makeModalPanel(context, 650f).apply {
        layoutParams = FrameLayout.LayoutParams(dp(650f), FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER)
        clipChildren = true
        clipToPadding = true
    }
    private val titleTv = TextView(context).apply {
        text = "${SystemTools.getDeviceModelLabel()} // SİSTEM ARAÇLARI"
        setTextColor(GlyphPalette.TEXT_PRIMARY)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        typeface = Typeface.MONOSPACE
        letterSpacing = 0.1f
    }
    private val telBox = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14f), dp(10f), dp(14f), dp(10f))
    }

    init {
        setBackgroundColor(0xE0000000.toInt())
        setPadding(dp(36f), dp(24f), dp(36f), dp(24f))

        panel.addView(titleTv)
        panel.addView(makeSectionDivider(context))

        telBox.addView(ramStatsTv)
        telBox.addView(ramBar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(8f)).apply {
            topMargin = dp(4f)
            bottomMargin = dp(8f)
        })
        telBox.addView(storageStatsTv)
        telBox.addView(storageBar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(8f)).apply {
            topMargin = dp(4f)
            bottomMargin = dp(8f)
        })
        telBox.addView(deviceInfoTv)

        panel.addView(telBox, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(10f)
        })

        val scroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            isFocusable = false
            clipChildren = true
            clipToPadding = true
            addView(actionsList)
        }
        panel.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        addView(panel)
    }

    fun show() {
        setBackgroundColor(GlyphPalette.backdropColor())
        styleModalPanel(panel)
        titleTv.setTextColor(GlyphPalette.textPrimary())
        ramStatsTv.setTextColor(GlyphPalette.textPrimary())
        storageStatsTv.setTextColor(GlyphPalette.textPrimary())
        deviceInfoTv.setTextColor(GlyphPalette.textSecondary())
        telBox.background = GradientDrawable().apply {
            cornerRadius = dpF(12f)
            setColor(GlyphPalette.surfaceSubtle())
            setStroke(dp(1f), GlyphPalette.borderIdle())
        }
        refreshTelemetry()
        actionsList.removeAllViews()

        val tools = listOf(
            ToolItem("Hızlı RAM / Arka Plan Temizliği", "Boşta çalışan gereksiz arka plan işlemlerini kapatır", "TEMİZLE") {
                val freed = SystemTools.cleanBackgroundRam(context)
                refreshTelemetry()
                onRefreshTopbar()
                onToast(if (freed > 0) "BELLEK TEMİZLENDİ · +$freed MB AÇILDI" else "BELLEK OPTİMİZE EDİLDİ")
            },
            ToolItem("Bluetooth & Kulaklık / Kumanda", "Bluetooth kulaklık, gamepad veya Mi kumanda eşleştir", "AÇ") {
                onClose()
                SystemTools.openAndroidSettings(context, Settings.ACTION_BLUETOOTH_SETTINGS)
            },
            ToolItem("Wi-Fi & Ağ Ayarları", "Kablosuz ağ değiştir veya sinyal detayına bak", "AÇ") {
                onClose()
                SystemTools.openAndroidSettings(context, Settings.ACTION_WIFI_SETTINGS)
            },
            ToolItem("Depolama & Önbellek Yönetimi", "Cihaz depolama alanını ve uygulama önbelleklerini yönet", "AÇ") {
                onClose()
                SystemTools.openAndroidSettings(context, Settings.ACTION_INTERNAL_STORAGE_SETTINGS)
            },
            ToolItem("Görüntü & Ekran Ayarları (4K / HDR)", "Çözünürlük, yenileme hızı ve HDR ayarları", "AÇ") {
                onClose()
                SystemTools.openAndroidSettings(context, Settings.ACTION_DISPLAY_SETTINGS)
            },
            ToolItem("Geliştirici Seçenekleri (ADB)", "USB / Ağ hata ayıklama ayarları", "ADB") {
                onClose()
                SystemTools.openAndroidSettings(context, Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
            },
            ToolItem("Android TV Sistem Ayarları", "Tam sistem ayarları menüsü", "SİSTEM") {
                onClose()
                SystemTools.openAndroidSettings(context, Settings.ACTION_SETTINGS)
            }
        )

        var first: View? = null
        tools.forEach { item ->
            val row = GlyphMenuRow(context, item.title, item.sub, item.tag, false, onMoveSound, item.action)
            actionsList.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8f)
            })
            if (first == null) first = row
        }

        visibility = VISIBLE
        first?.post { first?.requestFocus() }
    }

    private fun refreshTelemetry() {
        val t = SystemTools.getTelemetry(context)
        val ramPct = ((t.ramUsedMb * 100) / t.ramTotalMb.coerceAtLeast(1)).toInt()
        ramStatsTv.text = "RAM: ${t.ramUsedMb} MB / ${t.ramTotalMb} MB  (${t.ramFreeMb} MB BOŞ)"
        ramBar.progress = ramPct

        val stPct = ((t.storageUsedGb * 100.0) / t.storageTotalGb.coerceAtLeast(0.1)).toInt()
        storageStatsTv.text = "DEPOLAMA: ${SystemTools.formatGb(t.storageUsedGb)} / ${SystemTools.formatGb(t.storageTotalGb)}  (${SystemTools.formatGb(t.storageFreeGb)} BOŞ)"
        storageBar.progress = stPct

        deviceInfoTv.text = "YEREL IP (ADB): ${t.localIp}:5555  ·  ÇALIŞMA: ${t.uptimeLabel}  ·  ${t.androidVersion}"
    }
}

/**
 * Overlay 4: Manual City Picker & Search + Auto Wi-Fi IP Location Detector.
 */
class CityPickerOverlay(
    context: Context,
    private val scope: CoroutineScope,
    private val onMoveSound: () -> Unit,
    private val onCitySelected: (CityOption) -> Unit,
    private val onToast: (String) -> Unit,
    private val onClose: () -> Unit
) : FocusTrappingOverlay(context) {

    private val searchInput = EditText(context).apply {
        hint = "İl veya ilçe yaz (örn: Dörtdivan, Bolu, Gerede)..."
        setHintTextColor(GlyphPalette.TEXT_MUTED)
        setTextColor(GlyphPalette.TEXT_PRIMARY)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
        typeface = Typeface.MONOSPACE
        isSingleLine = true
        imeOptions = EditorInfo.IME_ACTION_SEARCH
        setPadding(dp(14f), dp(10f), dp(14f), dp(10f))
        setOnFocusChangeListener { _, hasFocus ->
            background = GradientDrawable().apply {
                cornerRadius = dpF(12f)
                setColor(if (hasFocus) 0xFF1A1B22.toInt() else 0xFF121217.toInt())
                setStroke(dp(if (hasFocus) 2f else 1.2f), if (hasFocus) GlyphPalette.LED_WHITE else 0x38FFFFFF)
            }
            if (hasFocus) onMoveSound()
        }
        background = GradientDrawable().apply {
            cornerRadius = dpF(12f)
            setColor(0xFF121217.toInt())
            setStroke(dp(1.2f), 0x38FFFFFF)
        }
    }

    private val searchBtn = GlyphPillButton(context, "ARA")
    private val wifiBtn = GlyphPillButton(context, "WI-FI'DEN AL")
    private val resultsContainer = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
    }

    private val panel = makeModalPanel(context, 650f).apply {
        layoutParams = FrameLayout.LayoutParams(dp(650f), FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER)
        clipChildren = true
        clipToPadding = true
    }
    private val titleTv = TextView(context).apply {
        text = "HAVA DURUMU KONUMU SEÇ"
        setTextColor(GlyphPalette.TEXT_PRIMARY)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        typeface = Typeface.MONOSPACE
        letterSpacing = 0.1f
    }

    init {
        setBackgroundColor(0xE4000000.toInt())
        setPadding(dp(36f), dp(24f), dp(36f), dp(24f))

        panel.addView(titleTv)
        panel.addView(makeSectionDivider(context))

        val searchRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(dp(2f), dp(4f), dp(4f), dp(4f))
        }
        searchRow.addView(searchInput, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = dp(8f)
        })
        searchRow.addView(searchBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            marginEnd = dp(8f)
        })
        searchRow.addView(wifiBtn)
        panel.addView(searchRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(10f)
        })

        val scroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            isFocusable = false
            clipChildren = true
            clipToPadding = true
            addView(resultsContainer)
        }
        panel.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        addView(panel)

        searchBtn.onFocusChangedCallback = { if (it) onMoveSound() }
        wifiBtn.onFocusChangedCallback = { if (it) onMoveSound() }

        searchBtn.setOnClickListener { runSearch() }
        searchInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                runSearch()
                true
            } else false
        }

        wifiBtn.setOnClickListener {
            onToast("WI-FI IP ÜZERİNDEN KONUM ALINIYOR...")
            scope.launch(Dispatchers.IO) {
                val detected = WeatherService.detectLocationViaWifiIp()
                withContext(Dispatchers.Main) {
                    if (detected != null) {
                        onToast("KONUM BULUNDU: ${detected.name}")
                        onCitySelected(detected)
                        onClose()
                    } else {
                        onToast("WI-FI KONUM ALINAMADI · LİSTEDEN SEÇEBİLİRSİN")
                    }
                }
            }
        }
    }

    fun show() {
        setBackgroundColor(GlyphPalette.backdropColor())
        styleModalPanel(panel)
        titleTv.setTextColor(GlyphPalette.textPrimary())
        searchInput.setTextColor(GlyphPalette.textPrimary())
        searchInput.setHintTextColor(GlyphPalette.textMuted())
        searchInput.background = GradientDrawable().apply {
            cornerRadius = dpF(12f)
            setColor(GlyphPalette.surfaceSubtle())
            setStroke(dp(1.2f), GlyphPalette.borderStrong())
        }
        searchBtn.refreshTheme()
        wifiBtn.refreshTheme()
        searchInput.setText("")
        visibility = VISIBLE
        renderCities(LauncherPrefs.PRESET_CITIES, focusFirst = true)
    }

    private fun runSearch() {
        val q = searchInput.text?.toString()?.trim().orEmpty()
        if (q.length < 2) {
            renderCities(LauncherPrefs.PRESET_CITIES, focusFirst = true)
            return
        }
        onToast("'$q' ARANIYOR...")
        scope.launch(Dispatchers.IO) {
            val found = WeatherService.searchCities(q)
            withContext(Dispatchers.Main) {
                if (found.isEmpty()) {
                    onToast("SONUÇ BULUNAMADI: $q")
                } else {
                    renderCities(found, focusFirst = true)
                }
            }
        }
    }

    private fun renderCities(cities: List<CityOption>, focusFirst: Boolean) {
        resultsContainer.removeAllViews()
        var first: View? = null
        cities.forEach { city ->
            val coords = String.format(Locale.US, "%.2f, %.2f", city.lat, city.lon)
            val row = GlyphMenuRow(
                context = context,
                title = city.name,
                subtitle = city.detail.ifEmpty { coords },
                valueTag = "SEÇ",
                onMoveFocus = onMoveSound,
                onClick = {
                    onCitySelected(city)
                    onClose()
                }
            )
            resultsContainer.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8f)
            })
            if (first == null) first = row
        }
        if (focusFirst) first?.post { first?.requestFocus() }
    }
}

/**
 * Overlay 5: Glyph TV Settings Overlay.
 * Updates setting row badges IN PLACE so focus NEVER flickers or drops when toggling options!
 */
class SettingsOverlay(
    context: Context,
    private val prefs: LauncherPrefs,
    private val onMoveSound: () -> Unit,
    private val onOpenCityPicker: () -> Unit,
    private val onSettingsChanged: (reloadApps: Boolean, reloadWeather: Boolean) -> Unit,
    private val onClose: () -> Unit
) : FocusTrappingOverlay(context) {

    private val listContainer = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
    }

    private lateinit var rowIconStyle: GlyphMenuRow
    private lateinit var rowWeatherMode: GlyphMenuRow
    private lateinit var rowCityPicker: GlyphMenuRow
    private lateinit var rowTheme: GlyphMenuRow
    private lateinit var rowClock: GlyphMenuRow
    private lateinit var rowBrightness: GlyphMenuRow
    private lateinit var rowSideload: GlyphMenuRow
    private lateinit var rowSound: GlyphMenuRow
    private lateinit var rowSystemSettings: GlyphMenuRow
    private val allRows = mutableListOf<GlyphMenuRow>()

    private val panel = makeModalPanel(context, 680f).apply {
        layoutParams = FrameLayout.LayoutParams(dp(680f), FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER)
        clipChildren = true
        clipToPadding = true
    }
    private val titleTv = TextView(context).apply {
        text = "GLYPH.TV AYARLARI"
        setTextColor(GlyphPalette.TEXT_PRIMARY)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        typeface = Typeface.MONOSPACE
        letterSpacing = 0.12f
    }
    private val verTv = TextView(context).apply {
        text = "v1.0.1 · ${SystemTools.getDeviceModelLabel()}"
        setTextColor(GlyphPalette.TEXT_MUTED)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
        typeface = Typeface.MONOSPACE
    }
    private val footerTv = TextView(context).apply {
        text = "OK: DEĞİŞTİR  ·  GERİ: KAPAT"
        setTextColor(GlyphPalette.TEXT_MUTED)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
        typeface = Typeface.MONOSPACE
    }

    init {
        setBackgroundColor(0xE0000000.toInt())
        setPadding(dp(36f), dp(24f), dp(36f), dp(24f))

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(0, dp(2f), 0, dp(2f))
        }
        header.addView(titleTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(verTv)

        buildSettingRows()

        val scroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            isFocusable = false
            clipChildren = true
            clipToPadding = true
            addView(listContainer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }

        panel.addView(header)
        panel.addView(makeSectionDivider(context))
        panel.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        panel.addView(makeSectionDivider(context))
        panel.addView(footerTv)
        addView(panel)
    }

    private fun buildSettingRows() {
        rowIconStyle = GlyphMenuRow(
            context,
            "Uygulama İkon Stili",
            "Nothing monokrom, orijinal renkli veya odakta renkli",
            prefs.iconStyle.label,
            onMoveFocus = onMoveSound
        ) {
            prefs.iconStyle = prefs.iconStyle.next()
            syncValuesInPlace()
            onSettingsChanged(false, false)
        }

        rowWeatherMode = GlyphMenuRow(
            context,
            "Hava Durumu Konum Modu",
            "Elle seçilen il/ilçe veya Wi-Fi IP otomatik konum",
            prefs.weatherLocationMode.label,
            onMoveFocus = onMoveSound
        ) {
            prefs.weatherLocationMode = prefs.weatherLocationMode.toggle()
            syncValuesInPlace()
            onSettingsChanged(false, true)
        }

        rowCityPicker = GlyphMenuRow(
            context,
            "Şehir / İlçe Seç veya Ara",
            "Şu anki konum: ${prefs.cityName}",
            "SEÇ",
            onMoveFocus = onMoveSound
        ) {
            onOpenCityPicker()
        }

        rowTheme = GlyphMenuRow(
            context,
            "Görünüm Teması",
            "Saf OLED siyah, Mat Karbon veya Nothing Açık tema",
            prefs.themeMode.label,
            onMoveFocus = onMoveSound
        ) {
            prefs.themeMode = prefs.themeMode.next()
            GlyphPalette.isLight = prefs.themeMode == ThemeMode.LIGHT
            applyTheme()
            syncValuesInPlace()
            onSettingsChanged(false, false)
        }

        rowClock = GlyphMenuRow(
            context,
            "Saat Formatı",
            "Dot-Matrix LED saat görünümü",
            if (prefs.use12hClock) "12 SAAT" else "24 SAAT",
            onMoveFocus = onMoveSound
        ) {
            prefs.use12hClock = !prefs.use12hClock
            syncValuesInPlace()
            onSettingsChanged(false, false)
        }

        rowBrightness = GlyphMenuRow(
            context,
            "Glyph LED Parlaklığı",
            "Gece karanlık oda konforu için LED yoğunluğu",
            "%${(prefs.ledBrightness * 100).toInt()}",
            onMoveFocus = onMoveSound
        ) {
            prefs.stepBrightness(1)
            syncValuesInPlace()
            onSettingsChanged(false, false)
        }

        rowSideload = GlyphMenuRow(
            context,
            "Sideload (Mobil) Uygulamalar",
            "APK ile sonradan kurulan mobil uygulamaları da listele",
            if (prefs.showSideloadedApps) "GÖSTER" else "SADECE TV",
            onMoveFocus = onMoveSound
        ) {
            prefs.showSideloadedApps = !prefs.showSideloadedApps
            syncValuesInPlace()
            onSettingsChanged(true, false)
        }

        rowSound = GlyphMenuRow(
            context,
            "Kumanda Tık Sesi",
            "D-Pad gezinmesinde hafif mekanik Glyph tıklaması",
            if (prefs.soundEnabled) "AÇIK" else "KAPALI",
            onMoveFocus = onMoveSound
        ) {
            prefs.soundEnabled = !prefs.soundEnabled
            syncValuesInPlace()
            onSettingsChanged(false, false)
        }

        rowSystemSettings = GlyphMenuRow(
            context,
            "Android TV Sistem Ayarları",
            "Cihazın kendi sistem ayarlarına geçiş yap",
            "SİSTEM",
            onMoveFocus = onMoveSound
        ) {
            onClose()
            SystemTools.openAndroidSettings(context, Settings.ACTION_SETTINGS)
        }

        allRows.clear()
        allRows.addAll(
            listOf(
                rowIconStyle,
                rowWeatherMode,
                rowCityPicker,
                rowTheme,
                rowClock,
                rowBrightness,
                rowSideload,
                rowSound,
                rowSystemSettings
            )
        )

        listContainer.removeAllViews()
        allRows.forEach { row ->
            listContainer.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8f)
            })
        }
    }

    private fun syncValuesInPlace() {
        rowIconStyle.updateValue(prefs.iconStyle.label)
        rowWeatherMode.updateValue(prefs.weatherLocationMode.label)
        rowCityPicker.updateSubtitle("Şu anki konum: ${prefs.cityName}")
        rowTheme.updateValue(prefs.themeMode.label)
        rowClock.updateValue(if (prefs.use12hClock) "12 SAAT" else "24 SAAT")
        rowBrightness.updateValue("%${(prefs.ledBrightness * 100).toInt()}")
        rowSideload.updateValue(if (prefs.showSideloadedApps) "GÖSTER" else "SADECE TV")
        rowSound.updateValue(if (prefs.soundEnabled) "AÇIK" else "KAPALI")
    }

    fun applyTheme() {
        setBackgroundColor(GlyphPalette.backdropColor())
        styleModalPanel(panel)
        titleTv.setTextColor(GlyphPalette.textPrimary())
        verTv.setTextColor(GlyphPalette.textMuted())
        footerTv.setTextColor(GlyphPalette.textMuted())
        allRows.forEach { it.refreshTheme() }
    }

    fun show(focusIndex: Int = 0) {
        applyTheme()
        syncValuesInPlace()
        visibility = VISIBLE
        val target = allRows.getOrNull(focusIndex.coerceIn(0, allRows.lastIndex))
        target?.post { target.requestFocus() }
    }
}

/**
 * Overlay 6: OLED Burn-In-Safe Drifting Dot-Matrix Screensaver.
 */
class ScreensaverOverlay(
    context: Context,
    private val onExit: () -> Unit
) : FocusTrappingOverlay(context) {

    val clockView = GlyphClockView(context).apply {
        screensaverMode = true
        brightness = 0.72f
    }
    private val metaTv = TextView(context).apply {
        setTextColor(0x66FFFFFF)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        typeface = Typeface.MONOSPACE
        letterSpacing = 0.16f
        gravity = Gravity.CENTER
    }
    private val driftBox = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
    }

    init {
        setBackgroundColor(Color.BLACK)
        isFocusable = true
        isFocusableInTouchMode = true

        driftBox.addView(clockView, LinearLayout.LayoutParams(dp(440f), dp(130f)))
        driftBox.addView(metaTv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(14f)
        })
        addView(driftBox, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER))

        setOnClickListener { onExit() }
    }

    fun show(metaText: String, use12h: Boolean) {
        clockView.use12h = use12h
        metaTv.text = metaText
        visibility = VISIBLE
        post { requestFocus() }
        driftRandomly()
    }

    fun driftRandomly() {
        val dx = ((Math.random() - 0.5) * dpF(140f)).toFloat()
        val dy = ((Math.random() - 0.5) * dpF(90f)).toFloat()
        driftBox.animate().translationX(dx).translationY(dy).setDuration(3600).start()
    }
}

/**
 * Overlay 7: Glyph Matrix Weather Detail & 3-Day Forecast Overlay.
 * Opens cleanly when pressing OK on the Home Weather Widget.
 */
class WeatherForecastOverlay(
    context: Context,
    private val onMoveSound: () -> Unit,
    private val onRefreshWeather: () -> Unit,
    private val onOpenCityPicker: () -> Unit,
    private val onClose: () -> Unit
) : FocusTrappingOverlay(context) {

    private val cityTitleTv = TextView(context).apply {
        setTextColor(GlyphPalette.TEXT_PRIMARY)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        letterSpacing = 0.1f
    }

    private val badgeTv = TextView(context).apply {
        setTextColor(0xFFFF6870.toInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
        typeface = Typeface.MONOSPACE
        setPadding(dp(8f), dp(3f), dp(8f), dp(3f))
        background = GradientDrawable().apply {
            cornerRadius = dpF(999f)
            setColor(0x22D71921)
            setStroke(dp(1f), 0x80D71921.toInt())
        }
    }

    private val currentDisc = GlyphWeatherDiscView(context)
    private val currentTempTv = TextView(context).apply {
        setTextColor(GlyphPalette.LED_WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 38f)
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        includeFontPadding = false
    }
    private val currentDescTv = TextView(context).apply {
        setTextColor(GlyphPalette.TEXT_PRIMARY)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        typeface = Typeface.MONOSPACE
        letterSpacing = 0.08f
    }
    private val currentMetaTv = TextView(context).apply {
        setTextColor(GlyphPalette.TEXT_SECONDARY)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        typeface = Typeface.MONOSPACE
    }

    private val daysRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        clipChildren = false
        clipToPadding = false
    }
    private val dayDiscs = mutableListOf<GlyphWeatherDiscView>()

    private val btnRefresh = GlyphPillButton(context, "YENİLE")
    private val btnCity = GlyphPillButton(context, "ŞEHİR DEĞİŞTİR")
    private val btnClose = GlyphPillButton(context, "KAPAT")

    private val panel = makeModalPanel(context, 780f)
    private val summaryStrip = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
    }

    init {
        setBackgroundColor(0xE2000000.toInt())
        setPadding(dp(36f), dp(24f), dp(36f), dp(24f))

        // Header
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        val dot = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(GlyphPalette.LED_RED)
            }
        }
        val subtitle = TextView(context).apply {
            text = "  //  3 GÜNLÜK TAHMİN"
            setTextColor(GlyphPalette.TEXT_MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.08f
        }
        val leftHead = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        leftHead.addView(dot, LinearLayout.LayoutParams(dp(8f), dp(8f)).apply { marginEnd = dp(10f) })
        leftHead.addView(cityTitleTv)
        leftHead.addView(subtitle)

        header.addView(leftHead, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(badgeTv)

        // Current Weather Summary Strip
        summaryStrip.addView(currentDisc, LinearLayout.LayoutParams(dp(74f), dp(74f)).apply { marginEnd = dp(16f) })

        val curInfo = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val topLine = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topLine.addView(currentTempTv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(14f) })
        topLine.addView(currentDescTv)
        curInfo.addView(topLine)
        curInfo.addView(currentMetaTv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4f) })
        summaryStrip.addView(curInfo, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        // Bottom Controls Row
        val actionsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(dp(4f), dp(6f), dp(4f), dp(4f))
        }
        btnRefresh.onFocusChangedCallback = { if (it) onMoveSound() }
        btnCity.onFocusChangedCallback = { if (it) onMoveSound() }
        btnClose.onFocusChangedCallback = { if (it) onMoveSound() }

        btnRefresh.setOnClickListener { onRefreshWeather() }
        btnCity.setOnClickListener { onOpenCityPicker() }
        btnClose.setOnClickListener { onClose() }

        actionsRow.addView(btnRefresh, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(10f) })
        actionsRow.addView(btnCity, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(10f) })
        actionsRow.addView(btnClose)

        panel.addView(header)
        panel.addView(makeSectionDivider(context))
        panel.addView(summaryStrip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14f) })
        panel.addView(daysRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(196f)))
        panel.addView(makeSectionDivider(context))
        panel.addView(actionsRow)

        addView(panel)
    }

    fun show(state: WeatherState, brightness: Float) {
        bind(state, brightness)
        visibility = VISIBLE
        daysRow.getChildAt(0)?.post { daysRow.getChildAt(0)?.requestFocus() }
            ?: btnClose.post { btnClose.requestFocus() }
    }

    fun bind(state: WeatherState, brightness: Float) {
        setBackgroundColor(GlyphPalette.backdropColor())
        styleModalPanel(panel)
        cityTitleTv.setTextColor(GlyphPalette.textPrimary())
        currentTempTv.setTextColor(GlyphPalette.textPrimary())
        currentDescTv.setTextColor(GlyphPalette.textPrimary())
        currentMetaTv.setTextColor(GlyphPalette.textSecondary())
        summaryStrip.background = GradientDrawable().apply {
            cornerRadius = dpF(14f)
            setColor(GlyphPalette.surfaceSubtle())
            setStroke(dp(1f), GlyphPalette.borderIdle())
        }
        btnRefresh.refreshTheme()
        btnCity.refreshTheme()
        btnClose.refreshTheme()

        cityTitleTv.text = state.cityName
        badgeTv.text = state.sourceBadge
        currentDisc.condition = state.condition
        currentDisc.brightness = brightness
        currentTempTv.text = "${state.temperatureC}°"
        currentDescTv.text = state.descriptionTr
        currentMetaTv.text = "HİSSEDİLEN ${state.feelsLikeC}°  ·  NEM %${state.humidityPct}  ·  RÜZGAR ${state.windKmh} KM/S"

        daysRow.removeAllViews()
        dayDiscs.clear()

        val days: List<DailyForecast> = state.forecast.take(3)
        days.forEachIndexed { idx, day ->
            val card = GlyphMatrixCard(context, cornerRadiusDp = 16f).apply {
                idleFillColor = if (GlyphPalette.isLight) 0xFFFFFFFF.toInt() else 0xFF0E0E12.toInt()
                setPadding(dp(14f), dp(12f), dp(14f), dp(12f))
                onFocusChangedCallback = { if (it) onMoveSound() }
            }

            val col = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
            }

            // Day + Date header
            val dayHeader = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val dayTv = TextView(context).apply {
                text = day.dayLabelTr
                setTextColor(GlyphPalette.textPrimary())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                letterSpacing = 0.08f
            }
            val dateTv = TextView(context).apply {
                text = day.dateShortTr
                setTextColor(GlyphPalette.textMuted())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
                typeface = Typeface.MONOSPACE
            }
            dayHeader.addView(dayTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            dayHeader.addView(dateTv)

            val disc = GlyphWeatherDiscView(context).apply {
                condition = day.condition
                this.brightness = brightness
            }
            dayDiscs.add(disc)

            // High / Low temps
            val tempRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            val maxTv = TextView(context).apply {
                text = "${day.maxC}°"
                setTextColor(GlyphPalette.textPrimary())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }
            val sepTv = TextView(context).apply {
                text = " / "
                setTextColor(GlyphPalette.textMuted())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = Typeface.MONOSPACE
            }
            val minTv = TextView(context).apply {
                text = "${day.minC}°"
                setTextColor(GlyphPalette.textSecondary())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = Typeface.MONOSPACE
            }
            tempRow.addView(maxTv)
            tempRow.addView(sepTv)
            tempRow.addView(minTv)

            val descTv = TextView(context).apply {
                text = day.descriptionTr
                setTextColor(GlyphPalette.textSecondary())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
                typeface = Typeface.MONOSPACE
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            }

            val precipTv = TextView(context).apply {
                text = "YAĞIŞ %${day.precipProbPct}"
                setTextColor(if (day.precipProbPct >= 50) GlyphPalette.LED_RED else GlyphPalette.textMuted())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
                typeface = Typeface.MONOSPACE
                gravity = Gravity.CENTER
            }

            col.addView(dayHeader, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            col.addView(disc, LinearLayout.LayoutParams(dp(76f), dp(76f)).apply {
                topMargin = dp(8f)
                bottomMargin = dp(8f)
            })
            col.addView(tempRow)
            col.addView(descTv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(3f) })
            col.addView(precipTv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(2f) })

            card.addView(col, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            daysRow.addView(card, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                if (idx < days.lastIndex) marginEnd = dp(12f)
            })
        }
    }

    fun invalidateDiscs() {
        currentDisc.invalidate()
        dayDiscs.forEach { it.invalidate() }
    }
}
