package com.glyphtv.launcher.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.glyphtv.launcher.data.IconStyle
import com.glyphtv.launcher.data.ThemeMode
import com.glyphtv.launcher.data.WeatherCondition
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

object GlyphPalette {
    const val OLED_BG = 0xFF000000.toInt()
    const val CARBON_BG = 0xFF0A0B0D.toInt()
    const val LIGHT_BG = 0xFFECECE8.toInt()

    const val SURFACE_OLED = 0xFF0B0B0D.toInt()
    const val SURFACE_CARBON = 0xFF121418.toInt()
    const val SURFACE_LIGHT = 0xFFF7F7F4.toInt()

    const val SURFACE_FOCUSED = 0xFF15151A.toInt()
    const val SURFACE_FOCUSED_LIGHT = 0xFFFFFFFF.toInt()

    const val BORDER_IDLE = 0x1EFFFFFF
    const val BORDER_FOCUSED = 0x52FFFFFF
    const val LED_WHITE = 0xFFF5F5F7.toInt()
    const val LED_RED = 0xFFD71921.toInt()
    const val TEXT_PRIMARY = 0xFFF5F5F7.toInt()
    const val TEXT_SECONDARY = 0xFF8E8E98.toInt()
    const val TEXT_MUTED = 0xFF5C5C66.toInt()

    // Live active theme state (updated by MainActivity.applyThemeAndVisuals)
    @Volatile
    var isLight: Boolean = false

    fun bgColor(mode: ThemeMode): Int = when (mode) {
        ThemeMode.OLED -> OLED_BG
        ThemeMode.CARBON -> CARBON_BG
        ThemeMode.LIGHT -> LIGHT_BG
    }

    fun surfaceColor(mode: ThemeMode): Int = when (mode) {
        ThemeMode.OLED -> SURFACE_OLED
        ThemeMode.CARBON -> SURFACE_CARBON
        ThemeMode.LIGHT -> SURFACE_LIGHT
    }

    fun surfaceFocused(): Int = if (isLight) SURFACE_FOCUSED_LIGHT else SURFACE_FOCUSED
    fun surfaceModal(): Int = if (isLight) 0xFFF5F5F2.toInt() else 0xFF09090C.toInt()
    fun surfaceSubtle(): Int = if (isLight) 0xFFE6E6E1.toInt() else 0xFF101014.toInt()
    fun backdropColor(): Int = if (isLight) 0xD2E4E4DF.toInt() else 0xE0000000.toInt()
    fun gridDotColor(): Int = if (isLight) 0x1A000000 else 0x0DFFFFFF
    fun borderIdle(): Int = if (isLight) 0x24000000 else BORDER_IDLE
    fun borderFocused(): Int = if (isLight) 0xAA111114.toInt() else BORDER_FOCUSED
    fun borderStrong(): Int = if (isLight) 0x38000000 else 0x34FFFFFF
    fun dividerColor(): Int = if (isLight) 0x1E000000 else 0x1EFFFFFF
    fun textPrimary(): Int = if (isLight) 0xFF111114.toInt() else TEXT_PRIMARY
    fun textSecondary(): Int = if (isLight) 0xFF56565E.toInt() else TEXT_SECONDARY
    fun textMuted(): Int = if (isLight) 0xFF85858E.toInt() else TEXT_MUTED
    fun ledPrimary(): Int = if (isLight) 0xFF141418.toInt() else LED_WHITE
    fun ledGlow(): Int = if (isLight) 0x22000000 else 0x48FFFFFF
    fun pillFillIdle(): Int = if (isLight) 0xFFF7F7F4.toInt() else SURFACE_OLED
    fun pillFillFocused(): Int = if (isLight) 0xFF141418.toInt() else SURFACE_FOCUSED
    fun pillTextFocused(): Int = if (isLight) 0xFFFFFFFF.toInt() else LED_WHITE
    fun iconBoxIdle(): Int = if (isLight) 0x0C000000 else 0x0BFFFFFF
    fun iconBoxFocused(): Int = if (isLight) 0x16000000 else 0x1AFFFFFF
    fun iconBoxStrokeIdle(): Int = if (isLight) 0x18000000 else 0x16FFFFFF
    fun iconBoxStrokeFocused(): Int = if (isLight) 0x38000000 else 0x44FFFFFF

    fun monochromeFilter(): ColorMatrixColorFilter {
        // High-contrast crisp Nothing OS monochrome filter
        val desat = ColorMatrix().apply { setSaturation(0f) }
        val contrast = 1.22f
        val shift = -20f
        val boost = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, shift,
                0f, contrast, 0f, 0f, shift,
                0f, 0f, contrast, 0f, shift,
                0f, 0f, 0f, 1f, 0f
            )
        )
        desat.postConcat(boost)
        return ColorMatrixColorFilter(desat)
    }
}

fun View.dp(value: Float): Int =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics).roundToInt()

fun View.dpF(value: Float): Float =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)

/**
 * Subtle precision dot-matrix hardware grid substrate (zero bitmap overhead).
 */
class GlyphDotBackgroundView(context: Context) : View(context) {
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x0DFFFFFF
        style = Paint.Style.FILL
    }
    var bgColor: Int = GlyphPalette.OLED_BG
        set(value) {
            field = value
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(bgColor)
        dotPaint.color = GlyphPalette.gridDotColor()
        val step = dpF(18f)
        val radius = dpF(0.95f)
        var y = step * 0.5f
        while (y < height) {
            var x = step * 0.5f
            while (x < width) {
                canvas.drawCircle(x, y, radius, dotPaint)
                x += step
            }
            y += step
        }
    }
}

/**
 * True circular LED Dot-Matrix Clock (HH:MM) with faint unlit LEDs & Nothing Red pulsing colon.
 */
class GlyphClockView(context: Context) : View(context) {

    var use12h: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    var brightness: Float = 1.0f
        set(value) {
            field = value.coerceIn(0.45f, 1.0f)
            invalidate()
        }

    var screensaverMode: Boolean = false

    private val offPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val glowWhitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val glowRedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val redPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val digits = mapOf(
        '0' to arrayOf("01110", "10001", "10011", "10101", "11001", "10001", "01110"),
        '1' to arrayOf("00100", "01100", "00100", "00100", "00100", "00100", "01110"),
        '2' to arrayOf("01110", "10001", "00001", "00110", "01000", "10000", "11111"),
        '3' to arrayOf("01110", "10001", "00001", "00110", "00001", "10001", "01110"),
        '4' to arrayOf("00010", "00110", "01010", "10010", "11111", "00010", "00010"),
        '5' to arrayOf("11111", "10000", "11110", "00001", "00001", "10001", "01110"),
        '6' to arrayOf("01110", "10000", "11110", "10001", "10001", "10001", "01110"),
        '7' to arrayOf("11111", "00001", "00010", "00100", "01000", "01000", "01000"),
        '8' to arrayOf("01110", "10001", "10001", "01110", "10001", "10001", "01110"),
        '9' to arrayOf("01110", "10001", "10001", "01111", "00001", "00010", "01100")
    )

    override fun onDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0) return

        val cal = Calendar.getInstance()
        var hour = cal.get(Calendar.HOUR_OF_DAY)
        if (use12h) {
            hour = hour % 12
            if (hour == 0) hour = 12
        }
        val minute = cal.get(Calendar.MINUTE)
        val ms = cal.get(Calendar.MILLISECOND)
        val colonOn = ms < 620

        val hh = hour.toString().padStart(2, '0')
        val mm = minute.toString().padStart(2, '0')

        val innerCols = 25
        val innerRows = 7
        val padX = if (screensaverMode) 0 else 1
        val padY = if (screensaverMode) 0 else 1
        val totalCols = innerCols + padX * 2
        val totalRows = innerRows + padY * 2

        val pitch = min(width.toFloat() / (totalCols + 0.6f), height.toFloat() / (totalRows + 0.4f))
        val gridW = (totalCols - 1) * pitch
        val gridH = (totalRows - 1) * pitch
        val startX = (width - gridW) * 0.5f
        val startY = (height - gridH) * 0.5f
        val r = pitch * 0.36f

        val b = brightness
        val light = GlyphPalette.isLight && !screensaverMode
        offPaint.color = if (light) Color.argb((28 * b).roundToInt(), 0, 0, 0) else Color.argb((20 * b).roundToInt(), 255, 255, 255)
        whitePaint.color = if (light) Color.argb((242 * b).roundToInt(), 18, 18, 22) else Color.argb((248 * b).roundToInt(), 246, 246, 250)
        glowWhitePaint.color = if (light) Color.argb((18 * b).roundToInt(), 0, 0, 0) else Color.argb((42 * b).roundToInt(), 255, 255, 255)
        redPaint.color = Color.argb((245 * b).roundToInt(), 215, 25, 33)
        glowRedPaint.color = Color.argb((72 * b).roundToInt(), 215, 25, 33)

        // Build lit mask: 0 = off, 1 = white, 2 = red
        val mask = Array(innerRows) { IntArray(innerCols) }

        fun stamp(ch: Char, offsetCol: Int) {
            val bmp = digits[ch] ?: return
            for (row in 0 until 7) {
                for (col in 0 until 5) {
                    if (bmp[row][col] == '1') {
                        mask[row][offsetCol + col] = 1
                    }
                }
            }
        }

        stamp(hh[0], 0)
        stamp(hh[1], 6)
        if (colonOn) {
            mask[2][12] = 2
            mask[4][12] = 2
        }
        stamp(mm[0], 14)
        stamp(mm[1], 20)

        for (row in 0 until totalRows) {
            val cy = startY + row * pitch
            val ir = row - padY
            for (col in 0 until totalCols) {
                val cx = startX + col * pitch
                val ic = col - padX
                val state = if (ir in 0 until innerRows && ic in 0 until innerCols) mask[ir][ic] else 0

                when (state) {
                    0 -> if (!screensaverMode) canvas.drawCircle(cx, cy, r, offPaint)
                    1 -> {
                        canvas.drawCircle(cx, cy, r * 1.48f, glowWhitePaint)
                        canvas.drawCircle(cx, cy, r, whitePaint)
                    }
                    2 -> {
                        canvas.drawCircle(cx, cy, r * 1.7f, glowRedPaint)
                        canvas.drawCircle(cx, cy, r, redPaint)
                    }
                }
            }
        }
    }
}

/**
 * 30-LED dot-matrix seconds strip with glowing Nothing Red leading LED.
 */
class GlyphSecondsBarView(context: Context) : View(context) {
    var brightness: Float = 1.0f

    private val offPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dimPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val redPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val redGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0) return
        val count = 30
        val sec = Calendar.getInstance().get(Calendar.SECOND)
        val activeIdx = sec / 2
        val pad = dpF(5f)
        val step = (width - pad * 2f) / (count - 1)
        val cy = height * 0.5f
        val r = dpF(2.0f)

        val b = brightness
        val light = GlyphPalette.isLight
        offPaint.color = if (light) Color.argb((28 * b).roundToInt(), 0, 0, 0) else Color.argb((22 * b).roundToInt(), 255, 255, 255)
        dimPaint.color = if (light) Color.argb((110 * b).roundToInt(), 18, 18, 22) else Color.argb((84 * b).roundToInt(), 255, 255, 255)
        redPaint.color = Color.argb((245 * b).roundToInt(), 215, 25, 33)
        redGlowPaint.color = Color.argb((80 * b).roundToInt(), 215, 25, 33)

        for (i in 0 until count) {
            val cx = pad + i * step
            when {
                i == activeIdx -> {
                    canvas.drawCircle(cx, cy, r * 2.1f, redGlowPaint)
                    canvas.drawCircle(cx, cy, r * 1.35f, redPaint)
                }
                i < activeIdx -> canvas.drawCircle(cx, cy, r, dimPaint)
                else -> canvas.drawCircle(cx, cy, r, offPaint)
            }
        }
    }
}

/**
 * Nothing Phone (3)-inspired Circular 17x17 LED Glyph Matrix Weather Disc.
 */
class GlyphWeatherDiscView(context: Context) : View(context) {

    var condition: WeatherCondition = WeatherCondition.PARTLY_CLOUDY
        set(value) {
            field = value
            invalidate()
        }

    var brightness: Float = 1.0f

    private val discBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF070709.toInt()
        style = Paint.Style.FILL
    }
    private val discBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x26FFFFFF
        style = Paint.Style.STROKE
        strokeWidth = dpF(1.2f)
    }
    private val offPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dimPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val whiteGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val redPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val redGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private val grid = Array(17) { IntArray(17) } // 0=off, 1=dim, 2=white, 3=red
    private val startMs = System.currentTimeMillis()

    override fun onDraw(canvas: Canvas) {
        whitePaint.color = GlyphPalette.ledPrimary()
        val size = min(width, height).toFloat()
        if (size <= 0f) return

        val cx = width * 0.5f
        val cy = height * 0.5f
        val discR = size * 0.48f

        val light = GlyphPalette.isLight
        discBgPaint.color = if (light) 0xFFECECE7.toInt() else 0xFF070709.toInt()
        discBorderPaint.color = if (light) 0x26000000 else 0x26FFFFFF

        canvas.drawCircle(cx, cy, discR, discBgPaint)
        canvas.drawCircle(cx, cy, discR, discBorderPaint)

        val n = 17
        val center = 8.0
        val maxR = 8.15
        val innerSize = size * 0.84f
        val pitch = innerSize / (n - 1)
        val originX = cx - innerSize * 0.5f
        val originY = cy - innerSize * 0.5f
        val dotR = pitch * 0.33f

        for (y in 0 until n) {
            for (x in 0 until n) grid[y][x] = 0
        }

        fun setCell(x: Double, y: Double, state: Int) {
            val ix = x.roundToInt()
            val iy = y.roundToInt()
            if (ix !in 0 until n || iy !in 0 until n) return
            if (hypot(ix - center, iy - center) > maxR) return
            grid[iy][ix] = state
        }

        fun drawCloud(ox: Double, oy: Double) {
            val pts = arrayOf(
                -2 to 0, -1 to 0, 0 to 0, 1 to 0, 2 to 0, 3 to 0,
                -3 to 1, -2 to 1, -1 to 1, 0 to 1, 1 to 1, 2 to 1, 3 to 1, 4 to 1,
                -3 to 2, -2 to 2, -1 to 2, 0 to 2, 1 to 2, 2 to 2, 3 to 2, 4 to 2,
                -1 to -1, 0 to -1, 1 to -1, 2 to -1
            )
            for ((dx, dy) in pts) setCell(ox + dx, oy + dy, 2)
        }

        val t = (System.currentTimeMillis() - startMs) / 1000.0

        when (condition) {
            WeatherCondition.CLEAR -> {
                for (y in 0 until n) {
                    for (x in 0 until n) {
                        val d = hypot(x - center, y - center)
                        if (d <= 2.35) setCell(x.toDouble(), y.toDouble(), if (d <= 1.05) 3 else 2)
                    }
                }
                val baseAngle = t * 0.45
                for (i in 0 until 8) {
                    val a = baseAngle + i * PI * 2.0 / 8.0
                    val maxRay = if (sin(t * 2.4 + i) > -0.2) 6.4 else 5.4
                    var r = 4.2
                    while (r <= maxRay) {
                        setCell(center + cos(a) * r, center + sin(a) * r, 2)
                        r += 1.05
                    }
                }
            }
            WeatherCondition.PARTLY_CLOUDY -> {
                val sx = 5.0
                val sy = 5.0
                for (dy in -2..2) {
                    for (dx in -2..2) {
                        val d = hypot(dx.toDouble(), dy.toDouble())
                        if (d <= 1.1) setCell(sx + dx, sy + dy, 3)
                        else if (d <= 2.1) setCell(sx + dx, sy + dy, 2)
                    }
                }
                val drift = sin(t * 1.1) * 0.7
                drawCloud(8.5 + drift, 9.5)
            }
            WeatherCondition.CLOUDY -> {
                val drift1 = sin(t * 0.9) * 0.9
                val drift2 = cos(t * 0.7) * 0.7
                val backPts = arrayOf(
                    -2 to 0, -1 to 0, 0 to 0, 1 to 0, 2 to 0,
                    -3 to 1, -2 to 1, -1 to 1, 0 to 1, 1 to 1, 2 to 1, 3 to 1
                )
                for ((dx, dy) in backPts) setCell(7.0 + drift2 + dx, 5.0 + dy, 1)
                drawCloud(8.2 + drift1, 9.2)
                setCell(12.0 + drift1, 8.0, 3)
            }
            WeatherCondition.RAIN -> {
                drawCloud(7.6, 5.6)
                val lanes = doubleArrayOf(5.0, 7.0, 9.0, 11.0)
                lanes.forEachIndexed { idx, lx ->
                    val yPos = 9.0 + ((t * 5.0 + idx * 1.7) % 6.0)
                    setCell(lx, yPos, if (idx == 1) 3 else 2)
                    setCell(lx, yPos - 1.1, 1)
                }
            }
            WeatherCondition.STORM -> {
                drawCloud(7.6, 5.2)
                val flash = sin(t * 7.5) > -0.15
                val bolt = arrayOf(
                    9 to 8, 8 to 9, 7 to 10, 8 to 10, 9 to 10, 8 to 11, 7 to 12, 6 to 13
                )
                bolt.forEachIndexed { i, (bx, by) ->
                    val st = if (flash) (if (i % 2 == 0) 3 else 2) else 1
                    setCell(bx.toDouble(), by.toDouble(), st)
                }
            }
            WeatherCondition.SNOW -> {
                drawCloud(7.6, 5.2)
                val xs = doubleArrayOf(5.0, 7.5, 10.0, 12.0)
                val speeds = doubleArrayOf(2.1, 1.8, 2.4, 2.0)
                val phases = doubleArrayOf(0.0, 2.1, 1.1, 3.4)
                for (i in 0 until 4) {
                    val y = 9.0 + ((t * speeds[i] + phases[i]) % 6.2)
                    val sway = sin(t * 2.0 + phases[i]) * 0.7
                    setCell(xs[i] + sway, y, if (i == 2) 3 else 2)
                }
            }
            WeatherCondition.NIGHT -> {
                for (y in 0 until n) {
                    for (x in 0 until n) {
                        val d1 = hypot(x - 7.8, y - 8.2)
                        val d2 = hypot(x - 10.1, y - 7.0)
                        if (d1 <= 4.3 && d2 >= 3.6) setCell(x.toDouble(), y.toDouble(), 2)
                    }
                }
                setCell(12.0, 5.0, if (sin(t * 3.1) > 0) 3 else 1)
                setCell(13.0, 9.0, if (cos(t * 2.4) > 0) 2 else 1)
                setCell(4.0, 12.0, if (cos(t * 2.4) > 0) 2 else 1)
            }
        }

        val b = brightness
        offPaint.color = if (light) Color.argb((28 * b).roundToInt(), 0, 0, 0) else Color.argb((20 * b).roundToInt(), 255, 255, 255)
        dimPaint.color = if (light) Color.argb((95 * b).roundToInt(), 18, 18, 22) else Color.argb((74 * b).roundToInt(), 255, 255, 255)
        whitePaint.color = if (light) Color.argb((240 * b).roundToInt(), 18, 18, 22) else Color.argb((246 * b).roundToInt(), 246, 246, 250)
        whiteGlowPaint.color = if (light) Color.argb((18 * b).roundToInt(), 0, 0, 0) else Color.argb((45 * b).roundToInt(), 255, 255, 255)
        redPaint.color = Color.argb((245 * b).roundToInt(), 215, 25, 33)
        redGlowPaint.color = Color.argb((78 * b).roundToInt(), 215, 25, 33)

        for (y in 0 until n) {
            for (x in 0 until n) {
                if (hypot(x - center, y - center) > maxR) continue
                val px = originX + x * pitch
                val py = originY + y * pitch
                when (grid[y][x]) {
                    0 -> canvas.drawCircle(px, py, dotR, offPaint)
                    1 -> canvas.drawCircle(px, py, dotR, dimPaint)
                    2 -> {
                        canvas.drawCircle(px, py, dotR * 1.45f, whiteGlowPaint)
                        canvas.drawCircle(px, py, dotR, whitePaint)
                    }
                    3 -> {
                        canvas.drawCircle(px, py, dotR * 1.65f, redGlowPaint)
                        canvas.drawCircle(px, py, dotR, redPaint)
                    }
                }
            }
        }
    }
}

/**
 * 3x3 Dot-Matrix Icon with Nothing Red center LED for the "Tüm Uygulamalar" tile.
 */
class GlyphMatrix9DotsView(context: Context) : View(context) {
    private val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GlyphPalette.LED_WHITE }
    private val redPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GlyphPalette.LED_RED }
    private val redGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x55D71921 }

    override fun onDraw(canvas: Canvas) {
        whitePaint.color = GlyphPalette.ledPrimary()
        val size = min(width, height).toFloat()
        val gap = size * 0.30f
        val cx = width * 0.5f
        val cy = height * 0.5f
        val r = size * 0.105f

        for (row in -1..1) {
            for (col in -1..1) {
                val x = cx + col * gap
                val y = cy + row * gap
                if (row == 0 && col == 0) {
                    canvas.drawCircle(x, y, r * 1.8f, redGlow)
                    canvas.drawCircle(x, y, r * 1.1f, redPaint)
                } else {
                    canvas.drawCircle(x, y, r, whitePaint)
                }
            }
        }
    }
}

/**
 * Signature Nothing Glyph Matrix Card Container.
 * Draws crisp segmented glowing white LED border strips + Nothing Red corner beacon when focused.
 */
open class GlyphMatrixCard(
    context: Context,
    private val cornerRadiusDp: Float = 16f,
    private val dashedIdle: Boolean = false
) : FrameLayout(context) {

    var idleFillColor: Int = GlyphPalette.SURFACE_OLED
        set(value) {
            field = value
            updateBackgroundDrawable(isFocused)
        }

    var onFocusChangedCallback: ((Boolean) -> Unit)? = null

    private val ledWhitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = GlyphPalette.LED_WHITE
        style = Paint.Style.FILL
    }
    private val ledGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x48FFFFFF
        style = Paint.Style.FILL
    }
    private val beaconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = GlyphPalette.LED_RED
        style = Paint.Style.FILL
    }
    private val beaconGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x66D71921
        style = Paint.Style.FILL
    }
    private val rect = RectF()
    private val hwInterpolator = PathInterpolator(0.22f, 1f, 0.36f, 1f)
    private var glyphProgress: Float = 0f
    private var pulsePhase: Float = 0f
    private var focusAnimator: ValueAnimator? = null
    private var pulseAnimator: ValueAnimator? = null

    init {
        isFocusable = true
        isFocusableInTouchMode = false
        isClickable = true
        setWillNotDraw(false)
        clipChildren = false
        clipToPadding = false
        updateBackgroundDrawable(false)
    }

    protected fun updateBackgroundDrawable(focused: Boolean) {
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpF(cornerRadiusDp)
            setColor(if (focused) GlyphPalette.surfaceFocused() else idleFillColor)
            val strokeW = dp(if (focused) 1.5f else 1f)
            val strokeColor = if (focused) GlyphPalette.borderFocused() else GlyphPalette.borderIdle()
            if (dashedIdle && !focused) {
                setStroke(strokeW, if (GlyphPalette.isLight) 0x44000000 else 0x33FFFFFF, dpF(5f), dpF(4f))
            } else {
                setStroke(strokeW, strokeColor)
            }
        }
        background = bg
    }

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: android.graphics.Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        updateBackgroundDrawable(gainFocus)

        animate()
            .translationY(if (gainFocus) -dpF(4f) else 0f)
            .scaleX(if (gainFocus) 1.018f else 1f)
            .scaleY(if (gainFocus) 1.018f else 1f)
            .setDuration(240)
            .setInterpolator(hwInterpolator)
            .start()

        focusAnimator?.cancel()
        focusAnimator = ValueAnimator.ofFloat(glyphProgress, if (gainFocus) 1f else 0f).apply {
            duration = if (gainFocus) 280L else 170L
            interpolator = hwInterpolator
            addUpdateListener {
                glyphProgress = it.animatedValue as Float
                invalidate()
            }
            start()
        }

        pulseAnimator?.cancel()
        if (gainFocus) {
            pulseAnimator = ValueAnimator.ofFloat(0f, (PI * 2.0).toFloat()).apply {
                duration = 2200L
                repeatCount = ValueAnimator.INFINITE
                addUpdateListener {
                    pulsePhase = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        } else {
            pulsePhase = 0f
        }

        onFocusChangedCallback?.invoke(gainFocus)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        focusAnimator?.cancel()
        pulseAnimator?.cancel()
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        val p = glyphProgress
        if (p <= 0.01f) return

        val w = width.toFloat()
        val h = height.toFloat()
        val inset = dpF(2.2f)
        val thick = dpF(2.8f)
        val r = thick * 0.5f

        // Smooth Nothing Glyph LED ignition & breathing glow
        val breath = 0.86f + 0.14f * ((sin(pulsePhase.toDouble()).toFloat() + 1f) * 0.5f)
        val whiteAlpha = (248f * p * breath).roundToInt().coerceIn(0, 255)
        val glowAlpha = ((if (GlyphPalette.isLight) 34f else 90f) * p * breath).roundToInt().coerceIn(0, 255)
        val redAlpha = (255f * p).roundToInt().coerceIn(0, 255)
        val redGlowAlpha = ((95f + 50f * ((sin(pulsePhase.toDouble()).toFloat() + 1f) * 0.5f)) * p)
            .roundToInt().coerceIn(0, 255)

        ledWhitePaint.color = if (GlyphPalette.isLight) {
            Color.argb(whiteAlpha, 18, 18, 22)
        } else {
            Color.argb(whiteAlpha, 248, 248, 252)
        }
        ledGlowPaint.color = if (GlyphPalette.isLight) {
            Color.argb(glowAlpha, 0, 0, 0)
        } else {
            Color.argb(glowAlpha, 255, 255, 255)
        }
        beaconPaint.color = Color.argb(redAlpha, 215, 25, 33)
        beaconGlowPaint.color = Color.argb(redGlowAlpha, 215, 25, 33)

        // Segment extension factor (grows smoothly from 22% -> 100% like prototype CSS scale 0.3 -> 1.0)
        val grow = 0.22f + 0.78f * p

        // Top Glyph LED strip (grows left -> right)
        val topFull = w * 0.36f
        val topLen = topFull * grow
        rect.set(w * 0.16f, inset, w * 0.16f + topLen, inset + thick)
        canvas.drawRoundRect(rect.left - 3f, rect.top - 2.5f, rect.right + 3f, rect.bottom + 2.5f, r + 2f, r + 2f, ledGlowPaint)
        canvas.drawRoundRect(rect, r, r, ledWhitePaint)

        // Bottom Glyph LED strip (grows right -> left)
        val botFull = w * 0.42f
        val botLen = botFull * grow
        val botEnd = w * 0.86f
        rect.set(botEnd - botLen, h - inset - thick, botEnd, h - inset)
        canvas.drawRoundRect(rect.left - 3f, rect.top - 2.5f, rect.right + 3f, rect.bottom + 2.5f, r + 2f, r + 2f, ledGlowPaint)
        canvas.drawRoundRect(rect, r, r, ledWhitePaint)

        // Left Glyph LED strip (grows bottom -> top)
        val leftFull = h * 0.38f
        val leftLen = leftFull * grow
        val leftBottom = h * 0.82f
        rect.set(inset, leftBottom - leftLen, inset + thick, leftBottom)
        canvas.drawRoundRect(rect.left - 2.5f, rect.top - 3f, rect.right + 2.5f, rect.bottom + 3f, r + 2f, r + 2f, ledGlowPaint)
        canvas.drawRoundRect(rect, r, r, ledWhitePaint)

        // Right Glyph LED strip (grows top -> bottom)
        val rightFull = h * 0.32f
        val rightLen = rightFull * grow
        val rightTop = h * 0.22f
        rect.set(w - inset - thick, rightTop, w - inset, rightTop + rightLen)
        canvas.drawRoundRect(rect.left - 2.5f, rect.top - 3f, rect.right + 2.5f, rect.bottom + 3f, r + 2f, r + 2f, ledGlowPaint)
        canvas.drawRoundRect(rect, r, r, ledWhitePaint)

        // Nothing Red Corner Beacon LED (pops in + softly pulses)
        val bx = w - dpF(12f)
        val by = dpF(12f)
        val br = dpF(3.4f) * (0.45f + 0.55f * p)
        canvas.drawCircle(bx, by, br * (2.0f + 0.35f * breath), beaconGlowPaint)
        canvas.drawCircle(bx, by, br, beaconPaint)
    }
}

/**
 * Tactile TV App Tile supporting Monokrom / Renkli / Odakta Renkli icon modes.
 */
class GlyphAppTileView(
    context: Context,
    dashedIdle: Boolean = false
) : GlyphMatrixCard(context, cornerRadiusDp = 15f, dashedIdle = dashedIdle) {

    private val indexLabel = TextView(context).apply {
        setTextColor(GlyphPalette.TEXT_MUTED)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
        typeface = Typeface.MONOSPACE
    }

    private val pinBadge = TextView(context).apply {
        text = "FAVORİ"
        setTextColor(0xFFFF6B72.toInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f)
        typeface = Typeface.MONOSPACE
        setPadding(dp(6f), dp(2f), dp(6f), dp(2f))
        background = GradientDrawable().apply {
            cornerRadius = dpF(99f)
            setColor(0x28D71921)
            setStroke(dp(1f), 0x80D71921.toInt())
        }
        visibility = GONE
    }

    private val iconBox = FrameLayout(context).apply {
        background = GradientDrawable().apply {
            cornerRadius = dpF(13f)
            setColor(0x0BFFFFFF)
            setStroke(dp(1f), 0x16FFFFFF)
        }
    }

    private val iconView = ImageView(context).apply {
        scaleType = ImageView.ScaleType.FIT_CENTER
    }

    private val nameLabel = TextView(context).apply {
        setTextColor(GlyphPalette.TEXT_SECONDARY)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        gravity = Gravity.CENTER
    }

    private var currentIconStyle: IconStyle = IconStyle.MONOCHROME
    private val monoFilter = GlyphPalette.monochromeFilter()

    init {
        setPadding(dp(10f), dp(10f), dp(10f), dp(10f))

        addView(indexLabel, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.TOP or Gravity.START
            marginStart = dp(2f)
        })

        addView(pinBadge, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.TOP or Gravity.END
            marginEnd = dp(4f)
        })

        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }

        val boxSize = dp(52f)
        iconBox.addView(iconView, LayoutParams(dp(34f), dp(34f), Gravity.CENTER))
        column.addView(iconBox, LinearLayout.LayoutParams(boxSize, boxSize).apply {
            topMargin = dp(8f)
            bottomMargin = dp(8f)
        })
        column.addView(nameLabel, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        addView(column, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    fun bindApp(
        indexText: String,
        label: String,
        icon: Drawable?,
        iconStyle: IconStyle,
        showPinBadge: Boolean = false
    ) {
        currentIconStyle = iconStyle
        indexLabel.text = indexText
        nameLabel.text = label
        indexLabel.setTextColor(GlyphPalette.textMuted())
        nameLabel.setTextColor(if (isFocused) GlyphPalette.textPrimary() else GlyphPalette.textSecondary())
        iconBox.background = GradientDrawable().apply {
            cornerRadius = dpF(13f)
            setColor(if (isFocused) GlyphPalette.iconBoxFocused() else GlyphPalette.iconBoxIdle())
            setStroke(dp(1f), if (isFocused) GlyphPalette.iconBoxStrokeFocused() else GlyphPalette.iconBoxStrokeIdle())
        }
        pinBadge.visibility = if (showPinBadge) VISIBLE else GONE
        iconBox.removeAllViews()
        iconBox.addView(iconView, LayoutParams(dp(34f), dp(34f), Gravity.CENTER))
        val freshIcon = icon?.constantState?.newDrawable(resources)?.mutate() ?: icon?.mutate()
        freshIcon?.clearColorFilter()
        iconView.clearColorFilter()
        iconView.setImageDrawable(freshIcon)
        applyIconFilter(isFocused)
    }

    fun bindAllAppsTile() {
        indexLabel.text = "++"
        nameLabel.text = "Tüm Uygulamalar"
        indexLabel.setTextColor(GlyphPalette.textMuted())
        nameLabel.setTextColor(if (isFocused) GlyphPalette.textPrimary() else GlyphPalette.textSecondary())
        iconBox.background = GradientDrawable().apply {
            cornerRadius = dpF(13f)
            setColor(if (isFocused) GlyphPalette.iconBoxFocused() else GlyphPalette.iconBoxIdle())
            setStroke(dp(1f), if (isFocused) GlyphPalette.iconBoxStrokeFocused() else GlyphPalette.iconBoxStrokeIdle())
        }
        pinBadge.visibility = GONE
        iconBox.removeAllViews()
        iconBox.addView(GlyphMatrix9DotsView(context), LayoutParams(dp(28f), dp(28f), Gravity.CENTER))
    }

    private fun applyIconFilter(focused: Boolean) {
        val drawable = iconView.drawable
        when (currentIconStyle) {
            IconStyle.MONOCHROME -> {
                drawable?.colorFilter = monoFilter
                iconView.colorFilter = monoFilter
                iconView.alpha = if (focused) 1.0f else 0.84f
            }
            IconStyle.COLOR -> {
                drawable?.clearColorFilter()
                iconView.clearColorFilter()
                iconView.alpha = if (focused) 1.0f else 0.94f
            }
            IconStyle.ACCENT_ON_FOCUS -> {
                if (focused) {
                    drawable?.clearColorFilter()
                    iconView.clearColorFilter()
                    iconView.alpha = 1.0f
                } else {
                    drawable?.colorFilter = monoFilter
                    iconView.colorFilter = monoFilter
                    iconView.alpha = 0.80f
                }
            }
        }
        iconView.invalidate()
    }

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: android.graphics.Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        nameLabel.setTextColor(if (gainFocus) GlyphPalette.textPrimary() else GlyphPalette.textSecondary())
        nameLabel.setTypeface(null, if (gainFocus) Typeface.BOLD else Typeface.NORMAL)
        indexLabel.setTextColor(if (gainFocus) GlyphPalette.textSecondary() else GlyphPalette.textMuted())
        iconBox.background = GradientDrawable().apply {
            cornerRadius = dpF(13f)
            setColor(if (gainFocus) GlyphPalette.iconBoxFocused() else GlyphPalette.iconBoxIdle())
            setStroke(dp(1f), if (gainFocus) GlyphPalette.iconBoxStrokeFocused() else GlyphPalette.iconBoxStrokeIdle())
        }
        applyIconFilter(gainFocus)
    }
}

/**
 * Minimal Hardware Pill Button used on the Top Status Bar & Drawer Tabs.
 */
class GlyphPillButton(context: Context, label: String) : TextView(context) {
    var activeAccent: Boolean = false
        set(value) {
            field = value
            refreshBg(isFocused)
        }

    var onFocusChangedCallback: ((Boolean) -> Unit)? = null

    init {
        text = label
        isFocusable = true
        isClickable = true
        gravity = Gravity.CENTER
        typeface = Typeface.MONOSPACE
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
        letterSpacing = 0.08f
        setPadding(dp(12f), dp(7f), dp(12f), dp(7f))
        refreshBg(false)
    }

    fun refreshTheme() {
        refreshBg(isFocused)
    }

    private fun refreshBg(focused: Boolean) {
        setTextColor(
            when {
                focused -> GlyphPalette.pillTextFocused()
                activeAccent -> GlyphPalette.textPrimary()
                else -> GlyphPalette.textSecondary()
            }
        )
        background = GradientDrawable().apply {
            cornerRadius = dpF(999f)
            setColor(
                when {
                    focused -> GlyphPalette.pillFillFocused()
                    activeAccent -> 0x22D71921
                    else -> GlyphPalette.pillFillIdle()
                }
            )
            setStroke(
                dp(if (focused) 1.5f else 1f),
                when {
                    focused -> GlyphPalette.ledPrimary()
                    activeAccent -> 0x99D71921.toInt()
                    else -> GlyphPalette.borderIdle()
                }
            )
        }
    }

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: android.graphics.Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        refreshBg(gainFocus)
        animate()
            .scaleX(if (gainFocus) 1.04f else 1f)
            .scaleY(if (gainFocus) 1.04f else 1f)
            .setDuration(150)
            .start()
        onFocusChangedCallback?.invoke(gainFocus)
    }
}
