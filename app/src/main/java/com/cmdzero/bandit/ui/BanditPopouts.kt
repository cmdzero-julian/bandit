package com.cmdzero.bandit.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cmdzero.bandit.ble.JRingProtocol
import com.cmdzero.bandit.ble.RingLiveData
import com.cmdzero.bandit.ble.SleepStageSample
import com.cmdzero.bandit.data.BanditSettings
import com.cmdzero.bandit.data.DailyTrendPoint
import com.cmdzero.bandit.health.CalorieCalculator
import com.cmdzero.bandit.ui.theme.GeistMono
import com.cmdzero.bandit.ui.theme.GeistSans
import com.cmdzero.bandit.ui.theme.LocalBanditColors
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class TodayPopout { NONE, COMPARE, SLEEP, HEART_RATE, ACTIVITY }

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
    val fmt = remember { DateTimeFormatter.ofPattern("EEE d MMM") }
    val dateLabel = if (isToday) "Today · ${selectedDate.format(fmt)}" else selectedDate.format(fmt)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Date stepper pill
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(c.bgCard)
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
                    fontFamily = GeistSans,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = c.textPrimary
                )
                if (!isToday) {
                    Text(
                        text = "Tap to return to Today",
                        fontFamily = GeistSans,
                        fontSize = 10.sp,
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
                .clickable(onClick = onOpenCompare)
                .padding(horizontal = 12.dp, vertical = 11.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(Icons.Rounded.CompareArrows, contentDescription = "Compare days", tint = c.accentGoogle, modifier = Modifier.size(16.dp))
                Text("Compare", fontFamily = GeistSans, fontWeight = FontWeight.Medium, fontSize = 12.sp, color = c.textPrimary)
            }
        }

        // Quick Pull Ring button
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(if (isPullingRing) c.accentGoogle.copy(alpha = 0.2f) else c.bgCard)
                .clickable(enabled = !isPullingRing, onClick = onPullRing),
            contentAlignment = Alignment.Center
        ) {
            if (isPullingRing) {
                Text("···", fontFamily = GeistMono, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = c.accentGoogle)
            } else {
                Icon(Icons.Rounded.Refresh, contentDescription = "Pull from ring", tint = c.textPrimary, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
fun BanditBottomSheetPopout(
    title: String,
    subtitle: String,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit
) {
    val c = LocalBanditColors.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.52f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.BottomCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(c.bgCard)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Drag handle
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(38.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(c.textTertiary.copy(alpha = 0.4f))
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(title, fontFamily = GeistSans, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = c.textPrimary)
                        Text(subtitle, fontFamily = GeistSans, fontSize = 12.sp, color = c.textSecondary)
                    }
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(c.bgPill)
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = c.textPrimary, modifier = Modifier.size(16.dp))
                    }
                }

                content()
                Spacer(Modifier.height(6.dp))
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
    var mode by remember { mutableStateOf("prev") } // "prev" or "avg"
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
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("prev" to "Previous Day", "avg" to "7-Day Average").forEach { (key, label) ->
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
                        fontFamily = GeistSans,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp,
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
            CompareMetricRow(
                label = "Steps",
                currentVal = selectedPoint.steps,
                baseVal = baseline.steps,
                format = { String.format("%,d", it) },
                higherIsBetter = true,
                accent = c.accentActivity
            )
            CompareMetricRow(
                label = "Sleep",
                currentVal = selectedPoint.sleepMinutes,
                baseVal = baseline.sleepMinutes,
                format = { if (it > 0) "${it / 60}h ${it % 60}m" else "—" },
                higherIsBetter = true,
                accent = c.accentSleep
            )
            CompareMetricRow(
                label = "Active Burn",
                currentVal = selectedPoint.calories,
                baseVal = baseline.calories,
                format = { "$it kcal" },
                higherIsBetter = true,
                accent = c.accentActivity
            )
            CompareMetricRow(
                label = "Resting HR",
                currentVal = selectedPoint.rhrBpm,
                baseVal = baseline.rhrBpm,
                format = { if (it > 0) "$it bpm" else "—" },
                higherIsBetter = false,
                accent = c.accentVitals
            )
            CompareMetricRow(
                label = "Readiness",
                currentVal = selectedPoint.readinessScore,
                baseVal = baseline.readinessScore,
                format = { if (it > 0) "$it%" else "—" },
                higherIsBetter = true,
                accent = c.accentGoogle
            )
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
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontFamily = GeistSans, fontWeight = FontWeight.Medium, fontSize = 13.sp, color = c.textPrimary)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(format(currentVal), fontFamily = GeistMono, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = c.textPrimary)
                Text(
                    text = deltaText,
                    fontFamily = GeistMono,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    color = deltaColor
                )
            }
        }
        // Current day bar
        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(c.bgCard)) {
            Box(Modifier.fillMaxWidth(curFrac).fillMaxHeight().clip(CircleShape).background(accent))
        }
        // Baseline bar
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(c.bgCard)) {
                Box(Modifier.fillMaxWidth(baseFrac).fillMaxHeight().clip(CircleShape).background(c.textTertiary.copy(alpha = 0.5f)))
            }
            Text("vs ${format(baseVal)}", fontFamily = GeistMono, fontSize = 10.sp, color = c.textTertiary)
        }
    }
}

@Composable
fun SleepDetailPopout(
    live: RingLiveData,
    selectedPoint: DailyTrendPoint,
    isToday: Boolean,
    sleepGoalMinutes: Int,
    onDismiss: () -> Unit
) {
    val c = LocalBanditColors.current
    val totalMin = if (isToday) live.sleepBlocks.size * 15 else selectedPoint.sleepMinutes
    val deepMin = if (isToday) live.sleepBlocks.sumOf { b -> b.samples.count { it == SleepStageSample.DEEP } } else selectedPoint.deepMinutes
    val remMin = if (isToday) live.sleepBlocks.sumOf { b -> b.samples.count { it == SleepStageSample.REM } } else selectedPoint.remMinutes
    val lightMin = (totalMin - deepMin - remMin).coerceAtLeast(0)
    val goalPct = if (sleepGoalMinutes > 0) ((totalMin * 100f) / sleepGoalMinutes).toInt().coerceIn(0, 150) else 0

    BanditBottomSheetPopout(
        title = "Sleep Breakdown",
        subtitle = if (totalMin > 0) "${totalMin / 60}h ${totalMin % 60}m · $goalPct% of ${sleepGoalMinutes / 60}h ${sleepGoalMinutes % 60}m goal" else "No sleep blocks recorded",
        onDismiss = onDismiss
    ) {
        if (totalMin > 0) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StageStatTile("Deep", "${deepMin}m", "${(deepMin * 100 / totalMin)}%", Color(0xFF6366F1), Modifier.weight(1f))
                StageStatTile("~REM", "${remMin}m", "${(remMin * 100 / totalMin)}%", Color(0xFF38BDF8), Modifier.weight(1f))
                StageStatTile("Light", "${lightMin}m", "${(lightMin * 100 / totalMin)}%", Color(0xFFA5B4FC), Modifier.weight(1f))
            }

            if (isToday && live.sleepBlocks.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(c.bgPill)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("15-Min Hypnogram", fontFamily = GeistSans, fontWeight = FontWeight.Medium, fontSize = 12.sp, color = c.textSecondary)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        live.sleepBlocks.forEach { block ->
                            val dominant = when {
                                block.samples.count { it == SleepStageSample.DEEP } >= 6 -> SleepStageSample.DEEP
                                block.samples.count { it == SleepStageSample.REM } >= 6 -> SleepStageSample.REM
                                block.samples.count { it == SleepStageSample.LIGHT } >= 6 -> SleepStageSample.LIGHT
                                else -> SleepStageSample.AWAKE
                            }
                            val (hFrac, col) = when (dominant) {
                                SleepStageSample.DEEP -> 1.0f to Color(0xFF6366F1)
                                SleepStageSample.REM -> 0.72f to Color(0xFF38BDF8)
                                SleepStageSample.LIGHT -> 0.48f to Color(0xFFA5B4FC)
                                SleepStageSample.AWAKE -> 0.22f to c.accentActivity
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(hFrac)
                                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                    .background(col)
                            )
                        }
                    }
                    Text(
                        text = "~REM is estimated from LIGHT stillness blocks + 10m overnight HR elevation & sleep-cycle timing.",
                        fontFamily = GeistSans,
                        fontSize = 11.sp,
                        color = c.textTertiary
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.bgPill)
                    .padding(16.dp)
            ) {
                Text(
                    text = "Wear the ring overnight and pull in the morning to see Deep, ~REM, and Light sleep stages.",
                    fontFamily = GeistSans,
                    fontSize = 12.sp,
                    color = c.textSecondary
                )
            }
        }
    }
}

@Composable
private fun StageStatTile(label: String, value: String, pct: String, color: Color, modifier: Modifier) {
    val c = LocalBanditColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(c.bgPill)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(color))
            Text(label, fontFamily = GeistSans, fontSize = 11.sp, color = c.textSecondary)
        }
        Text(value, fontFamily = GeistMono, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = c.textPrimary)
        Text(pct, fontFamily = GeistMono, fontSize = 11.sp, color = c.textTertiary)
    }
}

@Composable
fun HeartRateDetailPopout(
    live: RingLiveData,
    settings: BanditSettings,
    recovery: RecoveryBreakdown,
    onMeasureHr: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalBanditColors.current
    val samples = (if (live.storedHrHistory.isNotEmpty()) live.storedHrHistory else live.hrHistory).filter { it in 35..220 }
    val minHr = samples.minOrNull()
    val maxHr = samples.maxOrNull()
    val avgHr = if (samples.isNotEmpty()) samples.average().toInt() else null

    BanditBottomSheetPopout(
        title = "Heart Rate & Zones",
        subtitle = "10m Auto-HR · Max HR ${settings.maxHrBpm} bpm",
        onDismiss = onDismiss
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StageStatTile("Latest", live.heartRateBpm?.let { "$it" } ?: "—", "bpm", c.accentVitals, Modifier.weight(1f))
            StageStatTile("Resting", recovery.rhrBpm?.let { "$it" } ?: "—", recovery.rhrBaseline7d?.let { "7d $it" } ?: "baseline", c.accentGoogle, Modifier.weight(1f))
            StageStatTile("Range", if (minHr != null && maxHr != null) "$minHr–$maxHr" else "—", avgHr?.let { "avg $it" } ?: "—", c.accentActivity, Modifier.weight(1f))
        }

        if (samples.size >= 2) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.bgPill)
                    .padding(14.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxWidth().height(72.dp)) {
                    val lo = (samples.minOrNull() ?: 50) - 4
                    val hi = (samples.maxOrNull() ?: 100) + 4
                    val span = (hi - lo).coerceAtLeast(10).toFloat()
                    val stepX = size.width / (samples.size - 1).coerceAtLeast(1)
                    val path = Path()
                    samples.forEachIndexed { idx, v ->
                        val x = idx * stepX
                        val y = size.height - ((v - lo) / span) * size.height
                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(path, color = c.accentVitals, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
                    val lastX = (samples.size - 1) * stepX
                    val lastY = size.height - ((samples.last() - lo) / span) * size.height
                    drawCircle(c.accentVitals, radius = 4.5.dp.toPx(), center = Offset(lastX, lastY))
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
                .padding(vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (live.measuringHr) "Stop Live HR Scan" else "Start Live HR Scan",
                fontFamily = GeistSans,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                color = c.bgCanvas
            )
        }
    }
}

@Composable
fun ActivityDetailPopout(
    live: RingLiveData,
    settings: BanditSettings,
    selectedPoint: DailyTrendPoint,
    isToday: Boolean,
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
    val distMeters = if (isToday) live.distanceMeters else (steps * 0.72).toInt()
    val distLabel = if (settings.metricUnits) {
        String.format("%.2f km", distMeters / 1000f)
    } else {
        String.format("%.2f mi", (distMeters / 1000f) * 0.621371f)
    }
    val goalPct = ((steps * 100f) / 8000f).toInt().coerceIn(0, 200)

    // Aggregate 15-minute 0x10 step blocks into 24 hourly buckets for the selected date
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

    BanditBottomSheetPopout(
        title = "Activity & Active Burn",
        subtitle = "$goalPct% of 8,000 daily step goal",
        onDismiss = onDismiss
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StageStatTile("Steps", String.format("%,d", steps), distLabel, c.accentActivity, Modifier.weight(1f))
            StageStatTile("Active", "$activeCals", "kcal", c.accentVitals, Modifier.weight(1f))
            StageStatTile("Est. Total", "${bmr + activeCals}", "incl. BMR", c.accentGoogle, Modifier.weight(1f))
        }

        if (maxHourly > 0) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.bgPill)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Hourly Steps (0x10)", fontFamily = GeistSans, fontWeight = FontWeight.Medium, fontSize = 12.sp, color = c.textSecondary)
                    if (peakHour != null) {
                        Text(
                            text = "Peak %02d:00 · %,d".format(peakHour, maxHourly),
                            fontFamily = GeistMono,
                            fontSize = 11.sp,
                            color = c.accentActivity
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    hourlySteps.forEachIndexed { hr, count ->
                        val frac = if (count > 0) (count.toFloat() / maxHourly).coerceIn(0.12f, 1f) else 0.05f
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(frac)
                                .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                .background(
                                    when {
                                        count == 0 -> c.bgCard
                                        hr == peakHour -> c.accentActivity
                                        else -> c.accentActivity.copy(alpha = 0.58f)
                                    }
                                )
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf("00", "06", "12", "18", "23").forEach { lbl ->
                        Text(lbl, fontFamily = GeistMono, fontSize = 10.sp, color = c.textTertiary)
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(c.bgPill)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Step Goal Progress", fontFamily = GeistSans, fontSize = 12.sp, color = c.textSecondary)
                Text("${String.format("%,d", steps)} / 8,000", fontFamily = GeistMono, fontSize = 12.sp, color = c.textPrimary)
            }
            Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(c.bgCard)) {
                Box(
                    Modifier
                        .fillMaxWidth((steps / 8000f).coerceIn(0.03f, 1f))
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(c.accentActivity)
                )
            }
            HorizontalDivider(color = c.borderSubtle, modifier = Modifier.padding(vertical = 4.dp))
            Text(
                text = "Active burn scales to your Body Profile (${settings.profileWeightKg} kg · BMR ~$bmr kcal/d) and Keytel HR bursts. Edit profile on the Ring tab.",
                fontFamily = GeistSans,
                fontSize = 11.sp,
                color = c.textTertiary
            )
        }
    }
}
