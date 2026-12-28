package com.cmdzero.bandit.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cmdzero.bandit.ble.ConnectionState
import com.cmdzero.bandit.ble.PacketLogEntry
import com.cmdzero.bandit.ble.RingLiveData
import com.cmdzero.bandit.ble.ScannedRing
import com.cmdzero.bandit.ble.SleepStageSample
import com.cmdzero.bandit.data.BanditSettings
import com.cmdzero.bandit.ui.theme.GeistMono
import com.cmdzero.bandit.ui.theme.GeistSans
import com.cmdzero.bandit.ui.theme.LocalBanditColors
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private enum class BanditTab { TODAY, SYNC, RING }

@Composable
fun BanditApp(
    viewModel: BanditViewModel,
    hasBlePermissions: Boolean,
    onRequestBlePermissions: () -> Unit,
    onRequestHealthPermissions: () -> Unit,
    onShareJson: (String) -> Unit
) {
    val c = LocalBanditColors.current
    val live by viewModel.liveData.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val scanned by viewModel.scannedDevices.collectAsState()
    val packets by viewModel.packetLog.collectAsState()
    val hcAvailable by viewModel.hcAvailable.collectAsState()
    val hcGranted by viewModel.hcGranted.collectAsState()
    val isSyncing by viewModel.isSyncing.collectAsState()
    val lastSyncTime by viewModel.lastSyncTime.collectAsState()
    val syncHistory by viewModel.syncHistory.collectAsState()
    val toast by viewModel.toastMessage.collectAsState()

    var currentTab by remember { mutableStateOf(BanditTab.TODAY) }
    val todayLabel = remember {
        LocalDate.now().format(DateTimeFormatter.ofPattern("EEE, d MMM")) + " · Today"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bgCanvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Bandit",
                            fontFamily = GeistSans,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 24.sp,
                            letterSpacing = (-0.6).sp,
                            color = c.textPrimary
                        )
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(c.bgPill)
                                .border(1.dp, c.borderSubtle, CircleShape)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "v0.1",
                                fontFamily = GeistMono,
                                fontSize = 11.sp,
                                color = c.textSecondary
                            )
                        }
                    }
                    Text(
                        text = todayLabel,
                        fontFamily = GeistSans,
                        fontSize = 12.sp,
                        color = c.textSecondary
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Theme toggle
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(c.bgPill)
                            .border(1.dp, c.borderSubtle, CircleShape)
                            .clickable { viewModel.toggleDarkMode() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (settings.darkMode) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                            contentDescription = "Toggle theme",
                            tint = c.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    // Live Ring Status Pill
                    val dotColor = when (live.connectionState) {
                        ConnectionState.CONNECTED -> c.accentVitals
                        ConnectionState.SCANNING, ConnectionState.CONNECTING -> c.accentActivity
                        ConnectionState.DISCONNECTED -> c.textTertiary
                    }
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(c.bgPill)
                            .border(1.dp, c.borderSubtle, CircleShape)
                            .clickable { currentTab = BanditTab.RING }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Text(
                            text = if (live.connectionState == ConnectionState.CONNECTED) {
                                live.connectedName ?: "Anko Ring"
                            } else {
                                "Connect"
                            },
                            fontFamily = GeistSans,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.sp,
                            color = c.textPrimary,
                            maxLines = 1
                        )
                        if (live.batteryPercent != null) {
                            Text(
                                text = "${live.batteryPercent}%",
                                fontFamily = GeistMono,
                                fontSize = 12.sp,
                                color = c.textSecondary
                            )
                        }
                    }
                }
            }

            // Adaptive Content Area (Cover vs Unfolded Fold)
            BoxWithConstraints(modifier = Modifier.weight(1f)) {
                val isFoldWide = maxWidth >= 600.dp
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 104.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        when (currentTab) {
                            BanditTab.TODAY -> TodayScreen(
                                isFoldWide = isFoldWide,
                                live = live,
                                settings = settings,
                                hcGranted = hcGranted,
                                isSyncing = isSyncing,
                                lastSyncTime = lastSyncTime,
                                onSyncNow = {
                                    if (!hcGranted) onRequestHealthPermissions()
                                    else viewModel.syncToGoogleNow()
                                },
                                onMeasureHr = {
                                    if (!hasBlePermissions) onRequestBlePermissions()
                                    else if (live.connectionState != ConnectionState.CONNECTED) {
                                        currentTab = BanditTab.RING
                                        viewModel.reconnectSavedRing()
                                    } else if (live.measuringHr) viewModel.bleManager.stopLiveHeartRate()
                                    else viewModel.bleManager.startLiveHeartRate()
                                },
                                onMeasureSpo2 = {
                                    if (!hasBlePermissions) onRequestBlePermissions()
                                    else if (live.connectionState != ConnectionState.CONNECTED) {
                                        currentTab = BanditTab.RING
                                        viewModel.reconnectSavedRing()
                                    } else if (live.measuringSpo2) viewModel.bleManager.stopSpo2Measurement()
                                    else viewModel.bleManager.startSpo2Measurement()
                                }
                            )

                            BanditTab.SYNC -> GoogleSyncScreen(
                                isFoldWide = isFoldWide,
                                settings = settings,
                                hcAvailable = hcAvailable,
                                hcGranted = hcGranted,
                                isSyncing = isSyncing,
                                lastSyncTime = lastSyncTime,
                                syncHistory = syncHistory,
                                live = live,
                                onGrantPermissions = onRequestHealthPermissions,
                                onSyncNow = { viewModel.syncToGoogleNow() },
                                onCadenceChange = { viewModel.setSyncCadence(it) },
                                onToggleMetric = { key, on -> viewModel.setSyncToggle(key, on) },
                                onExportJson = { onShareJson(viewModel.buildExportJson()) }
                            )

                            BanditTab.RING -> RingSettingsScreen(
                                isFoldWide = isFoldWide,
                                live = live,
                                settings = settings,
                                scanned = scanned,
                                packets = packets,
                                hasBlePermissions = hasBlePermissions,
                                onRequestBlePermissions = onRequestBlePermissions,
                                onStartScan = { viewModel.startScan() },
                                onConnectRing = { viewModel.connectToRing(it) },
                                onDisconnect = { viewModel.disconnectRing() },
                                onFindRing = { viewModel.bleManager.findMyRing() },
                                onSyncClock = { viewModel.bleManager.syncClock(); viewModel.showToast("Clock sync sent to ring") },
                                onAutoHrChange = { viewModel.setAutoHrInterval(it) },
                                onSelfieChange = { viewModel.setSelfieGesture(it) },
                                onAutoReconnectChange = { viewModel.setAutoReconnect(it) },
                                onUnitsChange = { viewModel.setMetricUnits(it) },
                                onToast = { viewModel.showToast(it) }
                            )
                        }
                    }
                }
            }
        }

        // Floating Toast
        AnimatedVisibility(
            visible = toast != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 92.dp, start = 20.dp, end = 20.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.bgCard)
                    .border(1.dp, c.borderBevelTop, RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(c.accentVitals)
                )
                Text(
                    text = toast.orEmpty(),
                    fontFamily = GeistSans,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = c.textPrimary
                )
            }
        }

        // Floating Bevel Bottom Dock
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            BevelCard(cornerRadius = 22.dp, contentPadding = PaddingValues(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    DockItem(
                        label = "Today",
                        icon = Icons.Rounded.Schedule,
                        selected = currentTab == BanditTab.TODAY,
                        onClick = { currentTab = BanditTab.TODAY },
                        modifier = Modifier.weight(1f)
                    )
                    DockItem(
                        label = "Google Sync",
                        icon = Icons.Rounded.Sync,
                        selected = currentTab == BanditTab.SYNC,
                        onClick = { currentTab = BanditTab.SYNC },
                        modifier = Modifier.weight(1f)
                    )
                    DockItem(
                        label = "Ring",
                        icon = Icons.Rounded.RadioButtonChecked,
                        selected = currentTab == BanditTab.RING,
                        onClick = { currentTab = BanditTab.RING },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun DockItem(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalBanditColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) c.bgPill else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) c.textPrimary else c.textSecondary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            fontFamily = GeistSans,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            color = if (selected) c.textPrimary else c.textSecondary
        )
    }
}

@Composable
private fun BevelCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable () -> Unit
) {
    val c = LocalBanditColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(cornerRadius),
        color = c.bgCard,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(listOf(c.borderBevelTop, c.borderSubtle))
        )
    ) {
        Box(modifier = Modifier.padding(contentPadding)) {
            content()
        }
    }
}

@Composable
private fun TodayScreen(
    isFoldWide: Boolean,
    live: RingLiveData,
    settings: BanditSettings,
    hcGranted: Boolean,
    isSyncing: Boolean,
    lastSyncTime: String,
    onSyncNow: () -> Unit,
    onMeasureHr: () -> Unit,
    onMeasureSpo2: () -> Unit
) {
    val left: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            DailyOverviewCard(live)
            HealthConnectQuickCard(
                hcGranted = hcGranted,
                isSyncing = isSyncing,
                lastSyncTime = lastSyncTime,
                activeMetricsCount = listOf(
                    settings.syncHeartRate,
                    settings.syncSpo2,
                    settings.syncSleep,
                    settings.syncSteps,
                    settings.syncCalories
                ).count { it },
                onSyncNow = onSyncNow
            )
        }
    }
    val right: @Composable () -> Unit = {
        HealthMonitorGrid(
            live = live,
            metricUnits = settings.metricUnits,
            onMeasureHr = onMeasureHr,
            onMeasureSpo2 = onMeasureSpo2
        )
    }

    if (isFoldWide) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
            Box(Modifier.weight(1f)) { left() }
            Box(Modifier.weight(1f)) { right() }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            left()
            right()
        }
    }
}

@Composable
private fun DailyOverviewCard(live: RingLiveData) {
    val c = LocalBanditColors.current
    val sleepMinutes = live.sleepBlocks.size * 15
    val sleepPct = ((sleepMinutes / 480f) * 100f).coerceIn(0f, 100f)
    val sleepSub = if (sleepMinutes > 0) "${sleepMinutes / 60}h ${sleepMinutes % 60}m" else "No data"
    val hrVal = live.heartRateBpm
    val vitalsPct = if (hrVal != null) 84f else 0f
    val stepPct = ((live.steps / 8000f) * 100f).coerceIn(0f, 100f)

    BevelCard {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Daily Overview", fontFamily = GeistSans, fontSize = 12.sp, color = c.textSecondary)
                    Text(
                        text = if (live.connectionState == ConnectionState.CONNECTED) "Ring connected" else "Ready to sync",
                        fontFamily = GeistSans,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = c.textPrimary
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(c.bgPill)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (live.connectionState == ConnectionState.CONNECTED) "Live" else "Idle",
                        fontFamily = GeistMono,
                        fontSize = 11.sp,
                        color = if (live.connectionState == ConnectionState.CONNECTED) c.accentVitals else c.textSecondary
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                CircularGauge(
                    label = "Sleep",
                    valueText = if (sleepMinutes > 0) "${sleepPct.roundToInt()}%" else "—",
                    subText = sleepSub,
                    progress = sleepPct / 100f,
                    accent = c.accentSleep
                )
                CircularGauge(
                    label = "Vitals",
                    valueText = hrVal?.toString() ?: "—",
                    subText = if (hrVal != null) "bpm" else "tap HR",
                    progress = vitalsPct / 100f,
                    accent = c.accentVitals
                )
                CircularGauge(
                    label = "Activity",
                    valueText = "${stepPct.roundToInt()}%",
                    subText = if (live.steps >= 1000) String.format("%.1fk", live.steps / 1000f) else "${live.steps}",
                    progress = stepPct / 100f,
                    accent = c.accentActivity
                )
            }
        }
    }
}

@Composable
private fun CircularGauge(
    label: String,
    valueText: String,
    subText: String,
    progress: Float,
    accent: Color
) {
    val c = LocalBanditColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(modifier = Modifier.size(88.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = 6.5.dp.toPx()
                val inset = stroke / 2f
                val arcSize = Size(size.width - stroke, size.height - stroke)
                drawArc(
                    color = c.textPrimary.copy(alpha = 0.09f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
                drawArc(
                    color = accent,
                    startAngle = -90f,
                    sweepAngle = (360f * progress.coerceIn(0.04f, 1f)),
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(valueText, fontFamily = GeistMono, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = c.textPrimary)
                Text(subText, fontFamily = GeistSans, fontSize = 10.sp, color = c.textSecondary)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(label, fontFamily = GeistSans, fontWeight = FontWeight.Medium, fontSize = 11.sp, color = c.textSecondary)
    }
}

@Composable
private fun HealthConnectQuickCard(
    hcGranted: Boolean,
    isSyncing: Boolean,
    lastSyncTime: String,
    activeMetricsCount: Int,
    onSyncNow: () -> Unit
) {
    val c = LocalBanditColors.current
    BevelCard(contentPadding = PaddingValues(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(c.bgPill),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FavoriteBorder,
                        contentDescription = null,
                        tint = c.accentGoogle,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column {
                    Text("Google Health Connect", fontFamily = GeistSans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = c.textPrimary)
                    Text(
                        text = if (hcGranted) "$lastSyncTime · $activeMetricsCount metrics active" else "Tap Grant to connect Google Health",
                        fontFamily = GeistSans,
                        fontSize = 12.sp,
                        color = c.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.textPrimary)
                    .clickable(enabled = !isSyncing, onClick = onSyncNow)
                    .padding(horizontal = 14.dp, vertical = 9.dp)
            ) {
                Text(
                    text = when {
                        !hcGranted -> "Grant"
                        isSyncing -> "Syncing"
                        else -> "Sync"
                    },
                    fontFamily = GeistSans,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    color = c.bgCanvas
                )
            }
        }
    }
}

@Composable
private fun HealthMonitorGrid(
    live: RingLiveData,
    metricUnits: Boolean,
    onMeasureHr: () -> Unit,
    onMeasureSpo2: () -> Unit
) {
    val c = LocalBanditColors.current
    val deepMin = live.sleepBlocks.sumOf { b -> b.samples.count { it == SleepStageSample.DEEP } }
    val lightMin = live.sleepBlocks.sumOf { b -> b.samples.count { it == SleepStageSample.LIGHT } }
    val totalSleep = live.sleepBlocks.size * 15
    val distStr = if (metricUnits) {
        String.format("%.2f km", live.distanceMeters / 1000f)
    } else {
        String.format("%.2f mi", (live.distanceMeters / 1000f) * 0.621371f)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("HEALTH MONITOR", fontFamily = GeistSans, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, letterSpacing = 0.8.sp, color = c.textSecondary)
            Text("JRing 0x56ff", fontFamily = GeistMono, fontSize = 11.sp, color = c.textTertiary)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // Heart Rate Tile
            BevelCard(modifier = Modifier.weight(1f), contentPadding = PaddingValues(15.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Heart Rate", fontFamily = GeistSans, fontSize = 12.sp, color = c.textSecondary)
                        Box(Modifier.size(7.dp).clip(CircleShape).background(c.accentVitals))
                    }
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (live.measuringHr) "···" else (live.heartRateBpm?.toString() ?: "—"),
                            fontFamily = GeistMono,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 24.sp,
                            color = c.textPrimary
                        )
                        Text("bpm", fontFamily = GeistSans, fontSize = 12.sp, color = c.textSecondary, modifier = Modifier.padding(bottom = 3.dp))
                    }
                    Sparkline(values = live.hrHistory.ifEmpty { listOf(62, 62) }, color = c.accentVitals)
                    PillActionButton(
                        text = if (live.measuringHr) "Stop Scan" else "Measure Live",
                        onClick = onMeasureHr
                    )
                }
            }

            // SpO2 Tile
            BevelCard(modifier = Modifier.weight(1f), contentPadding = PaddingValues(15.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Blood Oxygen", fontFamily = GeistSans, fontSize = 12.sp, color = c.textSecondary)
                        Box(Modifier.size(7.dp).clip(CircleShape).background(c.accentGoogle))
                    }
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (live.measuringSpo2) "···" else (live.spo2Percent?.toString() ?: "—"),
                            fontFamily = GeistMono,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 24.sp,
                            color = c.textPrimary
                        )
                        Text("%", fontFamily = GeistSans, fontSize = 12.sp, color = c.textSecondary, modifier = Modifier.padding(bottom = 3.dp))
                    }
                    Text(
                        text = "On-demand optical sensor (~40s)",
                        fontFamily = GeistSans,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        color = c.textSecondary,
                        modifier = Modifier.height(28.dp)
                    )
                    PillActionButton(
                        text = if (live.measuringSpo2) "Stop SpO₂" else "Check SpO₂",
                        onClick = onMeasureSpo2
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // Sleep Tile
            BevelCard(modifier = Modifier.weight(1f), contentPadding = PaddingValues(15.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Last Sleep", fontFamily = GeistSans, fontSize = 12.sp, color = c.textSecondary)
                        Box(Modifier.size(7.dp).clip(CircleShape).background(c.accentSleep))
                    }
                    Text(
                        text = if (totalSleep > 0) "${totalSleep / 60}h ${totalSleep % 60}m" else "—",
                        fontFamily = GeistMono,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 20.sp,
                        color = c.textPrimary
                    )
                    val deepFrac = if (totalSleep > 0) (deepMin.toFloat() / totalSleep).coerceIn(0.05f, 0.9f) else 0.3f
                    val lightFrac = if (totalSleep > 0) (lightMin.toFloat() / totalSleep).coerceIn(0.05f, 0.95f) else 0.7f
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(CircleShape)
                            .background(c.bgPill),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Box(Modifier.weight(deepFrac).fillMaxSize().background(Color(0xFF6366F1)))
                        Box(Modifier.weight(lightFrac).fillMaxSize().background(Color(0xFFA5B4FC)))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Deep ${deepMin}m", fontFamily = GeistMono, fontSize = 10.sp, color = c.textTertiary)
                        Text("Light ${lightMin}m", fontFamily = GeistMono, fontSize = 10.sp, color = c.textTertiary)
                    }
                }
            }

            // Steps Tile
            BevelCard(modifier = Modifier.weight(1f), contentPadding = PaddingValues(15.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Steps", fontFamily = GeistSans, fontSize = 12.sp, color = c.textSecondary)
                        Box(Modifier.size(7.dp).clip(CircleShape).background(c.accentActivity))
                    }
                    Text(
                        text = String.format("%,d", live.steps),
                        fontFamily = GeistMono,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 20.sp,
                        color = c.textPrimary
                    )
                    val pct = (live.steps / 8000f).coerceIn(0.03f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(CircleShape)
                            .background(c.bgPill)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(pct)
                                .height(7.dp)
                                .clip(CircleShape)
                                .background(c.accentActivity)
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(distStr, fontFamily = GeistMono, fontSize = 10.sp, color = c.textTertiary)
                        Text("${live.calories} kcal", fontFamily = GeistMono, fontSize = 10.sp, color = c.textTertiary)
                    }
                }
            }
        }
    }
}

@Composable
private fun Sparkline(values: List<Int>, color: Color) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
    ) {
        if (values.size < 2) return@Canvas
        val min = (values.minOrNull() ?: 50) - 3
        val max = (values.maxOrNull() ?: 90) + 3
        val range = (max - min).coerceAtLeast(1)
        val path = Path()
        values.forEachIndexed { i, v ->
            val x = (i.toFloat() / (values.size - 1)) * size.width
            val y = size.height - ((v - min).toFloat() / range) * size.height
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color = color, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
    }
}

@Composable
private fun PillActionButton(text: String, onClick: () -> Unit) {
    val c = LocalBanditColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(c.bgPill)
            .border(1.dp, c.borderSubtle, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontFamily = GeistSans, fontWeight = FontWeight.Medium, fontSize = 11.sp, color = c.textPrimary)
    }
}

@Composable
private fun GoogleSyncScreen(
    isFoldWide: Boolean,
    settings: BanditSettings,
    hcAvailable: Boolean,
    hcGranted: Boolean,
    isSyncing: Boolean,
    lastSyncTime: String,
    syncHistory: List<SyncLogItem>,
    live: RingLiveData,
    onGrantPermissions: () -> Unit,
    onSyncNow: () -> Unit,
    onCadenceChange: (String) -> Unit,
    onToggleMetric: (String, Boolean) -> Unit,
    onExportJson: () -> Unit
) {
    val c = LocalBanditColors.current
    val cadences = listOf("15m", "30m", "1h", "Manual")

    val left: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            BevelCard {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(c.bgPill),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.FavoriteBorder, contentDescription = null, tint = c.accentGoogle)
                        }
                        Column(Modifier.weight(1f)) {
                            Text("Health Connect", fontFamily = GeistSans, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = c.textPrimary)
                            Text(
                                text = when {
                                    !hcAvailable -> "Install Health Connect from Play Store"
                                    hcGranted -> "Connected · Feeds Google Fit & Samsung Health"
                                    else -> "Permissions required to write ring metrics"
                                },
                                fontFamily = GeistSans,
                                fontSize = 12.sp,
                                color = c.textSecondary
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(c.bgPill)
                                .padding(12.dp)
                        ) {
                            Column {
                                Text("Last Push", fontFamily = GeistSans, fontSize = 11.sp, color = c.textSecondary)
                                Text(lastSyncTime, fontFamily = GeistMono, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = c.textPrimary)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(c.bgPill)
                                .padding(12.dp)
                        ) {
                            Column {
                                Text("Status", fontFamily = GeistSans, fontSize = 11.sp, color = c.textSecondary)
                                Text(
                                    text = if (hcGranted) "Authorized" else "Needs Grant",
                                    fontFamily = GeistMono,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    color = if (hcGranted) c.accentVitals else c.accentActivity
                                )
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Sync Cadence", fontFamily = GeistSans, fontSize = 12.sp, color = c.textSecondary)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(c.bgPill)
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            cadences.forEach { item ->
                                val active = settings.syncCadence == item
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (active) c.bgCard else Color.Transparent)
                                        .clickable { onCadenceChange(item) }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = item,
                                        fontFamily = GeistMono,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (active) c.textPrimary else c.textSecondary
                                    )
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(c.textPrimary)
                                .clickable(enabled = !isSyncing) {
                                    if (!hcGranted) onGrantPermissions() else onSyncNow()
                                }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = when {
                                    !hcGranted -> "Grant Health Connect"
                                    isSyncing -> "Syncing…"
                                    else -> "Sync to Google Now"
                                },
                                fontFamily = GeistSans,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                color = c.bgCanvas
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(c.bgPill)
                                .clickable(onClick = onExportJson)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Export JSON", fontFamily = GeistSans, fontWeight = FontWeight.Medium, fontSize = 12.sp, color = c.textPrimary)
                        }
                    }
                }
            }

            if (syncHistory.isNotEmpty()) {
                BevelCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("RECENT SYNC LOG", fontFamily = GeistSans, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, letterSpacing = 0.8.sp, color = c.textSecondary)
                        syncHistory.forEachIndexed { idx, item ->
                            if (idx > 0) HorizontalDivider(color = c.borderSubtle)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(item.detail, fontFamily = GeistSans, fontSize = 13.sp, color = c.textPrimary)
                                    Text(item.time, fontFamily = GeistMono, fontSize = 11.sp, color = c.textTertiary)
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(c.bgPill)
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text("+${item.records}", fontFamily = GeistMono, fontSize = 11.sp, color = c.accentVitals)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val right: @Composable () -> Unit = {
        BevelCard {
            Column {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("METRICS SYNCED", fontFamily = GeistSans, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, letterSpacing = 0.8.sp, color = c.textSecondary)
                    Text("Write-only", fontFamily = GeistMono, fontSize = 11.sp, color = c.textTertiary)
                }
                Spacer(Modifier.height(8.dp))
                ToggleRow("Heart Rate", live.heartRateBpm?.let { "$it bpm ready" } ?: "Periodic & live BPM", settings.syncHeartRate) { onToggleMetric("hr", it) }
                HorizontalDivider(color = c.borderSubtle)
                ToggleRow("Blood Oxygen (SpO₂)", live.spo2Percent?.let { "$it% ready" } ?: "On-demand readings", settings.syncSpo2) { onToggleMetric("spo2", it) }
                HorizontalDivider(color = c.borderSubtle)
                ToggleRow("Sleep Sessions", "${live.sleepBlocks.size * 15}m pulled from ring", settings.syncSleep) { onToggleMetric("sleep", it) }
                HorizontalDivider(color = c.borderSubtle)
                ToggleRow("Steps & Distance", "${live.steps} steps today", settings.syncSteps) { onToggleMetric("steps", it) }
                HorizontalDivider(color = c.borderSubtle)
                ToggleRow("Active Calories", "${live.calories} kcal estimated", settings.syncCalories) { onToggleMetric("calories", it) }
            }
        }
    }

    if (isFoldWide) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
            Box(Modifier.weight(1f)) { left() }
            Box(Modifier.weight(1f)) { right() }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            left()
            right()
        }
    }
}

@Composable
private fun RingSettingsScreen(
    isFoldWide: Boolean,
    live: RingLiveData,
    settings: BanditSettings,
    scanned: List<ScannedRing>,
    packets: List<PacketLogEntry>,
    hasBlePermissions: Boolean,
    onRequestBlePermissions: () -> Unit,
    onStartScan: () -> Unit,
    onConnectRing: (ScannedRing) -> Unit,
    onDisconnect: () -> Unit,
    onFindRing: () -> Unit,
    onSyncClock: () -> Unit,
    onAutoHrChange: (Int) -> Unit,
    onSelfieChange: (Boolean) -> Unit,
    onAutoReconnectChange: (Boolean) -> Unit,
    onUnitsChange: (Boolean) -> Unit,
    onToast: (String) -> Unit
) {
    val c = LocalBanditColors.current
    val clipboard = LocalClipboardManager.current
    var showAllBle by remember { mutableStateOf(false) }
    var showPackets by remember { mutableStateOf(false) }
    val intervals = listOf(0 to "Off", 15 to "15m", 30 to "30m", 60 to "60m")

    val baseDays = when (settings.autoHrIntervalMinutes) {
        0 -> 11f
        60 -> 7f
        30 -> 5.5f
        else -> 4f
    }
    val estDays = ((live.batteryPercent ?: 100) / 100f * baseDays).coerceAtLeast(1f)

    val left: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // Hardware Hero + Scan Card
            BevelCard {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        // Stylized Metallic Ring Canvas
                        Canvas(modifier = Modifier.size(68.dp)) {
                            val stroke = 11.dp.toPx()
                            val inset = stroke / 2f
                            drawArc(
                                brush = Brush.linearGradient(listOf(Color(0xFF6B7280), Color(0xFF1F242D), Color(0xFF4B5563))),
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = Size(size.width - stroke, size.height - stroke),
                                style = Stroke(width = stroke)
                            )
                            drawCircle(
                                color = if (live.findingRing) c.accentVitals else Color(0xFF374151),
                                radius = 4.dp.toPx(),
                                center = Offset(size.width / 2f, inset + 2.dp.toPx())
                            )
                        }

                        Column(Modifier.weight(1f)) {
                            Text(
                                text = live.connectedName ?: settings.savedRingName ?: "Anko Smart Ring",
                                fontFamily = GeistSans,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 16.sp,
                                color = c.textPrimary
                            )
                            Text(
                                text = live.connectedAddress ?: settings.savedRingAddress ?: "Not paired yet",
                                fontFamily = GeistMono,
                                fontSize = 11.sp,
                                color = c.textTertiary
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                Column {
                                    Text(live.batteryPercent?.let { "$it%" } ?: "—", fontFamily = GeistMono, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = c.textPrimary)
                                    Text("Battery", fontFamily = GeistSans, fontSize = 10.sp, color = c.textSecondary)
                                }
                                Column {
                                    Text(String.format("~%.1fd", estDays), fontFamily = GeistMono, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = c.textPrimary)
                                    Text("Est. Left", fontFamily = GeistSans, fontSize = 10.sp, color = c.textSecondary)
                                }
                                Column {
                                    Text(
                                        text = when (live.connectionState) {
                                            ConnectionState.CONNECTED -> "BLE OK"
                                            ConnectionState.SCANNING -> "Scan"
                                            ConnectionState.CONNECTING -> "Link…"
                                            ConnectionState.DISCONNECTED -> "Idle"
                                        },
                                        fontFamily = GeistMono,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        color = if (live.connectionState == ConnectionState.CONNECTED) c.accentVitals else c.textSecondary
                                    )
                                    Text("0x56ff", fontFamily = GeistSans, fontSize = 10.sp, color = c.textSecondary)
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (live.connectionState == ConnectionState.CONNECTED) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (live.findingRing) c.accentVitals else c.textPrimary)
                                    .clickable(onClick = onFindRing)
                                    .padding(vertical = 11.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (live.findingRing) "Blinking LED…" else "Find My Ring",
                                    fontFamily = GeistSans,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                    color = c.bgCanvas
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(c.bgPill)
                                    .clickable(onClick = onSyncClock)
                                    .padding(vertical = 11.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Sync Clock", fontFamily = GeistSans, fontWeight = FontWeight.Medium, fontSize = 12.sp, color = c.textPrimary)
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(c.textPrimary)
                                    .clickable {
                                        if (!hasBlePermissions) onRequestBlePermissions() else onStartScan()
                                    }
                                    .padding(vertical = 11.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(
                                        imageVector = if (live.connectionState == ConnectionState.SCANNING) Icons.Rounded.BluetoothSearching else Icons.Rounded.Bluetooth,
                                        contentDescription = null,
                                        tint = c.bgCanvas,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = if (!hasBlePermissions) "Allow Bluetooth" else if (live.connectionState == ConnectionState.SCANNING) "Scanning…" else "Scan for Ring",
                                        fontFamily = GeistSans,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp,
                                        color = c.bgCanvas
                                    )
                                }
                            }
                        }
                    }

                    if (live.connectionState == ConnectionState.CONNECTED) {
                        Text(
                            text = "Disconnect ring",
                            fontFamily = GeistSans,
                            fontSize = 12.sp,
                            color = c.textSecondary,
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .clickable(onClick = onDisconnect)
                                .padding(top = 2.dp)
                        )
                    }
                }
            }

            // Discovered BLE Devices List
            if (scanned.isNotEmpty() || live.connectionState == ConnectionState.SCANNING) {
                val filtered = if (showAllBle) scanned else scanned.filter { it.isLikelyJRing }.ifEmpty { scanned }
                BevelCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("NEARBY BLE DEVICES", fontFamily = GeistSans, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, letterSpacing = 0.8.sp, color = c.textSecondary)
                            Text(
                                text = if (showAllBle) "Filter JRing" else "Show all (${scanned.size})",
                                fontFamily = GeistMono,
                                fontSize = 11.sp,
                                color = c.accentGoogle,
                                modifier = Modifier.clickable { showAllBle = !showAllBle }
                            )
                        }
                        if (filtered.isEmpty()) {
                            Text("Looking for SMART_RING / Anko Ring…", fontFamily = GeistSans, fontSize = 12.sp, color = c.textSecondary)
                        } else {
                            filtered.take(8).forEachIndexed { idx, dev ->
                                if (idx > 0) HorizontalDivider(color = c.borderSubtle)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onConnectRing(dev) }
                                        .padding(vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(dev.name, fontFamily = GeistSans, fontWeight = FontWeight.Medium, fontSize = 13.sp, color = c.textPrimary)
                                            if (dev.isLikelyJRing) {
                                                Text("JRing", fontFamily = GeistMono, fontSize = 10.sp, color = c.accentVitals)
                                            }
                                        }
                                        Text(dev.address, fontFamily = GeistMono, fontSize = 11.sp, color = c.textTertiary)
                                    }
                                    Text("${dev.rssi} dBm", fontFamily = GeistMono, fontSize = 11.sp, color = c.textSecondary)
                                }
                            }
                        }
                    }
                }
            }

            // Auto Heart Rate Interval
            BevelCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Auto Heart Rate Interval", fontFamily = GeistSans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = c.textPrimary)
                        Text(
                            text = if (settings.autoHrIntervalMinutes == 0) "Manual" else "Every ${settings.autoHrIntervalMinutes}m",
                            fontFamily = GeistMono,
                            fontSize = 11.sp,
                            color = c.textSecondary
                        )
                    }
                    Text(
                        text = "Shorter intervals log finer curves to Google Health Connect but reduce ring battery life.",
                        fontFamily = GeistSans,
                        fontSize = 12.sp,
                        color = c.textSecondary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(c.bgPill)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        intervals.forEach { (mins, label) ->
                            val active = settings.autoHrIntervalMinutes == mins
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (active) c.bgCard else Color.Transparent)
                                    .clickable { onAutoHrChange(mins) }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(label, fontFamily = GeistMono, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = if (active) c.textPrimary else c.textSecondary)
                            }
                        }
                    }
                }
            }
        }
    }

    val right: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            BevelCard {
                Column {
                    Text("RING PREFERENCES", fontFamily = GeistSans, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, letterSpacing = 0.8.sp, color = c.textSecondary)
                    Spacer(Modifier.height(6.dp))
                    ToggleRow("Wave-to-Shutter Gesture", "Shake hand to trigger camera (0x07)", settings.selfieGesture, onSelfieChange)
                    HorizontalDivider(color = c.borderSubtle)
                    ToggleRow("Auto-Reconnect", "Reconnect automatically when in range", settings.autoReconnect, onAutoReconnectChange)
                    HorizontalDivider(color = c.borderSubtle)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Distance Units", fontFamily = GeistSans, fontWeight = FontWeight.Medium, fontSize = 14.sp, color = c.textPrimary)
                            Text("Display & summaries", fontFamily = GeistSans, fontSize = 12.sp, color = c.textSecondary)
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(c.bgPill)
                                .padding(3.dp)
                        ) {
                            listOf(true to "km", false to "mi").forEach { (isMetric, label) ->
                                val active = settings.metricUnits == isMetric
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(if (active) c.bgCard else Color.Transparent)
                                        .clickable { onUnitsChange(isMetric) }
                                        .padding(horizontal = 12.dp, vertical = 5.dp)
                                ) {
                                    Text(label, fontFamily = GeistMono, fontSize = 12.sp, color = if (active) c.textPrimary else c.textSecondary)
                                }
                            }
                        }
                    }
                }
            }

            // Collapsible BLE Packet Inspector
            BevelCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showPackets = !showPackets },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("BLE Packet Inspector", fontFamily = GeistSans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = c.textPrimary)
                            Text("Live 20-byte JRing GATT log (${packets.size})", fontFamily = GeistSans, fontSize = 12.sp, color = c.textSecondary)
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(c.bgPill)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(if (showPackets) "Hide" else "Show", fontFamily = GeistMono, fontSize = 11.sp, color = c.textPrimary)
                        }
                    }

                    if (showPackets) {
                        if (packets.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(c.bgPill)
                                    .clickable {
                                        val dump = packets.joinToString("\n") { "${it.time} ${it.direction} ${it.hex} // ${it.note}" }
                                        clipboard.setText(AnnotatedString(dump))
                                        onToast("Copied ${packets.size} BLE packets")
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = c.textPrimary, modifier = Modifier.size(13.dp))
                                Text("Copy Packet Log", fontFamily = GeistSans, fontSize = 11.sp, color = c.textPrimary)
                            }
                        }
                        if (packets.isEmpty()) {
                            Text("No GATT traffic yet — connect your ring to inspect live packets.", fontFamily = GeistSans, fontSize = 12.sp, color = c.textSecondary)
                        } else {
                            packets.take(15).forEach { pkt ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(c.bgCanvas)
                                        .padding(10.dp)
                                ) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(
                                            text = pkt.direction,
                                            fontFamily = GeistMono,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 11.sp,
                                            color = if (pkt.direction == "TX") c.accentGoogle else c.accentVitals
                                        )
                                        Text(pkt.time, fontFamily = GeistMono, fontSize = 10.sp, color = c.textTertiary)
                                    }
                                    Text(pkt.hex, fontFamily = GeistMono, fontSize = 10.sp, color = c.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(pkt.note, fontFamily = GeistSans, fontSize = 11.sp, color = c.textSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (isFoldWide) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
            Box(Modifier.weight(1f)) { left() }
            Box(Modifier.weight(1f)) { right() }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            left()
            right()
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val c = LocalBanditColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontFamily = GeistSans, fontWeight = FontWeight.Medium, fontSize = 14.sp, color = c.textPrimary)
            Text(subtitle, fontFamily = GeistSans, fontSize = 12.sp, color = c.textSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = c.accentVitals,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = c.bgPill,
                uncheckedBorderColor = c.borderSubtle
            )
        )
    }
}
