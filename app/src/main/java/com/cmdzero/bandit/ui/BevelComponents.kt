package com.cmdzero.bandit.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cmdzero.bandit.ble.ConnectionState
import com.cmdzero.bandit.ble.RingLiveData
import com.cmdzero.bandit.data.BanditSettings
import com.cmdzero.bandit.health.BaselineAlertLevel
import com.cmdzero.bandit.health.BaselineMonitorSummary
import com.cmdzero.bandit.health.FullHealthAnalytics
import com.cmdzero.bandit.ui.theme.GeistMono
import com.cmdzero.bandit.ui.theme.GeistSans
import com.cmdzero.bandit.ui.theme.LocalBanditColors

/**
 * Tactile Bevel-style circular ring gauge with soft recessed halo, gradient arc, and crisp center value.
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
    val outerBg = if (c.isDark) Color(0xFF23252C) else Color(0xFFF3F4F8)
    val trackColor = if (c.isDark) Color(0x18FFFFFF) else Color(0x140F172A)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = if (onClick != null) {
            Modifier
                .clip(RoundedCornerShape(18.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 4.dp, vertical = 4.dp)
        } else Modifier
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(outerBg)
                .padding(4.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokePx = strokeWidth.toPx()
                val inset = strokePx / 2f
                val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
                drawArc(
                    color = trackColor,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
                val sweep = (360f * progress.coerceIn(0.03f, 1f))
                drawArc(
                    brush = Brush.sweepGradient(
                        0.0f to startColor,
                        0.5f to endColor,
                        1.0f to startColor
                    ),
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = valueText,
                    fontFamily = GeistSans,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (size >= 110.dp) 26.sp else 18.sp,
                    letterSpacing = (-0.5).sp,
                    color = c.textPrimary
                )
                if (subtitleInside != null) {
                    Text(
                        text = subtitleInside,
                        fontFamily = GeistSans,
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.sp,
                        color = c.textSecondary
                    )
                }
            }
        }
        if (label.isNotEmpty()) {
            Spacer(Modifier.height(7.dp))
            Text(
                text = label,
                fontFamily = GeistSans,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                color = c.textSecondary
            )
        }
    }
}

/**
 * Bevel-style Hero 3-Ring Trio Card: Strain · Recovery · Sleep + COACHING section.
 * Tapping any ring opens its dedicated full-bleed detail sheet.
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
    val sleepMin = overrideSleepMinutes ?: (live.sleepBlocks.size * 15)
    val steps = overrideSteps ?: live.steps
    val coachingText = buildCoachingLine(live, recovery, sleepMin, steps)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = c.bgCard,
        shadowElevation = if (c.isDark) 0.dp else 2.dp
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 18.dp)) {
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
                    startColor = Color(0xFF84CC16),
                    endColor = Color(0xFF22C55E),
                    onClick = onOpenRecovery
                )
                BevelRingGauge(
                    label = "Sleep",
                    valueText = recovery.sleepScore?.let { "$it%" } ?: "—",
                    progress = (recovery.sleepScore ?: 0) / 100f,
                    startColor = Color(0xFF818CF8),
                    endColor = Color(0xFF4F46E5),
                    onClick = onOpenSleep
                )
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = c.borderSubtle)
            Spacer(Modifier.height(12.dp))

            Text(
                text = "COACHING",
                fontFamily = GeistSans,
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.sp,
                letterSpacing = 0.8.sp,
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
            "Balanced recovery today. Good window for steady training or moderate activity."
        rd != null && rd < 65 && sleepMin in 1..359 ->
            "Lighter sleep (${sleepMin / 60}h ${sleepMin % 60}m) and fair recovery. Focus on lighter movement and an earlier night."
        rd != null && rd < 65 ->
            "Recovery is lower than usual. Keep strain gentle today and prioritise rest."
        steps > 0 ->
            "Tracking ${String.format("%,d", steps)} steps so far today. Wear the ring overnight to unlock Sleep and Recovery coaching."
        else ->
            "Ring is synced and recording heart rate every 10 minutes. Scores refine automatically as samples arrive."
    }
}

/**
 * Bevel-style "Heart Rate & Energy" section:
 * 1) Today's Heart Rate card (Highest / Lowest / Average + mini circular gauge + last updated)
 * 2) Segmented vertical-tick Energy Bank bar (Bevel's signature green battery bar)
 */
/**
 * Bevel-style Cardio & Zones 1–3 Hero Card (placed right below the 3-ring Hero Trio):
 * Highlights Zone 1 (Recovery), Zone 2 (Aerobic Base), Zone 3 (Tempo) minutes +
 * Cardio Load (TRIMP Acute/Chronic status), 1-min Heart Rate Recovery (HRR), and Est. VO2 Max.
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
    val zTotal = cardio.zone1to3Min.coerceAtLeast(1)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onOpenHr),
        shape = RoundedCornerShape(24.dp),
        color = c.bgCard,
        shadowElevation = if (c.isDark) 0.dp else 2.dp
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
                Column {
                    Text(
                        text = "Zone 1–3 Cardio",
                        fontFamily = GeistSans,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = c.textPrimary
                    )
                    Text(
                        text = "Max HR ${settings.maxHrBpm} bpm · Auto 10m HR",
                        fontFamily = GeistSans,
                        fontSize = 11.sp,
                        color = c.textTertiary
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(c.bgPill)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Load ${cardio.cardioLoadToday} · ${cardio.loadStatusLabel}",
                        fontFamily = GeistMono,
                        fontWeight = FontWeight.Medium,
                        fontSize = 10.5.sp,
                        color = c.textPrimary
                    )
                }
            }

            // Prominent 3-column Zone 1 / Zone 2 / Zone 3 tiles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BevelZonePill("Zone 1", "Recovery", cardio.zone1Min, z1Col, Modifier.weight(1f))
                BevelZonePill("Zone 2", "Aerobic", cardio.zone2Min, z2Col, Modifier.weight(1f))
                BevelZonePill("Zone 3", "Tempo", cardio.zone3Min, z3Col, Modifier.weight(1f))
            }

            // Proportional Zone 1–3 split bar
            if (cardio.zone1to3Min > 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(CircleShape)
                        .background(c.bgPill),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (cardio.zone1Min > 0) {
                        Box(Modifier.weight(cardio.zone1Min.toFloat() / zTotal).fillMaxSize().background(z1Col))
                    }
                    if (cardio.zone2Min > 0) {
                        Box(Modifier.weight(cardio.zone2Min.toFloat() / zTotal).fillMaxSize().background(z2Col))
                    }
                    if (cardio.zone3Min > 0) {
                        Box(Modifier.weight(cardio.zone3Min.toFloat() / zTotal).fillMaxSize().background(z3Col))
                    }
                }
            }

            val z45 = cardio.zone4Min + cardio.zone5Min
            if (z45 > 0 || cardio.acute7dAvg != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (z45 > 0) "Zone 4–5 peak: ${z45}m" else "Aerobic base focus (Z1–Z3)",
                        fontFamily = GeistSans,
                        fontSize = 11.sp,
                        color = c.textSecondary
                    )
                    if (cardio.acute7dAvg != null) {
                        val chronicStr = cardio.chronic28dAvg?.let { " / 28d $it" } ?: ""
                        Text(
                            text = "7d avg ${cardio.acute7dAvg}$chronicStr",
                            fontFamily = GeistMono,
                            fontSize = 10.5.sp,
                            color = c.textTertiary
                        )
                    }
                }
            }

            HorizontalDivider(color = c.borderSubtle)

            // Bevel Fitness 2-tile footer: 1-min HRR & Est. VO2 Max
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(c.bgCanvas)
                        .clickable(enabled = !isMeasuringHrr, onClick = onMeasureHrr)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("HRR (1 min)", fontFamily = GeistSans, fontSize = 11.sp, color = c.textSecondary)
                        Text(
                            text = if (isMeasuringHrr) "60s…" else "Check",
                            fontFamily = GeistSans,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.5.sp,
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
                        text = if (isMeasuringHrr) "Rest quietly · 60s scan" else settings.lastHrrTimeLabel?.let { "Last $it · ~60s scan" } ?: "Post-workout · ~60s",
                        fontFamily = GeistSans,
                        fontSize = 10.sp,
                        color = c.textTertiary,
                        maxLines = 1
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(c.bgCanvas)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text("Est. VO₂ Max", fontFamily = GeistSans, fontSize = 11.sp, color = c.textSecondary)
                    Text(
                        text = cardio.estVo2Max?.let { String.format("%.1f", it) } ?: "—",
                        fontFamily = GeistMono,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 17.sp,
                        color = c.textPrimary
                    )
                    Text(
                        text = "Resting-HR estimate",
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
private fun BevelZonePill(
    zoneTitle: String,
    subtitle: String,
    minutes: Int,
    color: Color,
    modifier: Modifier = Modifier
) {
    val c = LocalBanditColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(c.bgCanvas)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(color))
            Text(zoneTitle, fontFamily = GeistSans, fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp, color = c.textPrimary)
        }
        Text(
            text = "${minutes}m",
            fontFamily = GeistMono,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            color = color
        )
        Text(subtitle, fontFamily = GeistSans, fontSize = 10.sp, color = c.textTertiary)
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
        shape = RoundedCornerShape(18.dp),
        color = c.bgCard,
        shadowElevation = if (c.isDark) 0.dp else 1.5.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(dotCol))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = baseline.headline,
                    fontFamily = GeistSans,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = c.textPrimary
                )
                Text(
                    text = baseline.detail,
                    fontFamily = GeistSans,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    color = c.textSecondary
                )
            }
        }
    }
}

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

    // Estimated Energy Bank (0–100%): starts from Recovery/Sleep baseline and drains gently with Strain
    val baseEnergy = recovery.readinessScore ?: recovery.sleepScore ?: 75
    val energyPct = (baseEnergy - (recovery.strainScore * 0.45f).toInt()).coerceIn(12, 100)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Vitals & Energy",
            fontFamily = GeistSans,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            color = c.textPrimary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        // Heart Rate Summary Card (Bevel Stress-style layout)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .clickable(onClick = onOpenHr),
            shape = RoundedCornerShape(22.dp),
            color = c.bgCard,
            shadowElevation = if (c.isDark) 0.dp else 2.dp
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
                            Box(Modifier.size(7.dp).clip(CircleShape).background(c.accentVitals))
                            Text(
                                text = "Today's heart rate",
                                fontFamily = GeistSans,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                color = c.textPrimary
                            )
                        }
                        Text(
                            text = "Auto-records every 10m · $lastSyncTime",
                            fontFamily = GeistSans,
                            fontSize = 11.sp,
                            color = c.textTertiary
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        BevelMiniStat(
                            value = hiHr?.toString() ?: "—",
                            label = "Highest",
                            color = Color(0xFFEF4444)
                        )
                        BevelMiniStat(
                            value = loHr?.toString() ?: "—",
                            label = "Lowest",
                            color = Color(0xFF06B6D4)
                        )
                        BevelMiniStat(
                            value = avgHr?.toString() ?: "—",
                            label = "Average",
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
                        startColor = Color(0xFF4ADE80),
                        endColor = Color(0xFFF59E0B),
                        size = 70.dp,
                        strokeWidth = 6.5.dp
                    )
                }
            }
        }

        // Bevel-style Stationary HR Stress Card (honest non-active HR elevation proxy, no fabricated HRV)
        val st = analytics.stress
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .clickable(onClick = onOpenHr),
            shape = RoundedCornerShape(22.dp),
            color = c.bgCard,
            shadowElevation = if (c.isDark) 0.dp else 2.dp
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
                            text = if (st.sampleCount > 0) "Stationary HR elevation · ${st.sampleCount} quiet samples" else "Needs daytime stationary HR + step blocks",
                            fontFamily = GeistSans,
                            fontSize = 11.sp,
                            color = c.textTertiary
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        BevelMiniStat(
                            value = st.highest?.toString() ?: "—",
                            label = "Highest",
                            color = Color(0xFFEF4444)
                        )
                        BevelMiniStat(
                            value = st.lowest?.toString() ?: "—",
                            label = "Lowest",
                            color = Color(0xFF06B6D4)
                        )
                        BevelMiniStat(
                            value = st.average?.toString() ?: "—",
                            label = "Average",
                            color = c.accentVitals
                        )
                    }
                }

                BevelRingGauge(
                    label = "",
                    valueText = st.current?.toString() ?: "—",
                    subtitleInside = st.statusLabel,
                    progress = ((st.current ?: 15) / 100f).coerceIn(0.08f, 1f),
                    startColor = Color(0xFF4ADE80),
                    endColor = Color(0xFFF97316),
                    size = 70.dp,
                    strokeWidth = 6.5.dp
                )
            }
        }

        // Bevel Segmented Energy Bank Bar
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = c.bgCard,
            shadowElevation = if (c.isDark) 0.dp else 1.5.dp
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
                    tint = c.accentVitals,
                    modifier = Modifier.size(18.dp)
                )
                val totalTicks = 28
                val activeTicks = ((energyPct / 100f) * totalTicks).toInt().coerceIn(1, totalTicks)
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(totalTicks) { idx ->
                        val filled = idx < activeTicks
                        val barColor = when {
                            !filled -> c.bgPill
                            energyPct >= 60 -> c.accentVitals
                            energyPct >= 35 -> c.accentActivity
                            else -> Color(0xFFEF4444)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(if (filled) 15.dp else 13.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(barColor)
                        )
                    }
                }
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
            fontFamily = GeistSans,
            fontSize = 11.sp,
            color = c.textSecondary
        )
    }
}
