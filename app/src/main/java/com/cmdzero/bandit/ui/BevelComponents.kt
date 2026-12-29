package com.cmdzero.bandit.ui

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
    onOpenStrain: () -> Unit,
    onOpenRecovery: () -> Unit,
    onOpenSleep: () -> Unit
) {
    val c = LocalBanditColors.current
    val sleepMin = overrideSleepMinutes ?: (JRingProtocol.overnightSleepBlocksForDate(live.sleepBlocks).size * 15)
    val steps = overrideSteps ?: live.steps
    val coachingText = buildCoachingLine(live, recovery, sleepMin, steps)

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

            Text(
                text = "COACHING",
                fontFamily = GeistMono,
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.sp,
                letterSpacing = 0.9.sp,
                color = c.textTertiary
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = coachingText,
                fontFamily = GeistSans,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = c.textPrimary
            )
        }
    }
}

private fun buildCoachingLine(
    live: RingLiveData,
    recovery: RecoveryBreakdown,
    sleepMin: Int,
    steps: Int
): String {
    if (live.connectionState != ConnectionState.CONNECTED && recovery.readinessScore == null && steps == 0) {
        return "Connect your ring to calculate today's Strain, Recovery, and Sleep scores."
    }
    val rd = recovery.readinessScore
    val sl = recovery.sleepScore
    return when {
        rd != null && rd >= 80 && (sl == null || sl >= 75) ->
            "Strong recovery today. Your body is primed for higher intensity—aim for 55%–85% Strain."
        rd != null && rd >= 65 ->
            "Balanced recovery today. Good window for steady Zone 2 aerobic training or moderate activity."
        rd != null && rd < 65 && sleepMin in 1..359 ->
            "Lighter sleep (${sleepMin / 60}h ${sleepMin % 60}m) and fair recovery. Focus on Zone 1 movement and an earlier night."
        rd != null && rd < 65 ->
            "Recovery is lower than usual. Keep strain gentle today and prioritise rest."
        steps > 0 ->
            "Tracking ${String.format("%,d", steps)} steps so far today. Wear the ring overnight to unlock Sleep and Recovery coaching."
        else ->
            "Ring is synced and recording heart rate every 10 minutes. Scores refine automatically as samples arrive."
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
