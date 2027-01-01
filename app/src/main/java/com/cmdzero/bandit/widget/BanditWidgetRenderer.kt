package com.cmdzero.bandit.widget

import java.time.ZoneId
import com.cmdzero.bandit.health.BanditSleepEngine
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.cmdzero.bandit.R
import com.cmdzero.bandit.ble.BanditBleHolder
import com.cmdzero.bandit.ble.ConnectionState
import com.cmdzero.bandit.ble.JRingProtocol
import com.cmdzero.bandit.data.BanditPreferences
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import kotlin.math.roundToInt

data class WidgetSnapshot(
    val ringName: String,
    val connected: Boolean,
    val batteryPct: Int?,
    val steps: Int,
    val strainPct: Int,
    val recoveryPct: Int?,
    val sleepMinutes: Int,
    val sleepGoalMinutes: Int,
    val hrBpm: Int?,
    val spo2Pct: Int?,
    val lastSyncLabel: String,
    val isDark: Boolean
)

object BanditWidgetRenderer {

    suspend fun loadSnapshot(context: Context): WidgetSnapshot {
        val prefs = BanditPreferences(context)
        val s = prefs.settingsFlow.first()
        val live = BanditBleHolder.peek()?.liveData?.value

        val todayIso = LocalDate.now().toString()
        val isSameDay = s.cachedStatsDate == todayIso || s.cachedStatsDate.isBlank()

        val steps = if (live != null && live.steps > 0) live.steps else if (isSameDay) s.cachedSteps else 0
        val calories = if (live != null && live.calories > 0) live.calories else if (isSameDay) s.cachedCalories else 0
        val strainPct = ((steps / 8000f) * 85f + (calories / 500f) * 15f).roundToInt().coerceIn(0, 100)

        val blocks = if (live != null && live.sleepBlocks.isNotEmpty()) {
            live.sleepBlocks
        } else {
            BanditPreferences.parseCachedSleepBlocks(s.cachedSleepCsv)
        }
        val stepBlocks = if (live != null && live.stepBlocks.isNotEmpty()) {
            live.stepBlocks
        } else {
            BanditPreferences.parseCachedStepBlocks(s.cachedStepBlocksCsv)
        }
        val hrTimed = if (live != null && live.storedHrTimed.isNotEmpty()) {
            live.storedHrTimed
        } else {
            BanditPreferences.parseCachedHrTimed(s.cachedHrTimedCsv)
        }
        val overnight = BanditSleepEngine.resolveOvernightSleep(blocks, stepBlocks, hrTimed, LocalDate.now(), ZoneId.systemDefault(), s.confirmedSleepWindowFor(LocalDate.now()))
        val sleepMin = BanditSleepEngine.asleepMinutes(overnight)

        val hr = live?.heartRateBpm ?: s.cachedHr
        val rhr = live?.restingHeartRateBpm ?: s.cachedRhr
        val spo2 = live?.spo2Percent ?: s.cachedSpo2
        val battery = (live?.batteryPercent ?: s.cachedBattery)?.takeIf { it in 1..100 }
        val connected = live?.connectionState == ConnectionState.CONNECTED

        val trends = BanditPreferences.parseDailyTrends(s.dailyTrendsCsv)
        val todayTrend = trends.lastOrNull { it.dateIso == todayIso }
        val recoveryPct = todayTrend?.readinessScore?.takeIf { it > 0 } ?: run {
            var score = 75
            if (sleepMin > 0) {
                val ratio = sleepMin.toFloat() / s.sleepGoalMinutes.coerceAtLeast(300)
                score = (score * 0.5f + (ratio.coerceIn(0f, 1.15f) * 100f) * 0.5f).roundToInt()
            }
            if (rhr != null && rhr in 40..100) {
                if (rhr <= 62) score += 6 else if (rhr >= 78) score -= 8
            }
            if (spo2 != null && spo2 < 94) score -= 8
            if (sleepMin == 0 && rhr == null && hr == null) null else score.coerceIn(10, 100)
        }

        val sysDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val isDark = when (s.themeMode) {
            "dark" -> true
            "light" -> false
            else -> sysDark
        }

        return WidgetSnapshot(
            ringName = s.displayRingName(),
            connected = connected,
            batteryPct = battery,
            steps = steps,
            strainPct = strainPct,
            recoveryPct = recoveryPct,
            sleepMinutes = sleepMin,
            sleepGoalMinutes = s.sleepGoalMinutes.coerceIn(300, 600),
            hrBpm = hr,
            spo2Pct = spo2,
            lastSyncLabel = s.cachedLastSyncTime,
            isDark = isDark
        )
    }

    private data class Palette(
        val bgCard: Int,
        val border: Int,
        val inkPrimary: Int,
        val inkSecondary: Int,
        val inkMuted: Int,
        val dotUnlit: Int,
        val liveDot: Int
    )

    private fun palette(isDark: Boolean): Palette = if (isDark) {
        Palette(
            bgCard = Color.parseColor("#141518"),
            border = Color.parseColor("#1EFFFFFF"),
            inkPrimary = Color.parseColor("#F4F4F5"),
            inkSecondary = Color.parseColor("#9A9AA0"),
            inkMuted = Color.parseColor("#6E6E76"),
            dotUnlit = Color.parseColor("#24FFFFFF"),
            liveDot = Color.parseColor("#34D399")
        )
    } else {
        Palette(
            bgCard = Color.parseColor("#F6F6F5"),
            border = Color.parseColor("#12000000"),
            inkPrimary = Color.parseColor("#1C1C1E"),
            inkSecondary = Color.parseColor("#7C7C82"),
            inkMuted = Color.parseColor("#9A9AA0"),
            dotUnlit = Color.parseColor("#1C1C1C1E"),
            liveDot = Color.parseColor("#10B981")
        )
    }

    private data class Fonts(
        val light: Typeface,
        val regular: Typeface,
        val medium: Typeface
    )

    private fun loadFonts(context: Context): Fonts {
        val light = runCatching { ResourcesCompat.getFont(context, R.font.jetbrains_mono_light) }.getOrNull() ?: Typeface.MONOSPACE
        val regular = runCatching { ResourcesCompat.getFont(context, R.font.jetbrains_mono_regular) }.getOrNull() ?: Typeface.MONOSPACE
        val medium = runCatching { ResourcesCompat.getFont(context, R.font.jetbrains_mono_medium) }.getOrNull() ?: Typeface.MONOSPACE
        return Fonts(light = light, regular = regular, medium = medium)
    }

    // Crisp monochrome dot-matrix glyphs inspired by the RAD Weather cloud/sun icons
    private val GLYPH_RING_HERO = arrayOf(
        "..#####..",
        ".##...##.",
        "##.....##",
        "##.....##",
        "##.....##",
        "##.....##",
        "##.....##",
        ".##...##.",
        "..#####.."
    )

    private val GLYPH_HEART_HERO = arrayOf(
        ".##...##.",
        "####.####",
        "#########",
        "#########",
        ".#######.",
        "..#####..",
        "...###...",
        "....#...."
    )

    private val GLYPH_HEART_SM = arrayOf(
        ".#...#.",
        "###.###",
        "#######",
        ".#####.",
        "..###..",
        "...#..."
    )

    private val GLYPH_MOON_SM = arrayOf(
        "..###..",
        ".###...",
        "###....",
        "###....",
        ".###...",
        "..####."
    )

    private val GLYPH_RING_SM = arrayOf(
        ".#####.",
        "##...##",
        "#.....#",
        "#.....#",
        "##...##",
        ".#####."
    )

    private val GLYPH_BOLT_SM = arrayOf(
        "...##..",
        "..##...",
        ".#####.",
        "...##..",
        "..##...",
        ".##...."
    )

    private val GLYPH_DROP_SM = arrayOf(
        "...#...",
        "..###..",
        ".#####.",
        "#######",
        "#######",
        ".#####."
    )

    private fun drawDotGlyph(
        canvas: Canvas,
        glyph: Array<String>,
        centerX: Float,
        centerY: Float,
        dotSize: Float,
        gap: Float,
        color: Int
    ) {
        val rows = glyph.size
        val cols = glyph.firstOrNull()?.length ?: return
        var minR = rows
        var maxR = -1
        var minC = cols
        var maxC = -1
        for (r in 0 until rows) {
            val rowStr = glyph[r]
            for (c in 0 until cols) {
                if (rowStr[c] == '#') {
                    if (r < minR) minR = r
                    if (r > maxR) maxR = r
                    if (c < minC) minC = c
                    if (c > maxC) maxC = c
                }
            }
        }
        if (maxR < minR || maxC < minC) return
        val usedRows = maxR - minR + 1
        val usedCols = maxC - minC + 1
        val step = dotSize + gap
        val totalW = usedCols * step - gap
        val totalH = usedRows * step - gap
        val startX = centerX - totalW / 2f
        val startY = centerY - totalH / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.FILL
        }
        val corner = dotSize * 0.22f
        for (r in minR..maxR) {
            val rowStr = glyph[r]
            for (c in minC..maxC) {
                if (rowStr[c] == '#') {
                    val x = startX + (c - minC) * step
                    val y = startY + (r - minR) * step
                    canvas.drawRoundRect(RectF(x, y, x + dotSize, y + dotSize), corner, corner, paint)
                }
            }
        }
    }

    private fun drawCardBackground(canvas: Canvas, w: Float, h: Float, dp: Float, p: Palette, radiusDp: Float = 26f) {
        val rect = RectF(0f, 0f, w, h)
        val r = radiusDp * dp
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.bgCard; style = Paint.Style.FILL }
        canvas.drawRoundRect(rect, r, r, fill)
    }

    private fun formatCompactSteps(steps: Int): String = when {
        steps >= 10_000 -> String.format("%.1fk", steps / 1000f)
        steps >= 1_000 -> String.format("%.1fk", steps / 1000f)
        else -> steps.toString()
    }

    private fun formatSleepShort(minutes: Int): String {
        if (minutes <= 0) return "—"
        val h = minutes / 60
        val m = minutes % 60
        return if (m == 0) "${h}h" else "${h}h${m.toString().padStart(2, '0')}"
    }

    /**
     * 4x2 Overview Widget — direct monochrome RAD Weather–inspired layout:
     * Top: Dot-matrix Ring hero icon + Light Recovery % + stacked HR / SpO2 | Right: Bandit / Battery
     * Bottom: 4 airy forecast-style columns (SLEEP · STRAIN · HEART · SPO2) with mini dot-matrix glyphs.
     */
    fun renderOverviewBitmap(context: Context, widthDp: Int, heightDp: Int, snap: WidgetSnapshot): Bitmap {
        val dp = context.resources.displayMetrics.density.coerceIn(2f, 4f)
        val w = (widthDp.coerceIn(200, 640) * dp).roundToInt()
        val h = (heightDp.coerceIn(115, 480) * dp).roundToInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val p = palette(snap.isDark)
        val fonts = loadFonts(context)

        drawCardBackground(canvas, w.toFloat(), h.toFloat(), dp, p, 26f)

        val padX = 20f * dp
        val topCenterY = h * 0.26f

        // Hero dot-matrix Ring glyph on top-left
        val heroDot = (2.7f * dp).coerceAtMost(h * 0.022f)
        val heroGap = heroDot * 0.34f
        val glyphW = 9 * (heroDot + heroGap)
        drawDotGlyph(canvas, GLYPH_RING_HERO, padX + glyphW / 2f, topCenterY, heroDot, heroGap, p.inkPrimary)

        // Hero Light Recovery figure (like "13°" in weather widget)
        val heroText = snap.recoveryPct?.let { "$it%" } ?: "—"
        val heroPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p.inkPrimary
            textSize = (31f * dp).coerceAtMost(h * 0.24f)
            typeface = fonts.light
        }
        val heroX = padX + glyphW + 12f * dp
        val heroBaseline = topCenterY - (heroPaint.descent() + heroPaint.ascent()) / 2f
        canvas.drawText(heroText, heroX, heroBaseline, heroPaint)

        // Compact stacked sub-readouts beside hero (like "^16° / v13°")
        val subX = heroX + heroPaint.measureText(heroText) + 10f * dp
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p.inkSecondary
            textSize = 10f * dp
            typeface = fonts.regular
        }
        val hrSub = snap.hrBpm?.let { "♥ $it" } ?: "♥ —"
        val stpSub = "▲ ${formatCompactSteps(snap.steps)}"
        val subMid = -(subPaint.descent() + subPaint.ascent()) / 2f
        canvas.drawText(hrSub, subX, topCenterY - 6.5f * dp + subMid, subPaint)
        canvas.drawText(stpSub, subX, topCenterY + 6.5f * dp + subMid, subPaint)

        // Right-aligned title & battery (like "Tootgarook / Overcast")
        val titleRightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p.inkPrimary
            textSize = 13f * dp
            typeface = fonts.regular
            textAlign = Paint.Align.RIGHT
        }
        val subRightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p.inkSecondary
            textSize = 11f * dp
            typeface = fonts.regular
            textAlign = Paint.Align.RIGHT
        }
        val titleMid = -(titleRightPaint.descent() + titleRightPaint.ascent()) / 2f
        val subRightMid = -(subRightPaint.descent() + subRightPaint.ascent()) / 2f
        canvas.drawText("Bandit", w - padX, topCenterY - 7f * dp + titleMid, titleRightPaint)
        val batText = snap.batteryPct?.let { "Ring $it%" } ?: if (snap.connected) "Connected" else "Offline"
        canvas.drawText(batText, w - padX, topCenterY + 8f * dp + subRightMid, subRightPaint)

        // Bottom 4 airy centered columns (exact rhythm of THU FRI SAT SUN)
        data class ColItem(val label: String, val glyph: Array<String>, val primary: String, val secondary: String)
        val sleepPct = ((snap.sleepMinutes * 100f) / snap.sleepGoalMinutes.coerceAtLeast(300)).roundToInt().coerceIn(0, 100)
        val cols = listOf(
            ColItem("SLEEP", GLYPH_MOON_SM, formatSleepShort(snap.sleepMinutes), "${sleepPct}%"),
            ColItem("STRAIN", GLYPH_BOLT_SM, "${snap.strainPct}%", formatCompactSteps(snap.steps)),
            ColItem("HEART", GLYPH_HEART_SM, snap.hrBpm?.toString() ?: "—", "bpm"),
            ColItem("SPO₂", GLYPH_DROP_SM, snap.spo2Pct?.let { "$it%" } ?: "—", "O₂")
        )

        val colW = (w - padX * 2f) / cols.size
        val labelY = h * 0.52f
        val iconY = h * 0.645f
        val priY = h * 0.79f
        val secY = h * 0.90f

        val colLblPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p.inkMuted
            textSize = 9.5f * dp
            typeface = fonts.regular
            textAlign = Paint.Align.CENTER
        }
        val colPriPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p.inkPrimary
            textSize = 12.5f * dp
            typeface = fonts.regular
            textAlign = Paint.Align.CENTER
        }
        val colSecPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p.inkSecondary
            textSize = 10.5f * dp
            typeface = fonts.regular
            textAlign = Paint.Align.CENTER
        }

        val smDot = 1.95f * dp
        val smGap = 0.75f * dp
        cols.forEachIndexed { idx, item ->
            val cx = padX + colW * (idx + 0.5f)
            canvas.drawText(item.label, cx, labelY, colLblPaint)
            drawDotGlyph(canvas, item.glyph, cx, iconY, smDot, smGap, p.inkPrimary)
            canvas.drawText(item.primary, cx, priY, colPriPaint)
            canvas.drawText(item.secondary, cx, secY, colSecPaint)
        }

        return bmp
    }

    /**
     * 2x2 Vitals Widget — weather-inspired monochrome JetBrains Mono card:
     * Top: Dot-matrix Heart + large Light BPM on left | Right-aligned Bandit / 98%
     * Bottom: 3 airy centered columns (SLEEP · REC · STEPS) with mini dot-matrix glyphs & stacked values.
     */
    fun renderVitalsBitmap(context: Context, widthDp: Int, heightDp: Int, snap: WidgetSnapshot): Bitmap {
        val dp = context.resources.displayMetrics.density.coerceIn(2f, 4f)
        val w = (widthDp.coerceIn(130, 520) * dp).roundToInt()
        val h = (heightDp.coerceIn(130, 520) * dp).roundToInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val p = palette(snap.isDark)
        val fonts = loadFonts(context)

        drawCardBackground(canvas, w.toFloat(), h.toFloat(), dp, p, 26f)

        val padX = 14f * dp
        val topY = h * 0.24f

        // Top-left: Dot-matrix Heart + large Light HR figure
        val heroDot = (2.15f * dp).coerceAtMost(w * 0.014f)
        val heroGap = heroDot * 0.34f
        val glyphW = 9 * (heroDot + heroGap)
        drawDotGlyph(canvas, GLYPH_HEART_HERO, padX + glyphW / 2f, topY, heroDot, heroGap, p.inkPrimary)

        val hrText = snap.hrBpm?.toString() ?: "—"
        val heroPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p.inkPrimary
            textSize = (28f * dp).coerceAtMost(w * 0.175f)
            typeface = fonts.light
        }
        val heroX = padX + glyphW + 8f * dp
        val heroBaseline = topY - (heroPaint.descent() + heroPaint.ascent()) / 2f
        canvas.drawText(hrText, heroX, heroBaseline, heroPaint)

        // Top-right: clean right-aligned Bandit + battery (like Tootgarook / Overcast)
        val titleRightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p.inkPrimary
            textSize = 11.5f * dp
            typeface = fonts.regular
            textAlign = Paint.Align.RIGHT
        }
        val subRightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p.inkSecondary
            textSize = 10f * dp
            typeface = fonts.regular
            textAlign = Paint.Align.RIGHT
        }
        val titleMid = -(titleRightPaint.descent() + titleRightPaint.ascent()) / 2f
        val subMid = -(subRightPaint.descent() + subRightPaint.ascent()) / 2f
        val batCenterY = topY + 7.5f * dp
        canvas.drawText("Bandit", w - padX, topY - 6.5f * dp + titleMid, titleRightPaint)
        val batText = snap.batteryPct?.let { "$it%" } ?: "—"
        canvas.drawText(batText, w - padX, batCenterY + subMid, subRightPaint)
        if (snap.connected) {
            val dotP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.liveDot }
            canvas.drawCircle(w - padX - subRightPaint.measureText(batText) - 5.5f * dp, batCenterY, 2.3f * dp, dotP)
        }

        // Bottom 3 airy centered columns (SLEEP · REC · STEPS)
        data class ColItem(val label: String, val glyph: Array<String>, val primary: String, val secondary: String)
        val cols = listOf(
            ColItem("SLP", GLYPH_MOON_SM, formatSleepShort(snap.sleepMinutes), snap.spo2Pct?.let { "${it}% O₂" } ?: "—"),
            ColItem("REC", GLYPH_RING_SM, snap.recoveryPct?.let { "$it%" } ?: "—", "ready"),
            ColItem("STP", GLYPH_BOLT_SM, formatCompactSteps(snap.steps), "${snap.strainPct}%")
        )

        val colW = (w - padX * 2f) / cols.size
        val labelY = h * 0.51f
        val iconY = h * 0.64f
        val priY = h * 0.785f
        val secY = h * 0.895f

        val colLblPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p.inkMuted
            textSize = 9f * dp
            typeface = fonts.regular
            textAlign = Paint.Align.CENTER
        }
        val colPriPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p.inkPrimary
            textSize = 11.5f * dp
            typeface = fonts.regular
            textAlign = Paint.Align.CENTER
        }
        val colSecPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p.inkSecondary
            textSize = 9.5f * dp
            typeface = fonts.regular
            textAlign = Paint.Align.CENTER
        }

        val smDot = 1.8f * dp
        val smGap = 0.68f * dp
        cols.forEachIndexed { idx, item ->
            val cx = padX + colW * (idx + 0.5f)
            canvas.drawText(item.label, cx, labelY, colLblPaint)
            drawDotGlyph(canvas, item.glyph, cx, iconY, smDot, smGap, p.inkPrimary)
            canvas.drawText(item.primary, cx, priY, colPriPaint)
            canvas.drawText(item.secondary, cx, secY, colSecPaint)
        }

        return bmp
    }

    /** 4x1 Slim Monochrome Strip Widget: Dot-matrix Ring + Light Recovery % + compact vitals + subtle dot step bar */
    fun renderStripBitmap(context: Context, widthDp: Int, heightDp: Int, snap: WidgetSnapshot): Bitmap {
        val dp = context.resources.displayMetrics.density.coerceIn(2f, 4f)
        val w = (widthDp.coerceIn(200, 640) * dp).roundToInt()
        val h = (heightDp.coerceIn(52, 200) * dp).roundToInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val p = palette(snap.isDark)
        val fonts = loadFonts(context)

        drawCardBackground(canvas, w.toFloat(), h.toFloat(), dp, p, 22f)

        val padX = 16f * dp
        val rowY = h * 0.44f

        val smDot = 1.8f * dp
        val smGap = 0.65f * dp
        drawDotGlyph(canvas, GLYPH_RING_SM, padX + 8f * dp, rowY - 1f * dp, smDot, smGap, p.inkPrimary)

        val heroPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p.inkPrimary
            textSize = 18f * dp
            typeface = fonts.light
        }
        val recStr = snap.recoveryPct?.let { "$it%" } ?: "—"
        val heroBaseline = rowY - (heroPaint.descent() + heroPaint.ascent()) / 2f
        canvas.drawText(recStr, padX + 22f * dp, heroBaseline, heroPaint)

        val rightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p.inkSecondary
            textSize = 10f * dp
            typeface = fonts.regular
            textAlign = Paint.Align.RIGHT
        }
        val hrStr = snap.hrBpm?.let { "${it}bpm" } ?: "—"
        val slpStr = formatSleepShort(snap.sleepMinutes)
        val stpStr = formatCompactSteps(snap.steps)
        val batStr = snap.batteryPct?.let { "$it%" } ?: "—"
        val rightBaseline = rowY - (rightPaint.descent() + rightPaint.ascent()) / 2f
        canvas.drawText("HR $hrStr · SLP $slpStr · STP $stpStr · $batStr", w - padX, rightBaseline, rightPaint)

        // Subtle monochrome dot-matrix step progress strip at bottom
        val barTop = h * 0.72f
        val barW = w - padX * 2f
        val cols = (barW / (7f * dp)).roundToInt().coerceIn(20, 56)
        val gapX = 2.6f * dp
        val cellW = ((barW - gapX * (cols - 1)) / cols).coerceAtLeast(1.5f)
        val cellH = (4.2f * dp).coerceAtMost(h * 0.12f)
        val litCols = (cols * (snap.steps / 8000f).coerceIn(0f, 1f)).roundToInt().coerceIn(0, cols)
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        for (c in 0 until cols) {
            barPaint.color = if (c < litCols) p.inkPrimary else p.dotUnlit
            val x = padX + c * (cellW + gapX)
            canvas.drawRoundRect(RectF(x, barTop, x + cellW, barTop + cellH), 1f * dp, 1f * dp, barPaint)
        }

        return bmp
    }
}
