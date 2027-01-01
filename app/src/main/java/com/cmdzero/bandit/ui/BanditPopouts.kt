package com.cmdzero.bandit.ui

import java.time.Instant
import android.app.TimePickerDialog
import androidx.compose.ui.platform.LocalContext
import com.cmdzero.bandit.health.BanditSleepEngine
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cmdzero.bandit.ble.JRingProtocol
import com.cmdzero.bandit.ble.RingLiveData
import com.cmdzero.bandit.ble.SleepStageSample
import com.cmdzero.bandit.data.BanditSettings
import com.cmdzero.bandit.data.DailyTrendPoint
import com.cmdzero.bandit.health.ActivityCadenceAnalytics
import com.cmdzero.bandit.health.CalorieCalculator
import com.cmdzero.bandit.health.ExternalWorkoutSession
import com.cmdzero.bandit.health.FullHealthAnalytics
import com.cmdzero.bandit.health.SleepDepthAnalytics
import com.cmdzero.bandit.ui.theme.GeistMono
import com.cmdzero.bandit.ui.theme.GeistSans
import com.cmdzero.bandit.ui.theme.LocalBanditColors
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

enum class TodayPopout { NONE, COMPARE, SLEEP, HEART_RATE, ACTIVITY, SPO2 }

@Composable
fun DaySwitcherBar(
    selectedDate: LocalDate,
    todayDate: LocalDate,
    isPullingRing: Boolean,
    onPrevDay: () -> Unit,
    onNextDay: () -> Unit,
    onJumpToday: () -> Unit,
    onOpenCompare: () -> Unit,
    onPullRing: () -> Unit
) {
    val c = LocalBanditColors.current
    val isToday = selectedDate == todayDate
    val fmt = remember { DateTimeFormatter.ofPattern("d MMM") }
    val dateLabel = if (isToday) {
        "TODAY // ${selectedDate.format(fmt).uppercase()}"
    } else {
        selectedDate.format(DateTimeFormatter.ofPattern("EEE // d MMM")).uppercase()
    }

    val spinAngle = if (isPullingRing) {
        val transition = rememberInfiniteTransition(label = "dayPullSpin")
        val a by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 850, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "spin"
        )
        a
    } else 0f

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Date stepper pill (terminal hairline frame)
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(c.bgCard)
                .border(1.dp, c.borderSubtle, RoundedCornerShape(16.dp))
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(c.bgPill)
                    .clickable(onClick = onPrevDay),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous day", tint = c.textPrimary, modifier = Modifier.size(18.dp))
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = !isToday, onClick = onJumpToday)
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = dateLabel,
                    fontFamily = GeistMono,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    letterSpacing = 0.5.sp,
                    color = c.textPrimary
                )
                if (!isToday) {
                    Text(
                        text = "TAP FOR TODAY",
                        fontFamily = GeistMono,
                        fontSize = 9.sp,
                        letterSpacing = 0.5.sp,
                        color = c.accentGoogle
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(c.bgPill)
                    .alpha(if (isToday) 0.35f else 1f)
                    .clickable(enabled = !isToday, onClick = onNextDay),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.ChevronRight, contentDescription = "Next day", tint = c.textPrimary, modifier = Modifier.size(18.dp))
            }
        }

        // Compare popout button
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(c.bgCard)
                .border(1.dp, c.borderSubtle, RoundedCornerShape(16.dp))
                .clickable(onClick = onOpenCompare)
                .padding(horizontal = 12.dp, vertical = 11.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(Icons.Rounded.CompareArrows, contentDescription = "Compare days", tint = c.accentGoogle, modifier = Modifier.size(15.dp))
                Text("DIFF", fontFamily = GeistMono, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, letterSpacing = 0.5.sp, color = c.textPrimary)
            }
        }

        // Quick Pull Ring button
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(if (isPullingRing) c.accentVitals.copy(alpha = 0.18f) else c.bgCard)
                .border(1.dp, if (isPullingRing) c.accentVitals else c.borderSubtle, RoundedCornerShape(16.dp))
                .clickable(enabled = !isPullingRing, onClick = onPullRing),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = "Refresh from ring (~6s)",
                tint = if (isPullingRing) c.accentVitals else c.textPrimary,
                modifier = Modifier
                    .size(18.dp)
                    .graphicsLayer { rotationZ = spinAngle }
            )
        }
    }
}

/**
 * 100% opaque terminal-framed detail sheet with smooth slide-up entrance animation,
 * fixed header, scrollable body, and generous bottom clearance so content is never clipped.
 */
@Composable
fun BanditBottomSheetPopout(
    title: String,
    subtitle: String,
    heroTint: Color? = null,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit
) {
    val c = LocalBanditColors.current
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }

    val animProgress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "sheetSlideIn"
    )

    val topTintBrush = if (heroTint != null) {
        Brush.verticalGradient(
            0.0f to heroTint.copy(alpha = if (c.isDark) 0.16f else 0.11f),
            0.28f to Color.Transparent,
            1.0f to Color.Transparent
        )
    } else null

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.62f * animProgress))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .statusBarsPadding(),
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.90f)
                    .graphicsLayer {
                        translationY = (1f - animProgress) * 90f
                        alpha = animProgress.coerceIn(0.2f, 1f)
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                color = c.bgCard, // 100% opaque base — zero bleed-through
                border = BorderStroke(1.dp, c.borderSubtle),
                shadowElevation = 0.dp
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(c.bgCard)
                        .then(if (topTintBrush != null) Modifier.background(topTintBrush) else Modifier)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding()
                    ) {
                        // Fixed Header
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .width(38.dp)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(c.textTertiary.copy(alpha = 0.45f))
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = title.uppercase(),
                                        fontFamily = GeistMono,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 17.sp,
                                        letterSpacing = 0.5.sp,
                                        color = c.textPrimary
                                    )
                                    Text(
                                        text = subtitle,
                                        fontFamily = GeistSans,
                                        fontSize = 12.sp,
                                        color = c.textSecondary
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(c.bgPill)
                                        .border(1.dp, c.borderSubtle, CircleShape)
                                        .clickable(onClick = onDismiss),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = c.textPrimary, modifier = Modifier.size(16.dp))
                                }
                            }
                        }

                        HorizontalDivider(color = c.borderSubtle)

                        // Scrollable Body with generous bottom padding
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 20.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            content()
                            Spacer(Modifier.height(28.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricExplainerCard(
    title: String = "ABOUT THIS METRIC",
    items: List<Pair<String, String>>
) {
    val c = LocalBanditColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(c.bgPill)
            .border(1.dp, c.borderSubtle, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            fontFamily = GeistMono,
            fontWeight = FontWeight.SemiBold,
            fontSize = 10.sp,
            letterSpacing = 0.8.sp,
            color = c.textTertiary
        )
        items.forEachIndexed { idx, (label, desc) ->
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = label,
                    fontFamily = GeistMono,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    color = c.textPrimary
                )
                Text(
                    text = desc,
                    fontFamily = GeistSans,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    color = c.textSecondary
                )
            }
            if (idx < items.lastIndex) {
                HorizontalDivider(color = c.borderSubtle.copy(alpha = 0.6f))
            }
        }
    }
}

@Composable
fun DayComparePopout(
    selectedLabel: String,
    selectedPoint: DailyTrendPoint,
    previousPoint: DailyTrendPoint?,
    avg7dPoint: DailyTrendPoint?,
    onDismiss: () -> Unit
) {
    val c = LocalBanditColors.current
    var mode by remember { mutableStateOf("prev") }
    val baseline = if (mode == "prev") previousPoint else avg7dPoint
    val baselineLabel = if (mode == "prev") {
        previousPoint?.dateIso ?: "Previous Day"
    } else {
        "7-Day Avg"
    }

    BanditBottomSheetPopout(
        title = "Compare Days",
        subtitle = "$selectedLabel vs. $baselineLabel",
        onDismiss = onDismiss
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(c.bgPill)
                .border(1.dp, c.borderSubtle, RoundedCornerShape(14.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("prev" to "PREVIOUS DAY", "avg" to "7-DAY AVG").forEach { (key, label) ->
                val active = mode == key
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) c.textPrimary else Color.Transparent)
                        .clickable { mode = key }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontFamily = GeistMono,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        letterSpacing = 0.4.sp,
                        color = if (active) c.bgCanvas else c.textSecondary
                    )
                }
            }
        }

        if (baseline == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.bgPill)
                    .border(1.dp, c.borderSubtle, RoundedCornerShape(16.dp))
                    .padding(16.dp)
            ) {
                Text(
                    text = "No saved history for that baseline yet. Once Bandit logs another day, side-by-side deltas will appear here.",
                    fontFamily = GeistSans,
                    fontSize = 12.sp,
                    color = c.textSecondary
                )
            }
        } else {
            CompareMetricRow("Steps", selectedPoint.steps, baseline.steps, { String.format("%,d", it) }, true, c.accentActivity)
            CompareMetricRow("Sleep", selectedPoint.sleepMinutes, baseline.sleepMinutes, { if (it > 0) "${it / 60}h ${it % 60}m" else "—" }, true, c.accentSleep)
            CompareMetricRow("Active Burn", selectedPoint.calories, baseline.calories, { "$it kcal" }, true, c.accentActivity)
            CompareMetricRow("Resting HR", selectedPoint.rhrBpm, baseline.rhrBpm, { if (it > 0) "$it bpm" else "—" }, false, c.accentVitals)
            CompareMetricRow("Recovery", selectedPoint.readinessScore, baseline.readinessScore, { if (it > 0) "$it%" else "—" }, true, c.accentGoogle)
        }
    }
}

@Composable
private fun CompareMetricRow(
    label: String,
    currentVal: Int,
    baseVal: Int,
    format: (Int) -> String,
    higherIsBetter: Boolean,
    accent: Color
) {
    val c = LocalBanditColors.current
    val diff = currentVal - baseVal
    val maxRef = maxOf(currentVal, baseVal, 1).toFloat()
    val curFrac = (currentVal / maxRef).coerceIn(0.05f, 1f)
    val baseFrac = (baseVal / maxRef).coerceIn(0.05f, 1f)
    val isGood = if (higherIsBetter) diff >= 0 else diff <= 0
    val deltaColor = when {
        currentVal == 0 || baseVal == 0 || diff == 0 -> c.textTertiary
        isGood -> c.accentVitals
        else -> c.accentActivity
    }
    val deltaText = when {
        currentVal == 0 || baseVal == 0 -> "—"
        diff > 0 -> "+$diff"
        else -> "$diff"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(c.bgPill)
            .border(1.dp, c.borderSubtle, RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(label.uppercase(), fontFamily = GeistMono, fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 0.5.sp, color = c.textPrimary)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(format(currentVal), fontFamily = GeistMono, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = c.textPrimary)
                Text(deltaText, fontFamily = GeistMono, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, color = deltaColor)
            }
        }
        DotMatrixBar(progress = curFrac, color = accent, columns = 24, rows = 1, height = 7.dp)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(c.bgCard)) {
                Box(Modifier.fillMaxWidth(baseFrac).fillMaxHeight().clip(CircleShape).background(c.textTertiary.copy(alpha = 0.5f)))
            }
            Text("vs ${format(baseVal)}", fontFamily = GeistMono, fontSize = 10.sp, color = c.textTertiary)
        }
    }
}

private data class SleepSegmentRow(
    val startLabel: String,
    val endLabel: String,
    val stage: SleepStageSample,
    val minutes: Int
)

@Composable
fun SleepDetailPopout(
    live: RingLiveData,
    selectedPoint: DailyTrendPoint,
    isToday: Boolean,
    sleepGoalMinutes: Int,
    sleepDepth: SleepDepthAnalytics? = null,
    confirmedWindow: Pair<Long, Long>? = null,
    onConfirmSleepWindow: ((Long, Long) -> Unit)? = null,
    onResetSleepWindow: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val c = LocalBanditColors.current
    val context = LocalContext.current
    val zone = remember { ZoneId.systemDefault() }
    val todayDate = remember { LocalDate.now(zone) }
    val overnightBlocks = remember(live.sleepBlocks, live.stepBlocks, live.storedHrTimed, confirmedWindow) {
        BanditSleepEngine.resolveOvernightSleep(
            live.sleepBlocks, live.stepBlocks, live.storedHrTimed, todayDate, zone, confirmedWindow
        )
    }
    val estBounds = remember(overnightBlocks, confirmedWindow) {
        confirmedWindow ?: BanditSleepEngine.estimatedWindowBounds(overnightBlocks, zone)
    }
    val defaultBedSec = remember(estBounds, todayDate) {
        estBounds?.first ?: todayDate.minusDays(1).atTime(23, 30).atZone(zone).toEpochSecond()
    }
    val defaultWakeSec = remember(estBounds, todayDate) {
        estBounds?.second ?: todayDate.atTime(7, 30).atZone(zone).toEpochSecond()
    }
    var draftBedSec by remember(confirmedWindow, estBounds) { mutableStateOf(defaultBedSec) }
    var draftWakeSec by remember(confirmedWindow, estBounds) { mutableStateOf(defaultWakeSec) }
    val totalMin = if (isToday) BanditSleepEngine.asleepMinutes(overnightBlocks) else selectedPoint.sleepMinutes
    val awakeMin = if (isToday) BanditSleepEngine.awakeMinutes(overnightBlocks) else 0
    val deepMin = if (isToday) overnightBlocks.sumOf { b -> b.samples.count { it == SleepStageSample.DEEP } } else selectedPoint.deepMinutes
    val remMin = if (isToday) overnightBlocks.sumOf { b -> b.samples.count { it == SleepStageSample.REM } } else selectedPoint.remMinutes
    val lightMin = (totalMin - deepMin - remMin).coerceAtLeast(0)
    val goalPct = if (sleepGoalMinutes > 0) ((totalMin * 100f) / sleepGoalMinutes).toInt().coerceIn(0, 100) else 0

    val timeFmt = remember { DateTimeFormatter.ofPattern("HH:mm") }
    var selectedBlockIdx by remember { mutableStateOf<Int?>(null) }

    val blockStages = remember(overnightBlocks) {
        overnightBlocks.map { block ->
            val dominant = when {
                block.samples.count { it == SleepStageSample.DEEP } >= 6 -> SleepStageSample.DEEP
                block.samples.count { it == SleepStageSample.REM } >= 6 -> SleepStageSample.REM
                block.samples.count { it == SleepStageSample.LIGHT } >= 6 -> SleepStageSample.LIGHT
                else -> SleepStageSample.AWAKE
            }
            val startZdt = JRingProtocol.ringLocalEpochToInstant(block.ringEpochSec, zone).atZone(zone)
            val endZdt = startZdt.plusMinutes(15)
            Triple(startZdt.format(timeFmt), endZdt.format(timeFmt), dominant)
        }
    }

    // Merge consecutive identical 15m blocks into readable stage segments, inserting AWAKE rows for early-wakeup gaps
    val stageSegments = remember(overnightBlocks, blockStages) {
        val out = mutableListOf<SleepSegmentRow>()
        var prevEndEpoch: Long? = null
        var prevEndLabel: String? = null
        overnightBlocks.forEachIndexed { i, block ->
            val (start, end, stage) = blockStages[i]
            val pEnd = prevEndEpoch
            if (pEnd != null && block.ringEpochSec > pEnd) {
                val gapMin = ((block.ringEpochSec - pEnd) / 60L).toInt().coerceAtLeast(1)
                val last = out.lastOrNull()
                if (last != null && last.stage == SleepStageSample.AWAKE) {
                    out[out.lastIndex] = last.copy(endLabel = start, minutes = last.minutes + gapMin)
                } else {
                    out += SleepSegmentRow(prevEndLabel ?: start, start, SleepStageSample.AWAKE, gapMin)
                }
            }
            val last = out.lastOrNull()
            if (last != null && last.stage == stage) {
                out[out.lastIndex] = last.copy(endLabel = end, minutes = last.minutes + 15)
            } else {
                out += SleepSegmentRow(start, end, stage, 15)
            }
            prevEndEpoch = block.ringEpochSec + 900L
            prevEndLabel = end
        }
        out
    }

    BanditBottomSheetPopout(
        title = "Sleep",
        subtitle = if (totalMin > 0) "Recorded overnight · ${sleepGoalMinutes / 60}h ${sleepGoalMinutes % 60}m target" else "Wear ring overnight to track sleep",
        heroTint = c.accentSleep,
        onDismiss = onDismiss
    ) {
        if (totalMin > 0) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                BevelRingGauge(
                    label = "",
                    valueText = "$goalPct%",
                    subtitleInside = "${totalMin / 60}h ${totalMin % 60}m",
                    progress = goalPct / 100f,
                    startColor = Color(0xFF818CF8),
                    endColor = Color(0xFF4F46E5),
                    size = 132.dp,
                    strokeWidth = 10.dp
                )
            }

            val spanTotalMin = (totalMin + awakeMin).coerceAtLeast(1)
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StageStatTile("Deep", "${deepMin}m", "${(deepMin * 100 / totalMin)}%", Color(0xFF6366F1), Modifier.weight(1f).fillMaxHeight())
                StageStatTile("~REM", "${remMin}m", "${(remMin * 100 / totalMin)}%", Color(0xFF38BDF8), Modifier.weight(1f).fillMaxHeight())
                StageStatTile("Light", "${lightMin}m", "${(lightMin * 100 / totalMin)}%", Color(0xFFA5B4FC), Modifier.weight(1f).fillMaxHeight())
                if (isToday) {
                    StageStatTile("Awake", "${awakeMin}m", "${(awakeMin * 100 / spanTotalMin)}%", c.accentActivity, Modifier.weight(1f).fillMaxHeight())
                }
            }

            if (isToday && blockStages.isNotEmpty()) {
                val activeSel = selectedBlockIdx?.takeIf { it in blockStages.indices }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(c.bgPill)
                        .border(1.dp, c.borderSubtle, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("SLEEP TIMELINE", fontFamily = GeistMono, fontWeight = FontWeight.SemiBold, fontSize = 10.5.sp, letterSpacing = 0.6.sp, color = c.textSecondary)
                        Text(
                            text = if (activeSel != null) {
                                val (s, e, st) = blockStages[activeSel]
                                val stName = when (st) {
                                    SleepStageSample.DEEP -> "DEEP"
                                    SleepStageSample.REM -> "~REM"
                                    SleepStageSample.LIGHT -> "LIGHT"
                                    SleepStageSample.AWAKE -> "AWAKE"
                                }
                                "$s–$e // $stName"
                            } else "TAP BAR TO INSPECT",
                            fontFamily = GeistMono,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.sp,
                            color = if (activeSel != null) c.accentSleep else c.textTertiary
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(60.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        blockStages.forEachIndexed { idx, (_, _, dominant) ->
                            val (hFrac, col) = when (dominant) {
                                SleepStageSample.DEEP -> 1.0f to Color(0xFF6366F1)
                                SleepStageSample.REM -> 0.72f to Color(0xFF38BDF8)
                                SleepStageSample.LIGHT -> 0.48f to Color(0xFFA5B4FC)
                                SleepStageSample.AWAKE -> 0.24f to c.accentActivity
                            }
                            val isSel = activeSel == idx
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(hFrac)
                                    .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                    .background(if (activeSel == null || isSel) col else col.copy(alpha = 0.35f))
                                    .clickable { selectedBlockIdx = if (isSel) null else idx }
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(blockStages.first().first, fontFamily = GeistMono, fontSize = 10.sp, color = c.textTertiary)
                        Text(blockStages[blockStages.size / 2].first, fontFamily = GeistMono, fontSize = 10.sp, color = c.textTertiary)
                        Text(blockStages.last().second, fontFamily = GeistMono, fontSize = 10.sp, color = c.textTertiary)
                    }
                }
            }

            // Sleep Depth, Efficiency, Overnight HR Dip & Consistency
            if (isToday && sleepDepth != null) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StageStatTile(
                        label = "Efficiency",
                        value = sleepDepth.sleepEfficiencyPct?.let { "$it%" } ?: "—",
                        pct = "Awake ${sleepDepth.wasoMinutes}m",
                        color = c.accentVitals,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    StageStatTile(
                        label = "HR Dip",
                        value = sleepDepth.hrDipPct?.let { "${it}%" } ?: "—",
                        pct = sleepDepth.overnightAvgHr?.let { "Avg $it bpm" } ?: "Overnight",
                        color = c.accentSleep,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    StageStatTile(
                        label = "Lowest HR",
                        value = sleepDepth.overnightLowestHr?.toString() ?: "—",
                        pct = sleepDepth.lowestHrTimeLabel ?: "Nadir",
                        color = c.accentGoogle,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }

                if (sleepDepth.dipTimingLabel != null || sleepDepth.consistencyLabel != null || sleepDepth.bedtimeLabel != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(c.bgPill)
                            .border(1.dp, c.borderSubtle, RoundedCornerShape(16.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("OVERNIGHT RECOVERY SIGNALS", fontFamily = GeistMono, fontWeight = FontWeight.SemiBold, fontSize = 10.5.sp, letterSpacing = 0.6.sp, color = c.textSecondary)
                        if (sleepDepth.bedtimeLabel != null && sleepDepth.wakeTimeLabel != null) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Window", fontFamily = GeistSans, fontSize = 12.sp, color = c.textSecondary)
                                Text("${sleepDepth.bedtimeLabel} → ${sleepDepth.wakeTimeLabel}", fontFamily = GeistMono, fontSize = 12.sp, color = c.textPrimary)
                            }
                        }
                        if (sleepDepth.dipTimingLabel != null) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("HR Dip Timing", fontFamily = GeistSans, fontSize = 12.sp, color = c.textSecondary)
                                Text(sleepDepth.dipTimingLabel, fontFamily = GeistSans, fontWeight = FontWeight.Medium, fontSize = 12.sp, color = c.textPrimary)
                            }
                        }
                        if (sleepDepth.consistencyLabel != null) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Consistency", fontFamily = GeistSans, fontSize = 12.sp, color = c.textSecondary)
                                Text(sleepDepth.consistencyLabel, fontFamily = GeistSans, fontSize = 12.sp, color = c.textPrimary)
                            }
                        }
                    }
                }
            }

            // Stage Log Table
            if (isToday && stageSegments.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(c.bgPill)
                        .border(1.dp, c.borderSubtle, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("STAGE LOG (${stageSegments.size} BLOCKS)", fontFamily = GeistMono, fontWeight = FontWeight.SemiBold, fontSize = 10.5.sp, letterSpacing = 0.6.sp, color = c.textSecondary)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("WINDOW", fontFamily = GeistMono, fontSize = 9.5.sp, color = c.textTertiary, modifier = Modifier.weight(1.3f))
                        Text("STAGE", fontFamily = GeistMono, fontSize = 9.5.sp, color = c.textTertiary, modifier = Modifier.weight(1f).fillMaxHeight())
                        Text("DUR", fontFamily = GeistMono, fontSize = 9.5.sp, color = c.textTertiary, textAlign = TextAlign.End, modifier = Modifier.weight(0.7f))
                    }
                    HorizontalDivider(color = c.borderSubtle)
                    stageSegments.forEach { seg ->
                        val (stLabel, stColor) = when (seg.stage) {
                            SleepStageSample.DEEP -> "DEEP" to Color(0xFF6366F1)
                            SleepStageSample.REM -> "~REM" to Color(0xFF38BDF8)
                            SleepStageSample.LIGHT -> "LIGHT" to Color(0xFFA5B4FC)
                            SleepStageSample.AWAKE -> "AWAKE" to c.accentActivity
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${seg.startLabel}–${seg.endLabel}", fontFamily = GeistMono, fontSize = 11.5.sp, color = c.textPrimary, modifier = Modifier.weight(1.3f))
                            Row(
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(Modifier.size(6.dp).clip(CircleShape).background(stColor))
                                Text(stLabel, fontFamily = GeistMono, fontWeight = FontWeight.Medium, fontSize = 11.sp, color = stColor)
                            }
                            Text("${seg.minutes}m", fontFamily = GeistMono, fontSize = 11.5.sp, color = c.textSecondary, textAlign = TextAlign.End, modifier = Modifier.weight(0.7f))
                        }
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.bgPill)
                    .border(1.dp, c.borderSubtle, RoundedCornerShape(16.dp))
                    .padding(16.dp)
            ) {
                Text(
                    text = "Wear your ring overnight — or confirm your in-bed and wake times below so Bandit can fill in your sleep stages from HR & motion.",
                    fontFamily = GeistSans,
                    fontSize = 12.sp,
                    color = c.textSecondary
                )
            }
        }

        if (isToday && onConfirmSleepWindow != null) {
            val bedZdt = Instant.ofEpochSecond(draftBedSec).atZone(zone)
            val wakeZdt = Instant.ofEpochSecond(draftWakeSec).atZone(zone)
            val spanMin = ((draftWakeSec - draftBedSec) / 60L).toInt().coerceAtLeast(0)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.bgPill)
                    .border(1.dp, if (confirmedWindow != null) c.accentSleep.copy(alpha = 0.45f) else c.borderSubtle, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (confirmedWindow != null) "BED & WAKE · CONFIRMED" else "CONFIRM BED & WAKE",
                        fontFamily = GeistMono,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.5.sp,
                        letterSpacing = 0.6.sp,
                        color = if (confirmedWindow != null) c.accentSleep else c.textPrimary
                    )
                    Text(
                        text = "${spanMin / 60}h ${spanMin % 60}m in bed",
                        fontFamily = GeistMono,
                        fontSize = 10.5.sp,
                        color = c.textSecondary
                    )
                }
                Text(
                    text = "Confirm rough in-bed and wake times — Bandit locks the window and fills Deep, ~REM, and Light stages from your ring's HR and motion.",
                    fontFamily = GeistSans,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    color = c.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // In Bed picker column
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.bgCard)
                            .border(1.dp, c.borderSubtle, RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("IN BED", fontFamily = GeistMono, fontSize = 9.5.sp, letterSpacing = 0.6.sp, color = c.textTertiary)
                        Text(
                            text = bedZdt.format(timeFmt),
                            fontFamily = GeistMono,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 20.sp,
                            color = c.textPrimary,
                            modifier = Modifier.clickable {
                                TimePickerDialog(
                                    context,
                                    { _, h, m ->
                                        val d = if (h >= 18) todayDate.minusDays(1) else todayDate
                                        val newBed = d.atTime(h, m).atZone(zone).toEpochSecond()
                                        draftBedSec = newBed
                                        if (draftWakeSec <= newBed + 1800L) {
                                            draftWakeSec = newBed + 7 * 3600L
                                        }
                                    },
                                    bedZdt.hour,
                                    bedZdt.minute,
                                    true
                                ).show()
                            }
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(c.bgPill)
                                    .border(1.dp, c.borderSubtle, RoundedCornerShape(8.dp))
                                    .clickable { draftBedSec -= 900L }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text("-15m", fontFamily = GeistMono, fontSize = 10.sp, color = c.textSecondary)
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(c.bgPill)
                                    .border(1.dp, c.borderSubtle, RoundedCornerShape(8.dp))
                                    .clickable {
                                        if (draftBedSec + 900L < draftWakeSec - 1800L) draftBedSec += 900L
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text("+15m", fontFamily = GeistMono, fontSize = 10.sp, color = c.textSecondary)
                            }
                        }
                    }

                    // Out of Bed picker column
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.bgCard)
                            .border(1.dp, c.borderSubtle, RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("OUT OF BED", fontFamily = GeistMono, fontSize = 9.5.sp, letterSpacing = 0.6.sp, color = c.textTertiary)
                        Text(
                            text = wakeZdt.format(timeFmt),
                            fontFamily = GeistMono,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 20.sp,
                            color = c.textPrimary,
                            modifier = Modifier.clickable {
                                TimePickerDialog(
                                    context,
                                    { _, h, m ->
                                        val newWake = todayDate.atTime(h, m).atZone(zone).toEpochSecond()
                                        if (newWake > draftBedSec + 1800L) {
                                            draftWakeSec = newWake
                                        }
                                    },
                                    wakeZdt.hour,
                                    wakeZdt.minute,
                                    true
                                ).show()
                            }
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(c.bgPill)
                                    .border(1.dp, c.borderSubtle, RoundedCornerShape(8.dp))
                                    .clickable {
                                        if (draftWakeSec - 900L > draftBedSec + 1800L) draftWakeSec -= 900L
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text("-15m", fontFamily = GeistMono, fontSize = 10.sp, color = c.textSecondary)
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(c.bgPill)
                                    .border(1.dp, c.borderSubtle, RoundedCornerShape(8.dp))
                                    .clickable { draftWakeSec += 900L }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text("+15m", fontFamily = GeistMono, fontSize = 10.sp, color = c.textSecondary)
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.accentSleep.copy(alpha = 0.18f))
                            .border(1.dp, c.accentSleep.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                            .clickable { onConfirmSleepWindow(draftBedSec, draftWakeSec) }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (confirmedWindow != null) "UPDATE & RE-FILL STAGES" else "CONFIRM & FILL STAGES",
                            fontFamily = GeistMono,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp,
                            letterSpacing = 0.5.sp,
                            color = c.accentSleep
                        )
                    }
                    if (confirmedWindow != null && onResetSleepWindow != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(c.bgCard)
                                .border(1.dp, c.borderSubtle, RoundedCornerShape(12.dp))
                                .clickable { onResetSleepWindow() }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "AUTO",
                                fontFamily = GeistMono,
                                fontWeight = FontWeight.Medium,
                                fontSize = 11.sp,
                                color = c.textSecondary
                            )
                        }
                    }
                }
            }
        }

        MetricExplainerCard(
            items = listOf(
                "DEEP / LIGHT / ~REM" to "Deep and Light stages come from the ring's overnight motion blocks. ~REM is estimated from stillness combined with 10-minute heart rate shifts.",
                "EFFICIENCY & WASO" to "Efficiency is time asleep divided by total time in bed. WASO counts awake minutes recorded after you first fall asleep.",
                "OVERNIGHT HR DIP" to "Healthy recovery usually shows a 10–20% drop in overnight heart rate compared to daytime resting HR, ideally bottoming out in the first half of sleep."
            )
        )
    }
}

@Composable
private fun StageStatTile(label: String, value: String, pct: String, color: Color, modifier: Modifier) {
    val c = LocalBanditColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(c.bgPill)
            .border(1.dp, c.borderSubtle, RoundedCornerShape(14.dp))
            .padding(11.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(color))
            Text(label.uppercase(), fontFamily = GeistMono, fontSize = 9.5.sp, letterSpacing = 0.4.sp, color = c.textSecondary)
        }
        Text(value, fontFamily = GeistMono, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = c.textPrimary)
        Text(pct, fontFamily = GeistMono, fontSize = 10.5.sp, color = c.textTertiary)
    }
}

private data class HrReadingRow(
    val timeLabel: String,
    val bpm: Int
)

@Composable
fun HeartRateDetailPopout(
    live: RingLiveData,
    settings: BanditSettings,
    recovery: RecoveryBreakdown,
    onMeasureHr: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalBanditColors.current
    val zone = remember { ZoneId.systemDefault() }
    val timeFmt = remember { DateTimeFormatter.ofPattern("HH:mm") }

    val hrRows = remember(live.storedHrTimed, live.storedHrHistory, live.hrHistory) {
        if (live.storedHrTimed.isNotEmpty()) {
            live.storedHrTimed
                .filter { it.second in 35..220 }
                .sortedBy { it.first }
                .map { (ringTs, bpm) ->
                    val lbl = JRingProtocol.ringLocalEpochToInstant(ringTs, zone).atZone(zone).format(timeFmt)
                    HrReadingRow(lbl, bpm)
                }
        } else {
            val raw = (if (live.storedHrHistory.isNotEmpty()) live.storedHrHistory else live.hrHistory)
                .filter { it in 35..220 }
            raw.mapIndexed { idx, bpm -> HrReadingRow("#${idx + 1}", bpm) }
        }
    }

    val samples = hrRows.map { it.bpm }
    val minHr = samples.minOrNull()
    val maxHr = samples.maxOrNull()
    val avgHr = if (samples.isNotEmpty()) samples.average().toInt() else null
    val rdScore = recovery.readinessScore

    var selectedIdx by remember(hrRows.size) { mutableStateOf<Int?>(null) }
    var showAllReadings by remember { mutableStateOf(false) }

    var chartVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { chartVisible = true }
    val lineReveal by animateFloatAsState(
        targetValue = if (chartVisible) 1f else 0f,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "hrChartReveal"
    )

    BanditBottomSheetPopout(
        title = "Recovery & Heart Rate",
        subtitle = "Auto-HR every 10m · Live scan takes ~30s",
        heroTint = c.accentVitals,
        onDismiss = onDismiss
    ) {
        if (rdScore != null) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                BevelRingGauge(
                    label = "",
                    valueText = "$rdScore%",
                    subtitleInside = recovery.statusLabel,
                    progress = rdScore / 100f,
                    startColor = Color(0xFF84CC16),
                    endColor = Color(0xFF22C55E),
                    size = 132.dp,
                    strokeWidth = 10.dp
                )
            }
        }

        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StageStatTile("Latest", live.heartRateBpm?.let { "$it" } ?: "—", "bpm", c.accentVitals, Modifier.weight(1f).fillMaxHeight())
            StageStatTile("Resting", recovery.rhrBpm?.let { "$it" } ?: "—", recovery.rhrBaseline7d?.let { "7d $it" } ?: "baseline", c.accentGoogle, Modifier.weight(1f).fillMaxHeight())
            StageStatTile("Range", if (minHr != null && maxHr != null) "$minHr–$maxHr" else "—", avgHr?.let { "avg $it" } ?: "—", c.accentActivity, Modifier.weight(1f).fillMaxHeight())
        }

        if (hrRows.size >= 2) {
            val lo = ((minHr ?: 50) - 4).coerceAtLeast(35)
            val hi = ((maxHr ?: 100) + 4).coerceAtMost(220)
            val mid = (lo + hi) / 2
            val activeIdx = selectedIdx?.takeIf { it in hrRows.indices } ?: hrRows.lastIndex
            val activeReading = hrRows[activeIdx]

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.bgPill)
                    .border(1.dp, c.borderSubtle, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("HEART RATE TIMELINE", fontFamily = GeistMono, fontWeight = FontWeight.SemiBold, fontSize = 10.5.sp, letterSpacing = 0.6.sp, color = c.textSecondary)
                    Text(
                        text = "${activeReading.timeLabel} // ${activeReading.bpm} BPM",
                        fontFamily = GeistMono,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        color = c.accentVitals
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth().height(92.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Y-axis BPM labels
                    Column(
                        modifier = Modifier.fillMaxHeight(),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.End
                    ) {
                        Text("$hi", fontFamily = GeistMono, fontSize = 9.5.sp, color = c.textTertiary)
                        Text("$mid", fontFamily = GeistMono, fontSize = 9.5.sp, color = c.textTertiary)
                        Text("$lo", fontFamily = GeistMono, fontSize = 9.5.sp, color = c.textTertiary)
                    }

                    // Interactive Chart Canvas
                    Canvas(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .pointerInput(hrRows) {
                                detectTapGestures { offset ->
                                    if (size.width > 0 && hrRows.size > 1) {
                                        val frac = (offset.x / size.width).coerceIn(0f, 1f)
                                        selectedIdx = (frac * (hrRows.size - 1)).roundToInt().coerceIn(0, hrRows.lastIndex)
                                    }
                                }
                            }
                    ) {
                        val span = (hi - lo).coerceAtLeast(10).toFloat()
                        val gridColor = c.borderSubtle
                        val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                        listOf(0f, 0.5f, 1f).forEach { yFrac ->
                            val y = size.height * yFrac
                            drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx(), pathEffect = dash)
                        }

                        val stepX = size.width / (hrRows.size - 1).coerceAtLeast(1)
                        val visibleCount = ((hrRows.size - 1) * lineReveal).roundToInt().coerceIn(1, hrRows.lastIndex)
                        val path = Path()
                        for (idx in 0..visibleCount) {
                            val v = hrRows[idx].bpm
                            val x = idx * stepX
                            val y = size.height - ((v - lo) / span) * size.height
                            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(path, color = c.accentVitals, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))

                        // Selected vertical crosshair & dot
                        val selX = activeIdx * stepX
                        val selY = size.height - ((activeReading.bpm - lo) / span) * size.height
                        drawLine(
                            color = c.accentVitals.copy(alpha = 0.45f),
                            start = Offset(selX, 0f),
                            end = Offset(selX, size.height),
                            strokeWidth = 1.dp.toPx()
                        )
                        drawCircle(c.accentVitals.copy(alpha = 0.25f), radius = 8.dp.toPx(), center = Offset(selX, selY))
                        drawCircle(c.accentVitals, radius = 4.dp.toPx(), center = Offset(selX, selY))
                    }
                }

                // X-axis timestamp labels
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 28.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(hrRows.first().timeLabel, fontFamily = GeistMono, fontSize = 9.5.sp, color = c.textTertiary)
                    Text(hrRows[hrRows.size / 2].timeLabel, fontFamily = GeistMono, fontSize = 9.5.sp, color = c.textTertiary)
                    Text(hrRows.last().timeLabel, fontFamily = GeistMono, fontSize = 9.5.sp, color = c.textTertiary)
                }
            }

            // Scrollable Readings Log Table
            val rhrRef = recovery.rhrBpm ?: 62
            val reversedIndexed = remember(hrRows) { hrRows.indices.reversed().toList() }
            val displayedIndices = if (showAllReadings) reversedIndexed else reversedIndexed.take(10)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.bgPill)
                    .border(1.dp, c.borderSubtle, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("READINGS LOG (${hrRows.size})", fontFamily = GeistMono, fontWeight = FontWeight.SemiBold, fontSize = 10.5.sp, letterSpacing = 0.6.sp, color = c.textSecondary)
                    Text("TAP ROW TO INSPECT", fontFamily = GeistMono, fontSize = 9.sp, color = c.textTertiary)
                }
                Row(Modifier.fillMaxWidth()) {
                    Text("TIME", fontFamily = GeistMono, fontSize = 9.5.sp, color = c.textTertiary, modifier = Modifier.weight(1f).fillMaxHeight())
                    Text("BPM", fontFamily = GeistMono, fontSize = 9.5.sp, color = c.textTertiary, textAlign = TextAlign.Center, modifier = Modifier.weight(0.8f))
                    Text("STATE", fontFamily = GeistMono, fontSize = 9.5.sp, color = c.textTertiary, textAlign = TextAlign.End, modifier = Modifier.weight(1.2f))
                }
                HorizontalDivider(color = c.borderSubtle)

                displayedIndices.forEach { origIdx ->
                    val row = hrRows[origIdx]
                    val isSel = activeIdx == origIdx
                    val (stateText, stateColor) = when {
                        row.bpm <= rhrRef + 5 -> "RESTING" to c.accentVitals
                        row.bpm >= 115 -> "ELEVATED" to c.accentActivity
                        else -> "NORMAL" to c.textSecondary
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSel) c.bgCard else Color.Transparent)
                            .clickable { selectedIdx = origIdx }
                            .padding(horizontal = 6.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(row.timeLabel, fontFamily = GeistMono, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal, fontSize = 11.5.sp, color = c.textPrimary, modifier = Modifier.weight(1f).fillMaxHeight())
                        Text("${row.bpm}", fontFamily = GeistMono, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = if (isSel) c.accentVitals else c.textPrimary, textAlign = TextAlign.Center, modifier = Modifier.weight(0.8f))
                        Text(stateText, fontFamily = GeistMono, fontSize = 10.5.sp, color = stateColor, textAlign = TextAlign.End, modifier = Modifier.weight(1.2f))
                    }
                }

                if (hrRows.size > 10) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.bgCard)
                            .border(1.dp, c.borderSubtle, RoundedCornerShape(10.dp))
                            .clickable { showAllReadings = !showAllReadings }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (showAllReadings) "SHOW LATEST 10" else "SHOW ALL ${hrRows.size} READINGS",
                            fontFamily = GeistMono,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.5.sp,
                            letterSpacing = 0.5.sp,
                            color = c.textPrimary
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(c.textPrimary)
                .clickable {
                    onMeasureHr()
                    onDismiss()
                }
                .padding(vertical = 13.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (live.measuringHr) "STOP LIVE HR SCAN" else "START LIVE HR SCAN (~30S · HOLD STILL)",
                fontFamily = GeistMono,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                letterSpacing = 0.5.sp,
                color = c.bgCanvas
            )
        }

        MetricExplainerCard(
            items = listOf(
                "RECOVERY SCORE" to "Combines your Resting HR against your 7-day baseline, overnight sleep duration, and latest Blood Oxygen (SpO₂). Higher means your body is primed for harder training.",
                "RESTING HR (RHR)" to "Computed from your lowest quiet heart rate readings. A 3–5+ bpm jump above your 7-day baseline can signal fatigue, poor sleep, or illness.",
                "AUTO-HR CADENCE" to "Your ring logs optical heart rate automatically every 10 minutes. Note: this hardware reports BPM only (no raw HRV)."
            )
        )
    }
}

@Composable
fun ActivityDetailPopout(
    live: RingLiveData,
    settings: BanditSettings,
    selectedPoint: DailyTrendPoint,
    isToday: Boolean,
    cadence: ActivityCadenceAnalytics? = null,
    onDismiss: () -> Unit
) {
    val c = LocalBanditColors.current
    val steps = if (isToday) live.steps else selectedPoint.steps
    val activeCals = if (isToday) {
        CalorieCalculator.estimateDailyActiveCalories(
            ringCalories = live.calories,
            steps = live.steps,
            storedHrTimed = live.storedHrTimed,
            age = settings.profileAge,
            weightKg = settings.profileWeightKg,
            heightCm = settings.profileHeightCm,
            sex = settings.profileSex
        )
    } else {
        selectedPoint.calories
    }
    val bmr = CalorieCalculator.bmrPerDay(
        settings.profileAge,
        settings.profileWeightKg,
        settings.profileHeightCm,
        settings.profileSex
    )
    val distMeters = settings.effectiveDistanceMeters(steps, if (isToday) live.distanceMeters else 0)
    val distLabel = if (settings.metricUnits) {
        String.format("%.2f km", distMeters / 1000f)
    } else {
        String.format("%.2f mi", (distMeters / 1000f) * 0.621371f)
    }
    val strainPct = ((steps / 8000f) * 85f + (activeCals / 500f) * 15f).toInt().coerceIn(0, 100)

    val hourlySteps = remember(live.stepBlocks, selectedPoint.dateIso) {
        val buckets = IntArray(24)
        val zone = ZoneId.systemDefault()
        live.stepBlocks.forEach { block ->
            val zdt = JRingProtocol.ringLocalEpochToInstant(block.ringEpochSec, zone).atZone(zone)
            if (zdt.toLocalDate().toString() == selectedPoint.dateIso) {
                buckets[zdt.hour] += block.steps
            }
        }
        buckets
    }
    val maxHourly = hourlySteps.maxOrNull() ?: 0
    val peakHour = if (maxHourly > 0) hourlySteps.indices.maxByOrNull { hourlySteps[it] } else null
    var selectedHour by remember { mutableStateOf<Int?>(null) }

    var barsVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { barsVisible = true }
    val barScale by animateFloatAsState(
        targetValue = if (barsVisible) 1f else 0f,
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "hourlyBarGrow"
    )

    BanditBottomSheetPopout(
        title = "Strain & Activity",
        subtitle = "Steps update every 15m · 8,000 daily goal",
        heroTint = c.accentActivity,
        onDismiss = onDismiss
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            BevelRingGauge(
                label = "",
                valueText = "$strainPct%",
                subtitleInside = "Strain",
                progress = strainPct / 100f,
                startColor = Color(0xFFFBBF24),
                endColor = Color(0xFFF97316),
                size = 132.dp,
                strokeWidth = 10.dp
            )
        }

        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StageStatTile("Steps", String.format("%,d", steps), distLabel, c.accentActivity, Modifier.weight(1f).fillMaxHeight())
            StageStatTile("Active", "$activeCals", "kcal", c.accentVitals, Modifier.weight(1f).fillMaxHeight())
            StageStatTile("Est. Total", "${bmr + activeCals}", "incl. BMR", c.accentGoogle, Modifier.weight(1f).fillMaxHeight())
        }

        if (isToday && cadence != null) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StageStatTile("Brisk Min", "${cadence.activeMinutes}m", "≥60 spm", c.accentVitals, Modifier.weight(1f).fillMaxHeight())
                StageStatTile("Peak Pace", if (cadence.peakCadenceSpm > 0) "${cadence.peakCadenceSpm}" else "—", "steps/min", c.accentActivity, Modifier.weight(1f).fillMaxHeight())
                StageStatTile("Move Hrs", "${cadence.moveHours}/${cadence.targetMoveHours}", "≥250/hr", c.accentGoogle, Modifier.weight(1f).fillMaxHeight())
            }
        }

        if (maxHourly > 0) {
            val activeHr = selectedHour ?: peakHour
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.bgPill)
                    .border(1.dp, c.borderSubtle, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("HOURLY STEPS", fontFamily = GeistMono, fontWeight = FontWeight.SemiBold, fontSize = 10.5.sp, letterSpacing = 0.6.sp, color = c.textSecondary)
                    if (activeHr != null) {
                        val tag = if (selectedHour != null) "%02d:00 // %,d STEPS" else "PEAK %02d:00 // %,d"
                        Text(
                            text = tag.format(activeHr, hourlySteps[activeHr]),
                            fontFamily = GeistMono,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.5.sp,
                            color = c.accentActivity
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().height(74.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Y-axis step labels
                    Column(
                        modifier = Modifier.fillMaxHeight(),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.End
                    ) {
                        Text("$maxHourly", fontFamily = GeistMono, fontSize = 9.sp, color = c.textTertiary)
                        Text("${maxHourly / 2}", fontFamily = GeistMono, fontSize = 9.sp, color = c.textTertiary)
                        Text("0", fontFamily = GeistMono, fontSize = 9.sp, color = c.textTertiary)
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        hourlySteps.forEachIndexed { hr, count ->
                            val rawFrac = if (count > 0) (count.toFloat() / maxHourly).coerceIn(0.12f, 1f) else 0.05f
                            val animFrac = (rawFrac * barScale).coerceAtLeast(0.05f)
                            val isHighlighted = hr == activeHr
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(animFrac)
                                    .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                    .background(
                                        when {
                                            count == 0 -> c.bgCard
                                            isHighlighted -> c.accentActivity
                                            else -> c.accentActivity.copy(alpha = 0.52f)
                                        }
                                    )
                                    .clickable { if (count > 0) selectedHour = if (selectedHour == hr) null else hr }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 30.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    listOf("00", "06", "12", "18", "23").forEach { lbl ->
                        Text(lbl, fontFamily = GeistMono, fontSize = 9.5.sp, color = c.textTertiary)
                    }
                }
            }

            // Hourly Breakdown Table (active hours only)
            val activeHoursList = remember(hourlySteps) {
                hourlySteps.indices.filter { hourlySteps[it] > 0 }.reversed()
            }
            if (activeHoursList.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(c.bgPill)
                        .border(1.dp, c.borderSubtle, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("HOURLY BREAKDOWN (${activeHoursList.size} HRS)", fontFamily = GeistMono, fontWeight = FontWeight.SemiBold, fontSize = 10.5.sp, letterSpacing = 0.6.sp, color = c.textSecondary)
                        Text("TAP TO HIGHLIGHT", fontFamily = GeistMono, fontSize = 9.sp, color = c.textTertiary)
                    }
                    Row(Modifier.fillMaxWidth()) {
                        Text("HOUR", fontFamily = GeistMono, fontSize = 9.5.sp, color = c.textTertiary, modifier = Modifier.weight(1f).fillMaxHeight())
                        Text("STEPS", fontFamily = GeistMono, fontSize = 9.5.sp, color = c.textTertiary, textAlign = TextAlign.Center, modifier = Modifier.weight(1f).fillMaxHeight())
                        Text("STATUS", fontFamily = GeistMono, fontSize = 9.5.sp, color = c.textTertiary, textAlign = TextAlign.End, modifier = Modifier.weight(1.1f))
                    }
                    HorizontalDivider(color = c.borderSubtle)
                    activeHoursList.forEach { hr ->
                        val cnt = hourlySteps[hr]
                        val isSel = selectedHour == hr || (selectedHour == null && hr == peakHour)
                        val isMoveHr = cnt >= 250
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSel) c.bgCard else Color.Transparent)
                                .clickable { selectedHour = if (selectedHour == hr) null else hr }
                                .padding(horizontal = 6.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("%02d:00".format(hr), fontFamily = GeistMono, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal, fontSize = 11.5.sp, color = c.textPrimary, modifier = Modifier.weight(1f).fillMaxHeight())
                            Text(String.format("%,d", cnt), fontFamily = GeistMono, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = if (isSel) c.accentActivity else c.textPrimary, textAlign = TextAlign.Center, modifier = Modifier.weight(1f).fillMaxHeight())
                            Text(
                                text = if (hr == peakHour) "PEAK HR" else if (isMoveHr) "MOVE HR" else "LIGHT",
                                fontFamily = GeistMono,
                                fontSize = 10.sp,
                                color = if (hr == peakHour) c.accentActivity else if (isMoveHr) c.accentVitals else c.textTertiary,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(1.1f)
                            )
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(c.bgPill)
                .border(1.dp, c.borderSubtle, RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("STEP GOAL PROGRESS", fontFamily = GeistMono, fontWeight = FontWeight.SemiBold, fontSize = 10.5.sp, letterSpacing = 0.5.sp, color = c.textSecondary)
                Text("${String.format("%,d", steps)} / 8,000", fontFamily = GeistMono, fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp, color = c.textPrimary)
            }
            DotMatrixBar(progress = (steps / 8000f).coerceIn(0f, 1f), color = c.accentActivity, columns = 28, rows = 2, height = 12.dp)
            Text(
                text = "Active burn scales to your Body Profile (${settings.profileWeightKg} kg · BMR ~$bmr kcal/d) and heart rate bursts.",
                fontFamily = GeistSans,
                fontSize = 11.sp,
                color = c.textTertiary
            )
        }

        MetricExplainerCard(
            items = listOf(
                "STRAIN %" to "Tracks daily movement load toward your 8,000-step goal (85% weight) plus active calorie burn (15% weight).",
                "BRISK MIN & PEAK PACE" to "Uses your ring's 1-minute step resolution to count minutes at ≥60 steps/min and your fastest single-minute cadence.",
                "MOVE HOURS" to "Counts how many hours of the day you logged at least 250 steps (target: 12 hours)."
            )
        )
    }
}


@Composable
fun CardioDetailPopout(
    analytics: FullHealthAnalytics,
    settings: BanditSettings,
    trends: List<DailyTrendPoint>,
    isMeasuringHrr: Boolean,
    onMeasureHrr: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalBanditColors.current
    val cardio = analytics.cardio
    val maxHr = settings.maxHrBpm.coerceIn(130, 220)
    val todayIso = remember { LocalDate.now().toString() }
    val dayFmt = remember { DateTimeFormatter.ofPattern("EEE d MMM") }
    val shortFmt = remember { DateTimeFormatter.ofPattern("dd") }

    // Build up to 14 days of cardio load history (ending with today's live load)
    val loadHistory = remember(trends, cardio.cardioLoadToday, todayIso) {
        val past = trends
            .filter { it.dateIso != todayIso }
            .sortedBy { it.dateIso }
            .takeLast(13)
            .map { pt ->
                val d = runCatching { LocalDate.parse(pt.dateIso) }.getOrNull()
                Triple(d?.format(dayFmt)?.uppercase() ?: pt.dateIso, d?.format(shortFmt) ?: pt.dateIso.takeLast(2), pt.cardioLoad)
            }
        val todayD = LocalDate.now()
        past + Triple("TODAY // ${todayD.format(DateTimeFormatter.ofPattern("d MMM")).uppercase()}", "NOW", cardio.cardioLoadToday)
    }
    val maxLoad = (loadHistory.maxOfOrNull { it.third } ?: 0).coerceAtLeast(30)
    var selectedLoadIdx by remember { mutableStateOf<Int?>(null) }

    var barsVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { barsVisible = true }
    val barScale by animateFloatAsState(
        targetValue = if (barsVisible) 1f else 0f,
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "cardioLoadBarGrow"
    )

    val loadTarget = (cardio.chronic28dAvg ?: 60).coerceAtLeast(30)
    val loadProg = (cardio.cardioLoadToday.toFloat() / loadTarget).coerceIn(0f, 1f)

    BanditBottomSheetPopout(
        title = "Cardio Load & Zones",
        subtitle = "Max HR $maxHr bpm · TRIMP 7d/28d load & Zone 1–5 splits",
        heroTint = c.accentVitals,
        onDismiss = onDismiss
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            BevelRingGauge(
                label = "",
                valueText = "${cardio.cardioLoadToday}",
                subtitleInside = cardio.loadStatusLabel,
                progress = loadProg,
                startColor = c.accentVitals,
                endColor = c.accentGoogle,
                size = 132.dp,
                strokeWidth = 10.dp
            )
        }

        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StageStatTile(
                label = "Acute 7d",
                value = cardio.acute7dAvg?.toString() ?: "—",
                pct = cardio.chronic28dAvg?.let { "28d $it" } ?: "avg/day",
                color = c.accentGoogle,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            StageStatTile(
                label = "HRR 1m",
                value = settings.lastHrrDropBpm?.let { "−$it" } ?: "—",
                pct = settings.lastHrrTimeLabel ?: "bpm drop",
                color = c.accentVitals,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            StageStatTile(
                label = "Est. VO₂",
                value = cardio.estVo2Max?.let { String.format("%.1f", it) } ?: "—",
                pct = "ml/kg/m",
                color = c.accentActivity,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
        }

        // 14-Day Cardio Load Bar Chart
        if (loadHistory.isNotEmpty()) {
            val activeIdx = selectedLoadIdx?.takeIf { it in loadHistory.indices } ?: loadHistory.lastIndex
            val activeEntry = loadHistory[activeIdx]
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.bgPill)
                    .border(1.dp, c.borderSubtle, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("CARDIO LOAD (${loadHistory.size}D)", fontFamily = GeistMono, fontWeight = FontWeight.SemiBold, fontSize = 10.5.sp, letterSpacing = 0.6.sp, color = c.textSecondary)
                    Text(
                        text = "${activeEntry.first} // ${activeEntry.third}",
                        fontFamily = GeistMono,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp,
                        color = c.accentVitals
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth().height(74.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxHeight(),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.End
                    ) {
                        Text("$maxLoad", fontFamily = GeistMono, fontSize = 9.sp, color = c.textTertiary)
                        Text("${maxLoad / 2}", fontFamily = GeistMono, fontSize = 9.sp, color = c.textTertiary)
                        Text("0", fontFamily = GeistMono, fontSize = 9.sp, color = c.textTertiary)
                    }

                    Row(
                        modifier = Modifier.weight(1f).fillMaxHeight().fillMaxHeight(),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        loadHistory.forEachIndexed { idx, (_, _, loadVal) ->
                            val rawFrac = if (loadVal > 0) (loadVal.toFloat() / maxLoad).coerceIn(0.12f, 1f) else 0.06f
                            val animFrac = (rawFrac * barScale).coerceAtLeast(0.06f)
                            val isSel = idx == activeIdx
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(animFrac)
                                    .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                    .background(
                                        when {
                                            loadVal == 0 -> c.bgCard
                                            isSel -> c.accentVitals
                                            else -> c.accentVitals.copy(alpha = 0.48f)
                                        }
                                    )
                                    .clickable { selectedLoadIdx = idx }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 26.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(loadHistory.first().second, fontFamily = GeistMono, fontSize = 9.5.sp, color = c.textTertiary)
                    if (loadHistory.size > 2) {
                        Text(loadHistory[loadHistory.size / 2].second, fontFamily = GeistMono, fontSize = 9.5.sp, color = c.textTertiary)
                    }
                    Text(loadHistory.last().second, fontFamily = GeistMono, fontSize = 9.5.sp, color = c.textTertiary)
                }
            }
        }

        // Zone 1–5 Breakdown Table
        val zoneRows = listOf(
            Triple("Z1 RECOVERY", "${(maxHr * 0.50f).roundToInt()}–${(maxHr * 0.60f).roundToInt()}", cardio.zone1Min to c.accentVitals),
            Triple("Z2 AEROBIC", "${(maxHr * 0.60f).roundToInt()}–${(maxHr * 0.70f).roundToInt()}", cardio.zone2Min to c.accentActivity),
            Triple("Z3 TEMPO", "${(maxHr * 0.70f).roundToInt()}–${(maxHr * 0.80f).roundToInt()}", cardio.zone3Min to c.accentGoogle),
            Triple("Z4 THRESHOLD", "${(maxHr * 0.80f).roundToInt()}–${(maxHr * 0.90f).roundToInt()}", cardio.zone4Min to Color(0xFFF97316)),
            Triple("Z5 PEAK", "${(maxHr * 0.90f).roundToInt()}+", cardio.zone5Min to Color(0xFFEF4444))
        )
        val totalZoneMin = cardio.totalZoneMin.coerceAtLeast(1)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(c.bgPill)
                .border(1.dp, c.borderSubtle, RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("TODAY'S HR ZONES", fontFamily = GeistMono, fontWeight = FontWeight.SemiBold, fontSize = 10.5.sp, letterSpacing = 0.6.sp, color = c.textSecondary)
                Text("${cardio.totalZoneMin}M TOTAL", fontFamily = GeistMono, fontSize = 10.sp, color = c.textTertiary)
            }
            Row(Modifier.fillMaxWidth()) {
                Text("ZONE", fontFamily = GeistMono, fontSize = 9.5.sp, color = c.textTertiary, modifier = Modifier.weight(1.3f))
                Text("BPM", fontFamily = GeistMono, fontSize = 9.5.sp, color = c.textTertiary, textAlign = TextAlign.Center, modifier = Modifier.weight(0.9f))
                Text("TIME", fontFamily = GeistMono, fontSize = 9.5.sp, color = c.textTertiary, textAlign = TextAlign.End, modifier = Modifier.weight(0.8f))
            }
            HorizontalDivider(color = c.borderSubtle)
            zoneRows.forEach { (name, range, pair) ->
                val (mins, col) = pair
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1.3f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.size(6.dp).clip(CircleShape).background(col))
                            Text(name, fontFamily = GeistMono, fontWeight = FontWeight.Medium, fontSize = 11.sp, color = c.textPrimary)
                        }
                        Text(range, fontFamily = GeistMono, fontSize = 11.sp, color = c.textSecondary, textAlign = TextAlign.Center, modifier = Modifier.weight(0.9f))
                        Text("${mins}m", fontFamily = GeistMono, fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp, color = if (mins > 0) col else c.textTertiary, textAlign = TextAlign.End, modifier = Modifier.weight(0.8f))
                    }
                    DotMatrixBar(
                        progress = if (cardio.totalZoneMin > 0) (mins.toFloat() / totalZoneMin).coerceIn(0f, 1f) else 0f,
                        color = col,
                        columns = 24,
                        rows = 1,
                        height = 5.dp
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(c.textPrimary)
                .clickable(enabled = !isMeasuringHrr) {
                    onMeasureHrr()
                    onDismiss()
                }
                .padding(vertical = 13.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (isMeasuringHrr) "MEASURING 1M HRR COOLDOWN…" else "START 1M HRR COOLDOWN CHECK (~60S)",
                fontFamily = GeistMono,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.5.sp,
                letterSpacing = 0.5.sp,
                color = c.bgCanvas
            )
        }

        MetricExplainerCard(
            items = listOf(
                "CARDIO LOAD (TRIMP)" to "Weights your minutes in Zones 1–5 by intensity (Zone 4–5 count much more per minute than Zone 1). Acute 7d vs. Chronic 28d shows whether you're Building, Maintaining, Productive, or Overreaching.",
                "HR ZONES 1–5" to "Calculated from your age-based Max HR ($maxHr bpm). Z1–Z2 build aerobic base and recovery; Z3 is tempo; Z4–Z5 are threshold and peak.",
                "HRR (1 MIN)" to "Heart Rate Recovery measures how many BPM your heart drops in 60 seconds right after stopping exercise. A drop of 20+ bpm is solid; 30+ bpm signals strong cardiovascular recovery.",
                "EST. VO₂ MAX" to "Estimated from your Max HR to Resting HR ratio (Uth formula). Useful for tracking long-term aerobic trends, though not a lab VO₂ test."
            )
        )
    }
}

@Composable
fun WorkoutDetailPopout(
    workout: ExternalWorkoutSession,
    settings: BanditSettings,
    onDismiss: () -> Unit
) {
    val c = LocalBanditColors.current
    val zone = remember { ZoneId.systemDefault() }
    val dateFmt = remember { DateTimeFormatter.ofPattern("EEE d MMM") }
    val timeFmt = remember { DateTimeFormatter.ofPattern("HH:mm") }
    val startZdt = workout.startTime.atZone(zone)
    val endZdt = workout.endTime.atZone(zone)
    val maxHr = settings.maxHrBpm.coerceIn(130, 220)

    val z1Col = Color(0xFF38BDF8)
    val z2Col = Color(0xFF22C55E)
    val z3Col = Color(0xFFF59E0B)
    val z4Col = Color(0xFFF97316)
    val z5Col = Color(0xFFEF4444)

    val totalZoneMin = (workout.zone1Min + workout.zone2Min + workout.zone3Min + workout.zone4Min + workout.zone5Min).coerceAtLeast(1)
    val loadProg = (workout.cardioLoad / 100f).coerceIn(0f, 1f)

    BanditBottomSheetPopout(
        title = workout.title,
        subtitle = "${startZdt.format(dateFmt)} · ${startZdt.format(timeFmt)}–${endZdt.format(timeFmt)} · ${workout.sourceLabel}",
        heroTint = if (workout.isFromBandit) c.accentVitals else c.accentGoogle,
        onDismiss = onDismiss
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            BevelRingGauge(
                label = "",
                valueText = "${workout.cardioLoad}",
                subtitleInside = "LOAD · ${workout.durationMinutes}M",
                progress = loadProg,
                startColor = if (workout.isFromBandit) c.accentVitals else c.accentGoogle,
                endColor = c.accentActivity,
                size = 132.dp,
                strokeWidth = 10.dp
            )
        }

        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StageStatTile(
                label = "Avg HR",
                value = workout.avgHrBpm?.let { "$it" } ?: "—",
                pct = "bpm",
                color = c.accentGoogle,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            StageStatTile(
                label = "Max HR",
                value = workout.maxHrBpm?.let { "$it" } ?: "—",
                pct = "${workout.hrSampleCount} pts",
                color = c.accentActivity,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            StageStatTile(
                label = "HRR 1m",
                value = workout.hrr1MinDrop?.let { "−$it" } ?: "—",
                pct = if (workout.hrr1MinDrop != null) "bpm drop" else "no tail",
                color = c.accentVitals,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
        }

        // Zone 1-5 Breakdown Table for this Workout
        val rows = listOf(
            Triple("Z1 RECOVERY", "${(maxHr * 0.50f).roundToInt()}–${(maxHr * 0.60f).roundToInt()}", workout.zone1Min to z1Col),
            Triple("Z2 AEROBIC", "${(maxHr * 0.60f).roundToInt()}–${(maxHr * 0.70f).roundToInt()}", workout.zone2Min to z2Col),
            Triple("Z3 TEMPO", "${(maxHr * 0.70f).roundToInt()}–${(maxHr * 0.80f).roundToInt()}", workout.zone3Min to z3Col),
            Triple("Z4 THRESHOLD", "${(maxHr * 0.80f).roundToInt()}–${(maxHr * 0.90f).roundToInt()}", workout.zone4Min to z4Col),
            Triple("Z5 PEAK", "${(maxHr * 0.90f).roundToInt()}+", workout.zone5Min to z5Col)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(c.bgPill)
                .border(1.dp, c.borderSubtle, RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("WORKOUT HR ZONES", fontFamily = GeistMono, fontWeight = FontWeight.SemiBold, fontSize = 10.5.sp, letterSpacing = 0.6.sp, color = c.textSecondary)
                Text("${workout.durationMinutes}M SESSION", fontFamily = GeistMono, fontSize = 10.sp, color = c.textTertiary)
            }
            Row(Modifier.fillMaxWidth()) {
                Text("ZONE", fontFamily = GeistMono, fontSize = 9.5.sp, color = c.textTertiary, modifier = Modifier.weight(1.3f))
                Text("BPM", fontFamily = GeistMono, fontSize = 9.5.sp, color = c.textTertiary, textAlign = TextAlign.Center, modifier = Modifier.weight(0.9f))
                Text("TIME", fontFamily = GeistMono, fontSize = 9.5.sp, color = c.textTertiary, textAlign = TextAlign.End, modifier = Modifier.weight(0.9f))
            }
            HorizontalDivider(color = c.borderSubtle)
            rows.forEach { (name, range, pair) ->
                val (mins, col) = pair
                val pct = if (workout.hrSampleCount > 0) (mins * 100 / totalZoneMin) else 0
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1.3f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.size(6.dp).clip(CircleShape).background(col))
                            Text(name, fontFamily = GeistMono, fontWeight = FontWeight.Medium, fontSize = 11.sp, color = c.textPrimary)
                        }
                        Text(range, fontFamily = GeistMono, fontSize = 11.sp, color = c.textSecondary, textAlign = TextAlign.Center, modifier = Modifier.weight(0.9f))
                        Text(
                            text = if (mins > 0) "${mins}m ($pct%)" else "0m",
                            fontFamily = GeistMono,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp,
                            color = if (mins > 0) col else c.textTertiary,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(0.9f)
                        )
                    }
                    DotMatrixBar(
                        progress = if (workout.hrSampleCount > 0) (mins.toFloat() / totalZoneMin).coerceIn(0f, 1f) else 0f,
                        color = col,
                        columns = 24,
                        rows = 1,
                        height = 5.dp
                    )
                }
            }
        }

        MetricExplainerCard(
            items = listOf(
                "READ-ONLY IMPORT" to "External workouts from ${workout.sourceLabel} are read via Health Connect and merged with ring HR (deduplicated at 60s) so Bandit never creates duplicate workouts.",
                "SESSION LOAD" to "TRIMP load estimates the cardiovascular strain of this specific workout from time spent in each HR zone.",
                "AUTO 1M HRR" to "If dense post-workout HR is available in Health Connect, Bandit calculates your 1-minute cooldown drop automatically."
            )
        )
    }
}

@Composable
fun SleepDebtDetailPopout(
    live: RingLiveData,
    settings: BanditSettings,
    trends: List<DailyTrendPoint>,
    onDismiss: () -> Unit
) {
    val c = LocalBanditColors.current
    val goalMin = settings.sleepGoalMinutes.coerceIn(300, 600)
    val todayIso = remember { LocalDate.now().toString() }
    val dayFmt = remember { DateTimeFormatter.ofPattern("EEE d MMM") }
    val shortFmt = remember { DateTimeFormatter.ofPattern("EEE") }

    val nights = remember(trends, live.sleepBlocks.size, todayIso) {
        val past = trends
            .filter { it.dateIso != todayIso && it.sleepMinutes > 0 }
            .sortedBy { it.dateIso }
            .takeLast(6)
            .map { pt ->
                val d = runCatching { LocalDate.parse(pt.dateIso) }.getOrNull()
                Triple(d?.format(dayFmt)?.uppercase() ?: pt.dateIso, d?.format(shortFmt)?.uppercase() ?: pt.dateIso.takeLast(2), pt.sleepMinutes)
            }
        val todayMin = BanditSleepEngine.asleepMinutes(BanditSleepEngine.resolveOvernightSleep(live.sleepBlocks, live.stepBlocks, live.storedHrTimed, LocalDate.now(), ZoneId.systemDefault(), settings.confirmedSleepWindowFor()))
        if (todayMin > 0) {
            past + Triple("LAST NIGHT", "NOW", todayMin)
        } else past
    }

    val avgMin = if (nights.isNotEmpty()) nights.map { it.third }.average().roundToInt() else 0
    val debtMin = nights.sumOf { (goalMin - it.third).coerceAtLeast(0) }
    val avgPct = if (goalMin > 0) ((avgMin * 100f) / goalMin).roundToInt().coerceIn(0, 100) else 0
    val maxBarMin = maxOf(goalMin, nights.maxOfOrNull { it.third } ?: goalMin, 480)
    var selectedIdx by remember { mutableStateOf<Int?>(null) }

    var barsVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { barsVisible = true }
    val barScale by animateFloatAsState(
        targetValue = if (barsVisible) 1f else 0f,
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "sleepDebtBarGrow"
    )

    BanditBottomSheetPopout(
        title = "Sleep Consistency & Debt",
        subtitle = "7-day sleep vs. ${goalMin / 60}h ${goalMin % 60}m nightly target",
        heroTint = c.accentSleep,
        onDismiss = onDismiss
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            BevelRingGauge(
                label = "",
                valueText = if (avgMin > 0) "${avgMin / 60}h ${avgMin % 60}m" else "—",
                subtitleInside = if (avgMin > 0) "$avgPct% OF GOAL" else "NO LOGS YET",
                progress = avgPct / 100f,
                startColor = Color(0xFF818CF8),
                endColor = Color(0xFF4F46E5),
                size = 132.dp,
                strokeWidth = 10.dp
            )
        }

        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StageStatTile("7d Avg", if (avgMin > 0) "${avgMin / 60}h ${avgMin % 60}m" else "—", "${nights.size} nights", c.accentSleep, Modifier.weight(1f).fillMaxHeight())
            StageStatTile("Target", "${goalMin / 60}h ${goalMin % 60}m", "nightly", c.accentGoogle, Modifier.weight(1f).fillMaxHeight())
            StageStatTile("7d Debt", if (nights.isNotEmpty()) "${debtMin / 60}h ${debtMin % 60}m" else "—", if (debtMin > 120) "catch up" else "on track", if (debtMin > 120) c.accentActivity else c.accentVitals, Modifier.weight(1f).fillMaxHeight())
        }

        if (nights.isNotEmpty()) {
            val activeIdx = selectedIdx?.takeIf { it in nights.indices } ?: nights.lastIndex
            val activeNight = nights[activeIdx]
            val activeDelta = activeNight.third - goalMin
            val deltaStr = if (activeDelta >= 0) "+${activeDelta}m" else "${activeDelta}m"

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.bgPill)
                    .border(1.dp, c.borderSubtle, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("NIGHTLY SLEEP", fontFamily = GeistMono, fontWeight = FontWeight.SemiBold, fontSize = 10.5.sp, letterSpacing = 0.6.sp, color = c.textSecondary)
                    Text(
                        text = "${activeNight.first} // ${activeNight.third / 60}H ${activeNight.third % 60}M ($deltaStr)",
                        fontFamily = GeistMono,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp,
                        color = c.accentSleep
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth().height(74.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxHeight(),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.End
                    ) {
                        Text("${maxBarMin / 60}h", fontFamily = GeistMono, fontSize = 9.sp, color = c.textTertiary)
                        Text("${maxBarMin / 120}h", fontFamily = GeistMono, fontSize = 9.sp, color = c.textTertiary)
                        Text("0h", fontFamily = GeistMono, fontSize = 9.sp, color = c.textTertiary)
                    }

                    Row(
                        modifier = Modifier.weight(1f).fillMaxHeight().fillMaxHeight(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        nights.forEachIndexed { idx, (_, _, mins) ->
                            val rawFrac = (mins.toFloat() / maxBarMin).coerceIn(0.12f, 1f)
                            val animFrac = (rawFrac * barScale).coerceAtLeast(0.08f)
                            val isSel = idx == activeIdx
                            val metGoal = mins >= goalMin
                            val barCol = if (metGoal) c.accentVitals else c.accentSleep
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(animFrac)
                                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                    .background(if (isSel) barCol else barCol.copy(alpha = 0.48f))
                                    .clickable { selectedIdx = idx }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 24.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    nights.forEach { (_, shortLbl, _) ->
                        Text(shortLbl, fontFamily = GeistMono, fontSize = 9.5.sp, color = c.textTertiary)
                    }
                }
            }

            // 7-Day Sleep Log Table
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.bgPill)
                    .border(1.dp, c.borderSubtle, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("7-DAY SLEEP LOG", fontFamily = GeistMono, fontWeight = FontWeight.SemiBold, fontSize = 10.5.sp, letterSpacing = 0.6.sp, color = c.textSecondary)
                Row(Modifier.fillMaxWidth()) {
                    Text("NIGHT", fontFamily = GeistMono, fontSize = 9.5.sp, color = c.textTertiary, modifier = Modifier.weight(1.3f))
                    Text("DURATION", fontFamily = GeistMono, fontSize = 9.5.sp, color = c.textTertiary, textAlign = TextAlign.Center, modifier = Modifier.weight(0.9f))
                    Text("VS GOAL", fontFamily = GeistMono, fontSize = 9.5.sp, color = c.textTertiary, textAlign = TextAlign.End, modifier = Modifier.weight(0.8f))
                }
                HorizontalDivider(color = c.borderSubtle)
                nights.indices.reversed().forEach { idx ->
                    val (lbl, _, mins) = nights[idx]
                    val diff = mins - goalMin
                    val isSel = idx == activeIdx
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSel) c.bgCard else Color.Transparent)
                            .clickable { selectedIdx = idx }
                            .padding(horizontal = 6.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(lbl, fontFamily = GeistMono, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal, fontSize = 11.sp, color = c.textPrimary, modifier = Modifier.weight(1.3f))
                        Text("${mins / 60}h ${mins % 60}m", fontFamily = GeistMono, fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp, color = c.textPrimary, textAlign = TextAlign.Center, modifier = Modifier.weight(0.9f))
                        Text(
                            text = if (diff >= 0) "+${diff}m" else "${diff}m",
                            fontFamily = GeistMono,
                            fontSize = 11.sp,
                            color = if (diff >= 0) c.accentVitals else c.accentActivity,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(0.8f)
                        )
                    }
                }
            }
        }

        MetricExplainerCard(
            items = listOf(
                "7-DAY SLEEP DEBT" to "Total shortfall below your nightly sleep target across the last 7 logged nights. Keeping debt under 2 hours supports stronger heart rate recovery and daytime energy.",
                "SLEEP CONSISTENCY" to "Tracked automatically whenever you wear your ring overnight. Edit your nightly sleep goal in Settings."
            )
        )
    }
}


@Composable
fun Spo2DetailPopout(
    live: RingLiveData,
    settings: BanditSettings,
    onMeasureSpo2: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalBanditColors.current
    val spo2 = live.spo2Percent
    val statusText = when {
        spo2 == null -> "NO READING"
        spo2 >= 95 -> "NORMAL"
        spo2 >= 92 -> "WATCH"
        else -> "LOW"
    }
    val statusColor = when {
        spo2 == null -> c.textTertiary
        spo2 >= 95 -> c.accentVitals
        spo2 >= 92 -> c.accentActivity
        else -> Color(0xFFEF4444)
    }
    val progress = if (spo2 != null) ((spo2 - 80f) / 20f).coerceIn(0.05f, 1f) else 0f

    BanditBottomSheetPopout(
        title = "Blood Oxygen (SpO₂)",
        subtitle = if (settings.autoSpo2Enabled) "Auto while still (4h night / 6h day) · Live ~40s" else "On-demand optical scan · ~40s · rest flat",
        heroTint = c.accentGoogle,
        onDismiss = onDismiss
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            BevelRingGauge(
                label = "",
                valueText = spo2?.let { "$it%" } ?: "—",
                subtitleInside = statusText,
                progress = progress,
                startColor = c.accentGoogle,
                endColor = statusColor,
                size = 132.dp,
                strokeWidth = 10.dp
            )
        }

        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StageStatTile(
                label = "Latest",
                value = spo2?.let { "$it%" } ?: "—",
                pct = statusText.lowercase(),
                color = statusColor,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            StageStatTile(
                label = "Auto-Scan",
                value = if (settings.autoSpo2Enabled) "ON" else "OFF",
                pct = if (settings.autoSpo2Enabled) "4h/6h still" else "manual only",
                color = if (settings.autoSpo2Enabled) c.accentVitals else c.textTertiary,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            StageStatTile(
                label = "Typical",
                value = "95–100%",
                pct = "sea level",
                color = c.accentGoogle,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
        }

        // Reference Scale Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(c.bgPill)
                .border(1.dp, c.borderSubtle, RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("SPO₂ REFERENCE SCALE", fontFamily = GeistMono, fontWeight = FontWeight.SemiBold, fontSize = 10.5.sp, letterSpacing = 0.6.sp, color = c.textSecondary)
                Text(spo2?.let { "CURRENT // $it%" } ?: "AWAITING SCAN", fontFamily = GeistMono, fontWeight = FontWeight.SemiBold, fontSize = 10.sp, color = statusColor)
            }
            DotMatrixBar(progress = progress, color = statusColor, columns = 28, rows = 2, height = 12.dp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("<92% LOW", fontFamily = GeistMono, fontSize = 9.5.sp, color = Color(0xFFEF4444))
                Text("92–94% WATCH", fontFamily = GeistMono, fontSize = 9.5.sp, color = c.accentActivity)
                Text("95–100% NORMAL", fontFamily = GeistMono, fontSize = 9.5.sp, color = c.accentVitals)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(c.textPrimary)
                .clickable {
                    onMeasureSpo2()
                    onDismiss()
                }
                .padding(vertical = 13.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (live.measuringSpo2) "STOP LIVE SPO₂ SCAN" else "START LIVE SPO₂ CHECK (~40S · REST FLAT)",
                fontFamily = GeistMono,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.5.sp,
                letterSpacing = 0.5.sp,
                color = c.bgCanvas
            )
        }

        MetricExplainerCard(
            items = listOf(
                "BLOOD OXYGEN (SPO₂)" to "Measures the percentage of oxygen-carrying hemoglobin in your capillary blood using the ring's red & infrared optical LEDs.",
                "AUTO-SPO₂ WHILE STILL" to "When enabled in Settings, Bandit runs a quiet ~40s scan while you're still (every 4h overnight, 6h daytime) if ring battery is at least 20%.",
                "GETTING CLEAN READINGS" to "Rest your hand flat and stay still during the 40-second scan. Cold fingers or movement can cause temporarily lower readings."
            )
        )
    }
}
