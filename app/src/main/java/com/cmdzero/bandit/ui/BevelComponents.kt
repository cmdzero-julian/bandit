package com.cmdzero.bandit.ui

import com.cmdzero.bandit.health.BanditSleepEngine
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import java.time.LocalTime
import com.cmdzero.bandit.ble.SleepStageSample
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cmdzero.bandit.ble.ConnectionState
import com.cmdzero.bandit.ble.JRingProtocol
import com.cmdzero.bandit.ble.RingLiveData
import com.cmdzero.bandit.data.BanditSettings
import com.cmdzero.bandit.health.BaselineAlertLevel
import com.cmdzero.bandit.health.BaselineMonitorSummary
import com.cmdzero.bandit.health.FullHealthAnalytics
import com.cmdzero.bandit.ui.theme.GeistMono
import com.cmdzero.bandit.ui.theme.GeistSans
import com.cmdzero.bandit.ui.theme.LocalBanditColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Subtle breathing status dot for live BLE / scanning indicators.
 */
@Composable
fun TerminalPulseDot(
    color: Color,
    active: Boolean = true,
    size: Dp = 7.dp
) {
    val alpha = if (active) {
        val transition = rememberInfiniteTransition(label = "pulseDot")
        val a by transition.animateFloat(
            initialValue = 0.42f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "dotAlpha"
        )
        a
    } else 0.6f

    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(color.copy(alpha = alpha))
    )
}

/**
 * Animated Dot-Matrix LED circular ring gauge inspired by RAD Weather's precision terminal style.
 * Smoothly sweeps LED dots into place on appear/update; renders dual concentric dot rings on large gauges.
 */
@Composable
fun BevelRingGauge(
    label: String,
    valueText: String,
    progress: Float,
    startColor: Color,
    endColor: Color,
    size: Dp = 88.dp,
    strokeWidth: Dp = 8.dp,
    subtitleInside: String? = null,
    onClick: (() -> Unit)? = null
) {
    val c = LocalBanditColors.current
    val animProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 720, easing = FastOutSlowInEasing),
        label = "ringGaugeSweep"
    )
    val unlitDot = if (c.isDark) Color(0x22FFFFFF) else Color(0x1C14181F)
    val innerBg = if (c.isDark) Color(0xFF0E1117) else Color(0xFFF3F1EA)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = if (onClick != null) {
            Modifier
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 4.dp, vertical = 4.dp)
        } else Modifier
    ) {
        if (label.isNotEmpty()) {
            Text(
                text = label.uppercase(),
                fontFamily = GeistMono,
                fontWeight = FontWeight.Medium,
                fontSize = 10.sp,
                letterSpacing = 0.8.sp,
                color = c.textSecondary
            )
            Spacer(Modifier.height(6.dp))
        }

        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(innerBg)
                .border(0.75.dp, c.borderSubtle, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(4.dp)) {
                val cx = this.size.width / 2f
                val cy = this.size.height / 2f
                val maxR = minOf(cx, cy)
                val isLarge = size >= 110.dp
                val outerDotCount = if (isLarge) 44 else 32
                val outerRadius = maxR - (if (isLarge) 4.dp.toPx() else 3.5.dp.toPx())
                val dotRadius = if (isLarge) 2.3.dp.toPx() else 1.85.dp.toPx()

                fun drawDotRing(count: Int, r: Float, dRad: Float, alphaScale: Float) {
                    val litCount = (count * animProgress).roundToInt().coerceIn(0, count)
                    for (i in 0 until count) {
                        val angleRad = (-90.0 + (360.0 / count) * i) * (PI / 180.0)
                        val x = cx + (r * cos(angleRad)).toFloat()
                        val y = cy + (r * sin(angleRad)).toFloat()
                        val lit = i < litCount
                        val col = if (lit) {
                            val frac = if (litCount > 1) i.toFloat() / (litCount - 1) else 0f
                            lerp(startColor, endColor, frac).copy(alpha = alphaScale)
                        } else {
                            unlitDot.copy(alpha = unlitDot.alpha * alphaScale)
                        }
                        drawCircle(color = col, radius = dRad, center = Offset(x, y))
                    }
                }

                drawDotRing(outerDotCount, outerRadius, dotRadius, 1f)
                if (isLarge) {
                    drawDotRing(36, outerRadius - 6.dp.toPx(), 1.8.dp.toPx(), 0.72f)
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = valueText,
                    fontFamily = GeistMono,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = if (size >= 110.dp) 25.sp else 17.sp,
                    letterSpacing = (-0.5).sp,
                    color = c.textPrimary
                )
                if (subtitleInside != null) {
                    Text(
                        text = subtitleInside.uppercase(),
                        fontFamily = GeistMono,
                        fontWeight = FontWeight.Medium,
                        fontSize = 9.5.sp,
                        letterSpacing = 0.6.sp,
                        color = c.textSecondary
                    )
                }
            }
        }
    }
}

/**
 * Animated 2-row dot-matrix horizontal LED bar (for Zone 1-3 cardio & Energy Bank).
 */
@Composable
fun DotMatrixBar(
    progress: Float,
    color: Color,
    columns: Int = 28,
    rows: Int = 2,
    height: Dp = 14.dp,
    modifier: Modifier = Modifier
) {
    val c = LocalBanditColors.current
    val animProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "dotBarFill"
    )
    val unlit = if (c.isDark) Color(0x1DFFFFFF) else Color(0x1814181F)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val gapX = 2.5.dp.toPx()
        val gapY = 2.dp.toPx()
        val cellW = ((size.width - gapX * (columns - 1)) / columns).coerceAtLeast(1.5f)
        val cellH = ((size.height - gapY * (rows - 1)) / rows).coerceAtLeast(1.5f)
        val corner = CornerRadius(1.2.dp.toPx(), 1.2.dp.toPx())
        val litCols = (columns * animProgress).roundToInt().coerceIn(0, columns)

        for (col in 0 until columns) {
            val isLit = col < litCols
            val cellColor = if (isLit) color else unlit
            val x = col * (cellW + gapX)
            for (row in 0 until rows) {
                val y = row * (cellH + gapY)
                drawRoundRect(
                    color = cellColor,
                    topLeft = Offset(x, y),
                    size = Size(cellW, cellH),
                    cornerRadius = corner
                )
            }
        }
    }
}

/**
 * Terminal-framed 01 // OVERVIEW 3-Ring Trio Card: Strain · Recovery · Sleep + COACHING.
 */
@Composable
fun BevelHeroTrioCard(
    live: RingLiveData,
    recovery: RecoveryBreakdown,
    overrideSleepMinutes: Int? = null,
    overrideSteps: Int? = null,
    confirmedSleepWindow: Pair<Long, Long>? = null,
    onOpenStrain: () -> Unit,
    onOpenRecovery: () -> Unit,
    onOpenSleep: () -> Unit
) {
    val c = LocalBanditColors.current
    val resolvedSleepBlocks = remember(live.sleepBlocks, live.stepBlocks, live.storedHrTimed, confirmedSleepWindow) {
        BanditSleepEngine.resolveOvernightSleep(
            ringSleepBlocks = live.sleepBlocks,
            stepBlocks = live.stepBlocks,
            storedHrTimed = live.storedHrTimed,
            confirmedWindow = confirmedSleepWindow
        )
    }
    val sleepMin = overrideSleepMinutes ?: BanditSleepEngine.asleepMinutes(resolvedSleepBlocks)
    val steps = overrideSteps ?: live.steps
    val defaultSlot = remember { currentCoachingSlot() }
    var selectedSlot by remember { mutableStateOf(defaultSlot) }
    val brief = remember(live, recovery, sleepMin, steps, resolvedSleepBlocks, selectedSlot) {
        buildCoachingBrief(selectedSlot, live, recovery, sleepMin, steps, resolvedSleepBlocks)
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = c.bgCard,
        border = BorderStroke(1.dp, c.borderSubtle)
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "01 // OVERVIEW",
                    fontFamily = GeistMono,
                    fontWeight = FontWeight.Medium,
                    fontSize = 10.5.sp,
                    letterSpacing = 0.8.sp,
                    color = c.textTertiary
                )
                Text(
                    text = "TAP RING FOR DETAIL",
                    fontFamily = GeistMono,
                    fontSize = 9.5.sp,
                    letterSpacing = 0.5.sp,
                    color = c.textTertiary
                )
            }

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                BevelRingGauge(
                    label = "Strain",
                    valueText = "${recovery.strainScore}%",
                    progress = recovery.strainScore / 100f,
                    startColor = Color(0xFFFBBF24),
                    endColor = Color(0xFFF97316),
                    onClick = onOpenStrain
                )
                BevelRingGauge(
                    label = "Recovery",
                    valueText = recovery.readinessScore?.let { "$it%" } ?: "—",
                    progress = (recovery.readinessScore ?: 0) / 100f,
                    startColor = Color(0xFF34D399),
                    endColor = Color(0xFF10B981),
                    onClick = onOpenRecovery
                )
                BevelRingGauge(
                    label = "Sleep",
                    valueText = recovery.sleepScore?.let { "$it%" } ?: "—",
                    progress = (recovery.sleepScore ?: 0) / 100f,
                    startColor = Color(0xFF818CF8),
                    endColor = Color(0xFF38BDF8),
                    onClick = onOpenSleep
                )
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = c.borderSubtle)
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "COACHING · ${selectedSlot.fullTitle}",
                    fontFamily = GeistMono,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.sp,
                    letterSpacing = 0.8.sp,
                    color = c.textTertiary
                )
                if (selectedSlot == defaultSlot) {
                    Text(
                        text = "NOW",
                        fontFamily = GeistMono,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 9.5.sp,
                        color = c.accentVitals
                    )
                }
            }
            Spacer(Modifier.height(8.dp))

            // 4 time-of-day check-in tabs (auto-selected by clock, tappable anytime)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CoachingSlot.entries.forEach { slot ->
                    val active = slot == selectedSlot
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) c.textPrimary else c.bgPill)
                            .clickable { selectedSlot = slot }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = slot.chipLabel,
                            fontFamily = GeistMono,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            fontSize = 10.sp,
                            color = if (active) c.bgCard else c.textSecondary
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Text(
                text = brief.headline,
                fontFamily = GeistSans,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = c.textPrimary
            )
            Spacer(Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                brief.lines.forEach { line ->
                    Text(
                        text = line,
                        fontFamily = GeistSans,
                        fontSize = 12.sp,
                        lineHeight = 17.5.sp,
                        color = c.textSecondary
                    )
                }
            }
            if (brief.nextCue.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.bgPill)
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = brief.nextCue,
                        fontFamily = GeistSans,
                        fontSize = 11.5.sp,
                        lineHeight = 16.5.sp,
                        color = c.textPrimary
                    )
                }
            }
        }
    }
}

private enum class CoachingSlot(val chipLabel: String, val fullTitle: String) {
    WAKE("WAKE", "MORNING BRIEF"),
    LUNCH("LUNCH", "MIDDAY CHECK-IN"),
    ARVO("ARVO", "AFTERNOON PULSE"),
    BED("BED", "BEFORE BED")
}

private data class CoachingBrief(
    val headline: String,
    val lines: List<String>,
    val nextCue: String
)

private fun currentCoachingSlot(): CoachingSlot {
    val now = LocalTime.now()
    val minOfDay = now.hour * 60 + now.minute
    return when {
        minOfDay in (5 * 60)..(11 * 60 + 29) -> CoachingSlot.WAKE
        minOfDay in (11 * 60 + 30)..(15 * 60 + 29) -> CoachingSlot.LUNCH
        minOfDay in (15 * 60 + 30)..(19 * 60 + 59) -> CoachingSlot.ARVO
        else -> CoachingSlot.BED
    }
}

private fun formatDur(min: Int): String = if (min <= 0) "—" else "${min / 60}h ${min % 60}m"

private fun buildCoachingBrief(
    slot: CoachingSlot,
    live: RingLiveData,
    recovery: RecoveryBreakdown,
    sleepMin: Int,
    steps: Int,
    sleepBlocks: List<com.cmdzero.bandit.ble.DecodedPacket.SleepBlock>
): CoachingBrief {
    if (live.connectionState != ConnectionState.CONNECTED && recovery.readinessScore == null && steps == 0 && sleepMin == 0) {
        return CoachingBrief(
            headline = "Waiting for your ring data.",
            lines = listOf("Connect your ring and pull a fresh sync to unlock morning, lunch, afternoon, and bedtime rundowns."),
            nextCue = "Tip: Leave Auto HR on 10m overnight so Bandit can map your sleep and resting baseline."
        )
    }

    val rd = recovery.readinessScore
    val sl = recovery.sleepScore
    val strain = recovery.strainScore
    val rhr = recovery.rhrBpm ?: live.restingHeartRateBpm
    val rhrBase = recovery.rhrBaseline7d
    val hrNow = live.heartRateBpm
    val spo2 = recovery.spo2Pct ?: live.spo2Percent
    val deepMin = sleepBlocks.sumOf { b -> b.samples.count { it == SleepStageSample.DEEP } }
    val remMin = sleepBlocks.sumOf { b -> b.samples.count { it == SleepStageSample.REM } }
    val deepPct = if (sleepMin > 0) ((deepMin * 100f) / sleepMin).roundToInt() else null
    val remPct = if (sleepMin > 0) ((remMin * 100f) / sleepMin).roundToInt() else null
    val stepsFmt = String.format("%,d", steps)

    val targetStrainRange = when {
        rd != null && rd >= 80 -> "55%–85%"
        rd != null && rd >= 65 -> "35%–60%"
        rd != null -> "15%–35%"
        else -> "35%–55%"
    }

    return when (slot) {
        CoachingSlot.WAKE -> {
            val headline = when {
                rd != null && rd >= 80 -> "Well recovered (${rd}%) — green light to push today."
                rd != null && rd >= 65 -> "Steady recovery (${rd}%) — good shape for a balanced day."
                rd != null -> "Lower recovery (${rd}%) — your body is asking for a lighter pace."
                sleepMin > 0 -> "Logged ${formatDur(sleepMin)} overnight — building your baseline."
                else -> "Ring is active — wear it tonight to unlock morning recovery reads."
            }
            val lines = mutableListOf<String>()
            if (sleepMin > 0) {
                val stageNote = buildString {
                    if (deepPct != null && remPct != null) {
                        append(" (${deepPct}% Deep, ${remPct}% REM)")
                    }
                }
                val qualityDesc = when {
                    sleepMin >= 450 -> "a solid full night that should keep energy steady"
                    sleepMin >= 360 -> "decent rest, though slightly under a full 7.5–8h recharge"
                    else -> "a shorter night, so expect a dip in focus or stamina later on"
                }
                lines += "Sleep: ${formatDur(sleepMin)}$stageNote — $qualityDesc."
            } else {
                lines += "Sleep: No overnight blocks recorded yet for today."
            }
            if (rhr != null) {
                val baseNote = when {
                    rhrBase != null && rhr <= rhrBase - 2 -> "$rhr bpm (${rhrBase - rhr} bpm below your 7-day avg of $rhrBase) — a strong sign your nervous system bounced back."
                    rhrBase != null && rhr >= rhrBase + 3 -> "$rhr bpm (${rhr - rhrBase} bpm above your 7-day avg of $rhrBase) — usually points to lingering fatigue, late food/drinks, or stress."
                    rhrBase != null -> "$rhr bpm, right on your 7-day baseline ($rhrBase bpm) — steady overnight recovery."
                    else -> "$rhr bpm resting baseline overnight."
                }
                val o2Note = spo2?.let { " Blood oxygen held at $it%." } ?: ""
                lines += "Heart: $baseNote$o2Note"
            }
            val cue = when {
                rd != null && rd >= 80 -> "Today's aim: Target $targetStrainRange Strain — great day for a hard run, futsal, or heavy session."
                rd != null && rd >= 65 -> "Today's aim: Target $targetStrainRange Strain — steady Zone 2 cardio or normal training fits best."
                else -> "Today's aim: Keep Strain around $targetStrainRange — easy walk, mobility, and hydrate early."
            }
            CoachingBrief(headline, lines, cue)
        }

        CoachingSlot.LUNCH -> {
            val paceWord = when {
                steps >= 4500 -> "ahead of pace"
                steps >= 2200 -> "right on track"
                else -> "on the quieter side"
            }
            val headline = "Midday check-in: $stepsFmt steps ($paceWord) · Strain $strain%."
            val lines = mutableListOf<String>()
            lines += "Activity: You've logged $stepsFmt steps and $strain% Strain so far against a $targetStrainRange daily target — " + when {
                strain >= 55 -> "you've already banked a big chunk of today's workload."
                steps >= 3500 -> "solid morning movement without burning through your reserves."
                else -> "plenty of room left in the tank for an afternoon walk or workout."
            }
            if (hrNow != null && rhr != null) {
                val diff = hrNow - rhr
                val hrMeaning = when {
                    diff <= 14 -> "calm and close to your $rhr bpm resting rate — low physiological stress right now."
                    diff <= 28 -> "normal active daytime range above your $rhr bpm resting baseline."
                    else -> "running noticeably above your $rhr bpm resting rate — could be recent movement, coffee, or midday stress."
                }
                lines += "Heart rate: Sitting at $hrNow bpm — $hrMeaning"
            } else if (hrNow != null) {
                lines += "Heart rate: Currently $hrNow bpm."
            }
            val cue = if (steps < 2500) {
                "Midday cue: A quick 15-minute walk after lunch will wake up circulation and lift your afternoon energy."
            } else {
                "Midday cue: Good momentum — refuel, hydrate, and keep steady energy into the afternoon."
            }
            CoachingBrief(headline, lines, cue)
        }

        CoachingSlot.ARVO -> {
            val headline = when {
                strain >= 70 -> "Big day already — Strain is at $strain% ($stepsFmt steps)."
                strain >= 40 -> "Solid afternoon progress — $strain% Strain and $stepsFmt steps."
                else -> "Light afternoon load ($strain% Strain · $stepsFmt steps) — room to move."
            }
            val lines = mutableListOf<String>()
            lines += "Load vs Recovery: With Recovery at ${rd?.let { "$it%" } ?: "—"} and Strain at $strain%, " + when {
                rd != null && rd < 65 && strain >= 50 -> "you've already pushed past your ideal gentle range — avoid stacking late high-intensity work."
                strain >= 70 -> "you've hit a strong training stimulus today; prioritise protein, water, and recovery from here."
                rd != null && rd >= 75 && strain < 45 -> "your body still has plenty of headroom for a proper afternoon workout or Zone 2–3 session."
                else -> "you're sitting comfortably inside a sustainable daily workload."
            }
            if (hrNow != null && rhr != null) {
                lines += "Vitals: Current HR is $hrNow bpm (resting baseline $rhr bpm)" +
                    (spo2?.let { " with SpO₂ at $it%." } ?: ".")
            }
            val cue = if (strain < 40 && (rd == null || rd >= 65)) {
                "Afternoon cue: Good window for a 25–45 min session or brisk walk before evening wind-down."
            } else {
                "Afternoon cue: Ease off hard intensity after 7 PM so your heart rate drops cleanly before bed."
            }
            CoachingBrief(headline, lines, cue)
        }

        CoachingSlot.BED -> {
            val headline = when {
                strain >= 65 -> "Day wrapped at $strain% Strain ($stepsFmt steps) — earned a deep recharge."
                steps >= 6000 -> "Balanced day ($stepsFmt steps · $strain% Strain) — time to wind down."
                else -> "Lower-strain day ($stepsFmt steps · $strain% Strain) — set up a clean night."
            }
            val lines = mutableListOf<String>()
            if (hrNow != null && rhr != null) {
                val diff = hrNow - rhr
                val windDown = when {
                    diff <= 10 -> "already close to your $rhr bpm resting rate — your body is shifting smoothly into sleep mode."
                    diff <= 20 -> "settling toward your $rhr bpm resting rate — a quiet 20–30 minutes will bring it down nicely."
                    else -> "still ${diff} bpm above your $rhr bpm resting rate — late meals, screens, or a late workout can keep it elevated."
                }
                lines += "Evening HR: $hrNow bpm — $windDown"
            }
            val sleepBankNote = when {
                sleepMin in 1..389 -> "You only got ${formatDur(sleepMin)} last night, so heading to bed 30–45 min earlier tonight will pay off tomorrow."
                sleepMin >= 450 -> "You came off a strong ${formatDur(sleepMin)} night — keeping a consistent bedtime protects your Deep & REM cycles."
                else -> "Keep the ring snug on your finger overnight so Bandit's HR + motion engine captures your full sleep."
            }
            lines += "Sleep outlook: $sleepBankNote"
            val batNote = live.batteryPercent?.let { if (it <= 25) " (Ring battery is $it% — top it up before bed!)" else "" } ?: ""
            val cue = "Before bed: Dim lights, skip late caffeine/heavy food, and aim for a consistent lights-out window.$batNote"
            CoachingBrief(headline, lines, cue)
        }
    }
}

/**
 * Terminal-framed 02 // ZONE 1–3 CARDIO Hero Card:
 * Dot-matrix Zone 1 (Recovery), Zone 2 (Aerobic Base), Zone 3 (Tempo) bars +
 * Cardio Load (TRIMP Acute/Chronic status), 1-min HRR, and Est. VO2 Max.
 */
@Composable
fun BevelZoneCardioHeroCard(
    analytics: FullHealthAnalytics,
    settings: BanditSettings,
    isMeasuringHrr: Boolean,
    onMeasureHrr: () -> Unit,
    onOpenHr: () -> Unit
) {
    val c = LocalBanditColors.current
    val cardio = analytics.cardio
    val z1Col = Color(0xFF38BDF8)
    val z2Col = Color(0xFF22C55E)
    val z3Col = Color(0xFFF59E0B)
    val z45Col = Color(0xFFEF4444)
    val z45 = cardio.zone4Min + cardio.zone5Min
    val maxZone = maxOf(cardio.zone1Min, cardio.zone2Min, cardio.zone3Min, z45, 30).toFloat()

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onOpenHr),
        shape = RoundedCornerShape(18.dp),
        color = c.bgCard,
        border = BorderStroke(1.dp, c.borderSubtle)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "02 // CARDIO ZONES",
                    fontFamily = GeistMono,
                    fontWeight = FontWeight.Medium,
                    fontSize = 10.5.sp,
                    letterSpacing = 0.8.sp,
                    color = c.textTertiary
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.bgPill)
                        .border(0.75.dp, c.borderSubtle, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "LOAD ${cardio.cardioLoadToday} · ${cardio.loadStatusLabel.uppercase()}",
                        fontFamily = GeistMono,
                        fontWeight = FontWeight.Medium,
                        fontSize = 9.5.sp,
                        color = c.textPrimary
                    )
                }
            }

            // Dot-matrix Zone 1–5 rows (unified with Synced Workouts)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TerminalZoneRow("Z1 RECOVERY", "50–60%", cardio.zone1Min, if (cardio.zone1Min > 0) (cardio.zone1Min / maxZone).coerceIn(0.06f, 1f) else 0f, z1Col)
                TerminalZoneRow("Z2 AEROBIC", "60–70%", cardio.zone2Min, if (cardio.zone2Min > 0) (cardio.zone2Min / maxZone).coerceIn(0.06f, 1f) else 0f, z2Col)
                TerminalZoneRow("Z3 TEMPO", "70–80%", cardio.zone3Min, if (cardio.zone3Min > 0) (cardio.zone3Min / maxZone).coerceIn(0.06f, 1f) else 0f, z3Col)
                TerminalZoneRow("Z4–5 PEAK", "80–100%", z45, if (z45 > 0) (z45 / maxZone).coerceIn(0.06f, 1f) else 0f, z45Col)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "ACTIVE ${cardio.totalZoneMin}M · MAX HR ${settings.maxHrBpm} BPM",
                    fontFamily = GeistMono,
                    fontSize = 10.sp,
                    color = c.textTertiary
                )
                if (cardio.acute7dAvg != null) {
                    val chronicStr = cardio.chronic28dAvg?.let { "/28D $it" } ?: ""
                    Text(
                        text = "7D ${cardio.acute7dAvg}$chronicStr",
                        fontFamily = GeistMono,
                        fontSize = 10.sp,
                        color = c.textTertiary
                    )
                }
            }

            HorizontalDivider(color = c.borderSubtle)

            // Terminal 2-tile footer: 1-min HRR & Est. VO2 Max
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.bgCanvas)
                        .border(0.75.dp, c.borderSubtle, RoundedCornerShape(12.dp))
                        .clickable(enabled = !isMeasuringHrr, onClick = onMeasureHrr)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("HRR (1 MIN)", fontFamily = GeistMono, fontSize = 10.sp, color = c.textSecondary)
                        Text(
                            text = if (isMeasuringHrr) "60S…" else "CHECK",
                            fontFamily = GeistMono,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 9.5.sp,
                            color = c.accentGoogle
                        )
                    }
                    Text(
                        text = settings.lastHrrDropBpm?.let { "−$it bpm" } ?: "—",
                        fontFamily = GeistMono,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 17.sp,
                        color = c.textPrimary
                    )
                    Text(
                        text = if (isMeasuringHrr) "Rest quietly · 60s scan" else settings.lastHrrTimeLabel?.let { "Last $it · ~60s" } ?: "Post-workout · ~60s",
                        fontFamily = GeistSans,
                        fontSize = 10.sp,
                        color = c.textTertiary,
                        maxLines = 1
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.bgCanvas)
                        .border(0.75.dp, c.borderSubtle, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text("EST. VO₂ MAX", fontFamily = GeistMono, fontSize = 10.sp, color = c.textSecondary)
                    Text(
                        text = cardio.estVo2Max?.let { String.format("%.1f", it) } ?: "—",
                        fontFamily = GeistMono,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 17.sp,
                        color = c.textPrimary
                    )
                    Text(
                        text = "Resting-HR ratio est.",
                        fontFamily = GeistSans,
                        fontSize = 10.sp,
                        color = c.textTertiary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun TerminalZoneRow(
    label: String,
    pctRange: String,
    minutes: Int,
    progress: Float,
    color: Color
) {
    val c = LocalBanditColors.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, fontFamily = GeistMono, fontWeight = FontWeight.Medium, fontSize = 11.sp, color = c.textPrimary)
                Text(pctRange, fontFamily = GeistMono, fontSize = 10.sp, color = c.textTertiary)
            }
            Text(
                text = "${minutes}m",
                fontFamily = GeistMono,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.5.sp,
                color = color
            )
        }
        DotMatrixBar(
            progress = if (minutes > 0) progress else 0f,
            color = color,
            columns = 32,
            rows = 2,
            height = 11.dp
        )
    }
}

@Composable
fun BevelBaselineStatusBanner(baseline: BaselineMonitorSummary) {
    val c = LocalBanditColors.current
    val dotCol = when (baseline.level) {
        BaselineAlertLevel.NORMAL -> c.accentVitals
        BaselineAlertLevel.WATCH -> c.accentActivity
        BaselineAlertLevel.OUT_OF_RANGE -> Color(0xFFEF4444)
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = c.bgCard,
        border = BorderStroke(1.dp, c.borderSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TerminalPulseDot(color = dotCol, active = baseline.level != BaselineAlertLevel.NORMAL, size = 8.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = baseline.headline.uppercase(),
                    fontFamily = GeistMono,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    letterSpacing = 0.5.sp,
                    color = c.textPrimary
                )
                Text(
                    text = baseline.detail,
                    fontFamily = GeistSans,
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                    color = c.textSecondary
                )
            }
        }
    }
}

/**
 * Terminal-framed 03 // VITALS & ENERGY section:
 * 1) Today's Heart Rate card (Highest / Lowest / Average + animated dot-matrix mini gauge)
 * 2) Today's Stress (HR) card (Stationary HR elevation proxy)
 * 3) Animated 2-row dot-matrix Energy Bank bar
 */
@Composable
fun BevelVitalsAndEnergySection(
    live: RingLiveData,
    recovery: RecoveryBreakdown,
    analytics: FullHealthAnalytics,
    lastSyncTime: String,
    onOpenHr: () -> Unit
) {
    val c = LocalBanditColors.current
    val hrPool = (if (live.storedHrHistory.isNotEmpty()) live.storedHrHistory else live.hrHistory)
        .filter { it in 35..220 }
    val hiHr = hrPool.maxOrNull()
    val loHr = hrPool.minOrNull()
    val avgHr = if (hrPool.isNotEmpty()) hrPool.average().toInt() else live.heartRateBpm

    val baseEnergy = recovery.readinessScore ?: recovery.sleepScore ?: 75
    val energyPct = (baseEnergy - (recovery.strainScore * 0.45f).toInt()).coerceIn(12, 100)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "03 // VITALS & ENERGY",
            fontFamily = GeistMono,
            fontWeight = FontWeight.Medium,
            fontSize = 10.5.sp,
            letterSpacing = 0.8.sp,
            color = c.textTertiary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        // Today's Heart Rate Card
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .clickable(onClick = onOpenHr),
            shape = RoundedCornerShape(18.dp),
            color = c.bgCard,
            border = BorderStroke(1.dp, c.borderSubtle)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TerminalPulseDot(color = c.accentVitals, active = live.connectionState == ConnectionState.CONNECTED)
                            Text(
                                text = "Today's heart rate",
                                fontFamily = GeistSans,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                color = c.textPrimary
                            )
                        }
                        Text(
                            text = "Auto every 10m · $lastSyncTime",
                            fontFamily = GeistMono,
                            fontSize = 10.sp,
                            color = c.textTertiary
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        BevelMiniStat(
                            value = hiHr?.toString() ?: "—",
                            label = "HIGH",
                            color = Color(0xFFEF4444)
                        )
                        BevelMiniStat(
                            value = loHr?.toString() ?: "—",
                            label = "LOW",
                            color = c.accentGoogle
                        )
                        BevelMiniStat(
                            value = avgHr?.toString() ?: "—",
                            label = "AVG",
                            color = c.accentVitals
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = c.textTertiary,
                        modifier = Modifier.size(16.dp)
                    )
                    BevelRingGauge(
                        label = "",
                        valueText = live.heartRateBpm?.toString() ?: "—",
                        subtitleInside = "bpm",
                        progress = ((live.heartRateBpm ?: 60) / 180f).coerceIn(0.15f, 1f),
                        startColor = c.accentVitals,
                        endColor = c.accentActivity,
                        size = 68.dp,
                        strokeWidth = 6.dp
                    )
                }
            }
        }

        // Stationary HR Stress Card
        val st = analytics.stress
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .clickable(onClick = onOpenHr),
            shape = RoundedCornerShape(18.dp),
            color = c.bgCard,
            border = BorderStroke(1.dp, c.borderSubtle)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val sDot = when {
                                (st.current ?: 0) > 75 -> Color(0xFFEF4444)
                                (st.current ?: 0) > 50 -> c.accentActivity
                                else -> c.accentVitals
                            }
                            Box(Modifier.size(7.dp).clip(CircleShape).background(sDot))
                            Text(
                                text = "Today's stress (HR)",
                                fontFamily = GeistSans,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                color = c.textPrimary
                            )
                        }
                        Text(
                            text = if (st.sampleCount > 0) "Stationary HR elevation · ${st.sampleCount} quiet pts" else "Needs daytime stationary HR + step blocks",
                            fontFamily = GeistMono,
                            fontSize = 10.sp,
                            color = c.textTertiary
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        BevelMiniStat(
                            value = st.highest?.toString() ?: "—",
                            label = "HIGH",
                            color = Color(0xFFEF4444)
                        )
                        BevelMiniStat(
                            value = st.lowest?.toString() ?: "—",
                            label = "LOW",
                            color = c.accentGoogle
                        )
                        BevelMiniStat(
                            value = st.average?.toString() ?: "—",
                            label = "AVG",
                            color = c.accentVitals
                        )
                    }
                }

                BevelRingGauge(
                    label = "",
                    valueText = st.current?.toString() ?: "—",
                    subtitleInside = st.statusLabel,
                    progress = ((st.current ?: 15) / 100f).coerceIn(0.08f, 1f),
                    startColor = c.accentVitals,
                    endColor = c.accentActivity,
                    size = 68.dp,
                    strokeWidth = 6.dp
                )
            }
        }

        // Animated Dot-Matrix Energy Bank Bar
        val energyColor = when {
            energyPct >= 60 -> c.accentVitals
            energyPct >= 35 -> c.accentActivity
            else -> Color(0xFFEF4444)
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = c.bgCard,
            border = BorderStroke(1.dp, c.borderSubtle)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = "Energy Bank",
                    tint = energyColor,
                    modifier = Modifier.size(17.dp)
                )
                DotMatrixBar(
                    progress = energyPct / 100f,
                    color = energyColor,
                    columns = 26,
                    rows = 2,
                    height = 14.dp,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "$energyPct%",
                    fontFamily = GeistMono,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = c.textPrimary
                )
            }
        }
    }
}

@Composable
private fun BevelMiniStat(value: String, label: String, color: Color) {
    val c = LocalBanditColors.current
    Column {
        Text(
            text = value,
            fontFamily = GeistMono,
            fontWeight = FontWeight.SemiBold,
            fontSize = 18.sp,
            color = color
        )
        Text(
            text = label,
            fontFamily = GeistMono,
            fontSize = 9.5.sp,
            letterSpacing = 0.5.sp,
            color = c.textSecondary
        )
    }
}
