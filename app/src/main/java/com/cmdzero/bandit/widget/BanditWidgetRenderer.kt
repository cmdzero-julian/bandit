package com.cmdzero.bandit.widget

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
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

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
        val overnight = JRingProtocol.overnightSleepBlocksForDate(blocks)
        val sleepMin = overnight.size * 15

        val hr = live?.heartRateBpm ?: s.cachedHr
        val rhr = live?.restingHeartRateBpm ?: s.cachedRhr
        val spo2 = live?.spo2Percent ?: s.cachedSpo2
        val battery = (live?.batteryPercent ?: s.cachedBattery)?.takeIf { it in 1..100 }
        val connected = live?.connectionState == ConnectionState.CONNECTED

        // Lightweight recovery estimate matching in-app logic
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
        val bgInner: Int,
        val border: Int,
        val textPrimary: Int,
        val textSecondary: Int,
        val textTertiary: Int,
        val unlitDot: Int,
        val accentVitals: Int,
        val accentActivity: Int,
        val accentSleep: Int,
        val accentGoogle: Int
    )

    private fun palette(isDark: Boolean): Palette = if (isDark) {
        Palette(
            bgCard = Color.parseColor("#12151B"),
            bgInner = Color.parseColor("#0E1117"),
            border = Color.parseColor("#30FFFFFF"),
            textPrimary = Color.parseColor("#F3F6FA"),
            textSecondary = Color.parseColor("#8C96A6"),
            textTertiary = Color.parseColor("#636D7E"),
            unlitDot = Color.parseColor("#26FFFFFF"),
            accentVitals = Color.parseColor("#34D399"),
            accentActivity = Color.parseColor("#F59E0B"),
            accentSleep = Color.parseColor("#7B88FF"),
            accentGoogle = Color.parseColor("#38BDF8")
        )
    } else {
        Palette(
            bgCard = Color.parseColor("#FCFCF9"),
            bgInner = Color.parseColor("#F3F1EA"),
            border = Color.parseColor("#2414181F"),
            textPrimary = Color.parseColor("#14181F"),
            textSecondary = Color.parseColor("#566070"),
            textTertiary = Color.parseColor("#848D9C"),
            unlitDot = Color.parseColor("#1E14181F"),
            accentVitals = Color.parseColor("#10B981"),
            accentActivity = Color.parseColor("#D97706"),
            accentSleep = Color.parseColor("#4F46E5"),
            accentGoogle = Color.parseColor("#0284C7")
        )
    }

    private fun monoFont(context: Context, bold: Boolean = false): Typeface {
        val base = runCatching { ResourcesCompat.getFont(context, R.font.geist_mono_variable) }.getOrNull()
            ?: Typeface.MONOSPACE
        return if (bold) Typeface.create(base, Typeface.BOLD) else base
    }

    private fun drawCardBackground(canvas: Canvas, w: Float, h: Float, dp: Float, p: Palette, radiusDp: Float = 22f) {
        val pad = 1.5f * dp
        val rect = RectF(pad, pad, w - pad, h - pad)
        val r = radiusDp * dp
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.bgCard; style = Paint.Style.FILL }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.border; style = Paint.Style.STROKE; strokeWidth = 1.1f * dp }
        canvas.drawRoundRect(rect, r, r, fill)
        canvas.drawRoundRect(rect, r, r, stroke)
    }

    private fun drawDotRing(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        progress: Float,
        litColor: Int,
        labelTop: String,
        valueText: String,
        dp: Float,
        p: Palette,
        mono: Typeface,
        monoBold: Typeface
    ) {
        val topPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p.textSecondary
            textSize = 9.5f * dp
            typeface = mono
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(labelTop, cx, cy - radius - 7f * dp, topPaint)

        // Inner circle background + hairline ring
        val innerFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.bgInner; style = Paint.Style.FILL }
        val innerStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.border; style = Paint.Style.STROKE; strokeWidth = 0.8f * dp }
        canvas.drawCircle(cx, cy, radius, innerFill)
        canvas.drawCircle(cx, cy, radius, innerStroke)

        // 28 LED dots around ring
        val dotCount = 28
        val litCount = (dotCount * progress.coerceIn(0f, 1f)).roundToInt().coerceIn(0, dotCount)
        val dotRingR = radius - 5.2f * dp
        val dotR = 1.85f * dp
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        for (i in 0 until dotCount) {
            val angle = (-90.0 + (360.0 / dotCount) * i) * (PI / 180.0)
            val dx = cx + (dotRingR * cos(angle)).toFloat()
            val dy = cy + (dotRingR * sin(angle)).toFloat()
            dotPaint.color = if (i < litCount) litColor else p.unlitDot
            canvas.drawCircle(dx, dy, dotR, dotPaint)
        }

        // Center value text
        val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p.textPrimary
            textSize = (if (valueText.length > 4) 12.5f else 15.5f) * dp
            typeface = monoBold
            textAlign = Paint.Align.CENTER
        }
        val textY = cy - (valPaint.descent() + valPaint.ascent()) / 2f
        canvas.drawText(valueText, cx, textY, valPaint)
    }

    private fun drawDotBar(
        canvas: Canvas,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        progress: Float,
        litColor: Int,
        cols: Int,
        rows: Int,
        dp: Float,
        p: Palette
    ) {
        val gapX = 2.4f * dp
        val gapY = 2.0f * dp
        val cellW = ((width - gapX * (cols - 1)) / cols).coerceAtLeast(1.5f)
        val cellH = ((height - gapY * (rows - 1)) / rows).coerceAtLeast(1.5f)
        val litCols = (cols * progress.coerceIn(0f, 1f)).roundToInt().coerceIn(0, cols)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val corner = 1.2f * dp
        for (col in 0 until cols) {
            paint.color = if (col < litCols) litColor else p.unlitDot
            val x = left + col * (cellW + gapX)
            for (row in 0 until rows) {
                val y = top + row * (cellH + gapY)
                canvas.drawRoundRect(RectF(x, y, x + cellW, y + cellH), corner, corner, paint)
            }
        }
    }

    /** 4x2 Overview Widget: 3 Dot-Matrix LED Rings (Strain · Recovery · Sleep) + Vitals Footer */
    fun renderOverviewBitmap(context: Context, widthDp: Int, heightDp: Int, snap: WidgetSnapshot): Bitmap {
        val dp = context.resources.displayMetrics.density.coerceIn(2f, 4f)
        val w = (widthDp.coerceIn(180, 640) * dp).roundToInt()
        val h = (heightDp.coerceIn(110, 480) * dp).roundToInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val p = palette(snap.isDark)
        val mono = monoFont(context, false)
        val monoBold = monoFont(context, true)

        drawCardBackground(canvas, w.toFloat(), h.toFloat(), dp, p, 22f)

        val padX = 16f * dp
        val headerY = 22f * dp

        val hdrLeft = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.textTertiary; textSize = 10f * dp; typeface = monoBold }
        canvas.drawText("01 // BANDIT", padX, headerY, hdrLeft)

        val batStr = snap.batteryPct?.let { "$it%" } ?: "—"
        val rightText = "${snap.ringName.uppercase().take(10)} · $batStr"
        val hdrRight = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.textSecondary; textSize = 9.5f * dp; typeface = mono; textAlign = Paint.Align.RIGHT }
        canvas.drawText(rightText, w - padX, headerY, hdrRight)

        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (snap.connected) p.accentVitals else p.textTertiary }
        val textW = hdrRight.measureText(rightText)
        canvas.drawCircle(w - padX - textW - 7f * dp, headerY - 3.2f * dp, 3.2f * dp, dotPaint)

        // 3 Dot-Matrix LED Rings across middle
        val ringAreaTop = 34f * dp
        val ringAreaBottom = h - 32f * dp
        val cy = (ringAreaTop + ringAreaBottom) / 2f + 4f * dp
        val maxRByH = (ringAreaBottom - ringAreaTop - 16f * dp) / 2f
        val maxRByW = (w - padX * 2f) / 6.8f
        val ringR = minOf(maxRByH, maxRByW).coerceIn(22f * dp, 44f * dp)

        val colW = (w - padX * 2f) / 3f
        val sleepVal = if (snap.sleepMinutes > 0) "${snap.sleepMinutes / 60}h${snap.sleepMinutes % 60}m" else "—"
        val sleepProg = (snap.sleepMinutes.toFloat() / snap.sleepGoalMinutes).coerceIn(0f, 1f)

        drawDotRing(canvas, padX + colW * 0.5f, cy, ringR, snap.strainPct / 100f, p.accentActivity, "STRAIN", "${snap.strainPct}%", dp, p, mono, monoBold)
        drawDotRing(canvas, padX + colW * 1.5f, cy, ringR, (snap.recoveryPct ?: 0) / 100f, p.accentVitals, "RECOVERY", snap.recoveryPct?.let { "$it%" } ?: "—", dp, p, mono, monoBold)
        drawDotRing(canvas, padX + colW * 2.5f, cy, ringR, sleepProg, p.accentSleep, "SLEEP", sleepVal, dp, p, mono, monoBold)

        // Footer divider + vitals strip
        val divY = h - 28f * dp
        val divPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.border; strokeWidth = 0.8f * dp }
        canvas.drawLine(padX, divY, w - padX, divY, divPaint)

        val footPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.textSecondary; textSize = 9.5f * dp; typeface = mono }
        val stepsStr = String.format("%,d", snap.steps)
        val hrStr = snap.hrBpm?.let { "$it BPM" } ?: "— BPM"
        val spo2Str = snap.spo2Pct?.let { "$it%" } ?: "—"
        canvas.drawText("STEPS $stepsStr  ·  HR $hrStr  ·  SPO₂ $spo2Str", padX, h - 11f * dp, footPaint)

        return bmp
    }

    /** 2x2 Vitals & Battery Widget: Compact square terminal tile with 2x2 grid + dot-matrix step bar */
    fun renderVitalsBitmap(context: Context, widthDp: Int, heightDp: Int, snap: WidgetSnapshot): Bitmap {
        val dp = context.resources.displayMetrics.density.coerceIn(2f, 4f)
        val w = (widthDp.coerceIn(110, 520) * dp).roundToInt()
        val h = (heightDp.coerceIn(110, 520) * dp).roundToInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val p = palette(snap.isDark)
        val mono = monoFont(context, false)
        val monoBold = monoFont(context, true)

        drawCardBackground(canvas, w.toFloat(), h.toFloat(), dp, p, 22f)

        val pad = 14f * dp
        val hdrPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.textTertiary; textSize = 9.5f * dp; typeface = monoBold }
        canvas.drawText("BANDIT", pad, 22f * dp, hdrPaint)

        val batStr = snap.batteryPct?.let { "$it%" } ?: "—"
        val batPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.textSecondary; textSize = 9.5f * dp; typeface = mono; textAlign = Paint.Align.RIGHT }
        canvas.drawText(batStr, w - pad, 22f * dp, batPaint)
        val dotP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (snap.connected) p.accentVitals else p.textTertiary }
        canvas.drawCircle(w - pad - batPaint.measureText(batStr) - 6f * dp, 18.8f * dp, 3f * dp, dotP)

        val divPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.border; strokeWidth = 0.8f * dp }
        canvas.drawLine(pad, 30f * dp, w - pad, 30f * dp, divPaint)

        // 2x2 metrics grid
        val lblPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.textSecondary; textSize = 8.5f * dp; typeface = mono }
        val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.textPrimary; textSize = 16.5f * dp; typeface = monoBold }
        val midX = w / 2f + 2f * dp
        val gridTop = 36f * dp
        val gridBottom = h - 34f * dp
        val rowH = ((gridBottom - gridTop) / 2f).coerceAtLeast(36f * dp)
        val row1Y = gridTop + rowH * 0.28f
        val row2Y = gridTop + rowH * 1.28f

        fun drawCell(x: Float, y: Float, label: String, value: String, dotCol: Int) {
            dotP.color = dotCol
            canvas.drawCircle(x + 3f * dp, y - 3f * dp, 2.8f * dp, dotP)
            canvas.drawText(label, x + 9f * dp, y, lblPaint)
            canvas.drawText(value, x, y + 19f * dp, valPaint)
        }

        drawCell(pad, row1Y, "HR", snap.hrBpm?.toString() ?: "—", p.accentVitals)
        drawCell(midX, row1Y, "SPO₂", snap.spo2Pct?.let { "$it%" } ?: "—", p.accentGoogle)
        drawCell(pad, row2Y, "SLEEP", if (snap.sleepMinutes > 0) "${snap.sleepMinutes / 60}h${snap.sleepMinutes % 60}m" else "—", p.accentSleep)
        drawCell(midX, row2Y, "REC", snap.recoveryPct?.let { "$it%" } ?: "—", p.accentActivity)

        // Bottom dot-matrix step progress bar
        val barLabelY = h - 24f * dp
        canvas.drawText("STEPS ${String.format("%,d", snap.steps)}", pad, barLabelY, lblPaint)
        drawDotBar(
            canvas = canvas,
            left = pad,
            top = h - 18f * dp,
            width = w - pad * 2f,
            height = 7f * dp,
            progress = (snap.steps / 8000f).coerceIn(0f, 1f),
            litColor = p.accentActivity,
            cols = ((w - pad * 2f) / (7.5f * dp)).roundToInt().coerceIn(14, 36),
            rows = 1,
            dp = dp,
            p = p
        )

        return bmp
    }

    /** 4x1 Slim Terminal Strip Widget: Steps dot-matrix bar + HR + Sleep + Battery */
    fun renderStripBitmap(context: Context, widthDp: Int, heightDp: Int, snap: WidgetSnapshot): Bitmap {
        val dp = context.resources.displayMetrics.density.coerceIn(2f, 4f)
        val w = (widthDp.coerceIn(180, 640) * dp).roundToInt()
        val h = (heightDp.coerceIn(48, 200) * dp).roundToInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val p = palette(snap.isDark)
        val mono = monoFont(context, false)
        val monoBold = monoFont(context, true)

        drawCardBackground(canvas, w.toFloat(), h.toFloat(), dp, p, 18f)

        val padX = 14f * dp
        val topY = h * 0.42f

        val dotP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (snap.connected) p.accentVitals else p.textTertiary }
        canvas.drawCircle(padX + 3.5f * dp, topY - 3.5f * dp, 3.2f * dp, dotP)

        val leftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.textPrimary; textSize = 11f * dp; typeface = monoBold }
        val stepsStr = String.format("%,d", snap.steps)
        canvas.drawText("BANDIT  ·  $stepsStr STEPS", padX + 11f * dp, topY, leftPaint)

        val hrStr = snap.hrBpm?.let { "${it}bpm" } ?: "—"
        val slpStr = if (snap.sleepMinutes > 0) "${snap.sleepMinutes / 60}h${snap.sleepMinutes % 60}m" else "—"
        val batStr = snap.batteryPct?.let { "$it%" } ?: "—"
        val rightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.textSecondary; textSize = 10f * dp; typeface = mono; textAlign = Paint.Align.RIGHT }
        canvas.drawText("HR $hrStr · SLP $slpStr · $batStr", w - padX, topY, rightPaint)

        drawDotBar(
            canvas = canvas,
            left = padX,
            top = h * 0.60f,
            width = w - padX * 2f,
            height = 10f * dp,
            progress = (snap.steps / 8000f).coerceIn(0f, 1f),
            litColor = p.accentVitals,
            cols = ((w - padX * 2f) / (7.5f * dp)).roundToInt().coerceIn(20, 56),
            rows = 2,
            dp = dp,
            p = p
        )

        return bmp
    }
}
