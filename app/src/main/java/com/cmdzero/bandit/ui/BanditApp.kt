package com.cmdzero.bandit.ui

import java.time.ZoneId
import com.cmdzero.bandit.health.BanditSleepEngine
import android.app.TimePickerDialog

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cmdzero.bandit.ble.ConnectionState
import com.cmdzero.bandit.ble.JRingProtocol
import com.cmdzero.bandit.ble.PacketLogEntry
import com.cmdzero.bandit.ble.RingLiveData
import com.cmdzero.bandit.ble.ScannedRing
import com.cmdzero.bandit.ble.SleepStageSample
import com.cmdzero.bandit.data.BanditPreferences
import com.cmdzero.bandit.data.BanditSettings
import com.cmdzero.bandit.data.DailyTrendPoint
import com.cmdzero.bandit.health.BanditHealthAnalytics
import com.cmdzero.bandit.health.CalorieCalculator
import com.cmdzero.bandit.health.ExternalWorkoutSession
import com.cmdzero.bandit.update.AppUpdateInfo
import com.cmdzero.bandit.update.BanditUpdater
import com.cmdzero.bandit.widget.BanditWidgetKind
import com.cmdzero.bandit.widget.BanditWidgetUpdater
import com.cmdzero.bandit.health.FullHealthAnalytics
import com.cmdzero.bandit.ui.theme.GeistMono
import com.cmdzero.bandit.ui.theme.GeistSans
import com.cmdzero.bandit.ui.theme.LocalBanditColors
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private enum class BanditTab { TODAY, FITNESS, SYNC, RING }

@Composable
fun BanditApp(
    viewModel: BanditViewModel,
    hasBlePermissions: Boolean,
    onRequestBlePermissions: () -> Unit,
    onRequestHealthPermissions: () -> Unit,
    isBatteryUnrestricted: Boolean,
    onRequestBatteryUnrestricted: () -> Unit,
    onOpenGoogleHealth: () -> Unit,
    onShareJson: (String) -> Unit,
    onShareCsv: (String) -> Unit
) {
    val c = LocalBanditColors.current
    val live by viewModel.liveData.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val scanned by viewModel.scannedDevices.collectAsState()
    val packets by viewModel.packetLog.collectAsState()
    val hcAvailable by viewModel.hcAvailable.collectAsState()
    val hcGranted by viewModel.hcGranted.collectAsState()
    val isSyncing by viewModel.isSyncing.collectAsState()
    val isPullingRing by viewModel.isPullingRing.collectAsState()
    val isEstimatingBp by viewModel.isEstimatingBp.collectAsState()
    val isMeasuringHrr by viewModel.isMeasuringHrr.collectAsState()
    val hcReadWorkoutsGranted by viewModel.hcReadWorkoutsGranted.collectAsState()
    val importedWorkouts by viewModel.importedWorkouts.collectAsState()
    val isLoadingWorkouts by viewModel.isLoadingWorkouts.collectAsState()
    val workoutDiagnostic by viewModel.workoutReadDiagnostic.collectAsState()
    val themeOverride by viewModel.themeModeOverride.collectAsState()
    val themeMode = themeOverride ?: settings.themeMode
    val lastSyncTime by viewModel.lastSyncTime.collectAsState()
    val syncHistory by viewModel.syncHistory.collectAsState()
    val toast by viewModel.toastMessage.collectAsState()
    val appUpdateInfo by viewModel.appUpdateInfo.collectAsState()
    val isCheckingUpdate by viewModel.isCheckingUpdate.collectAsState()
    val updateDownloadProgress by viewModel.updateDownloadProgress.collectAsState()
    val openSleepConfirm by viewModel.openSleepConfirmEvent.collectAsState()

    var currentTab by remember { mutableStateOf(BanditTab.TODAY) }
    LaunchedEffect(openSleepConfirm) {
        if (openSleepConfirm) {
            currentTab = BanditTab.TODAY
        }
    }
    var currentDate by remember { mutableStateOf(LocalDate.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            currentDate = LocalDate.now()
            kotlinx.coroutines.delay(60_000)
        }
    }
    val todayLabel = remember(currentDate) {
        currentDate.format(DateTimeFormatter.ofPattern("EEE d MMM")).uppercase() + " // TODAY"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bgCanvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Header (RAD Weather-inspired terminal bar)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = "BANDIT",
                        fontFamily = GeistMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                        letterSpacing = 1.4.sp,
                        color = c.textPrimary
                    )
                    Text(
                        text = todayLabel,
                        fontFamily = GeistMono,
                        fontSize = 10.5.sp,
                        letterSpacing = 0.6.sp,
                        color = c.textTertiary
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Theme toggle
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(c.bgCard)
                            .border(1.dp, c.borderSubtle, CircleShape)
                            .clickable { viewModel.cycleThemeMode() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when (themeMode) {
                                "light" -> Icons.Rounded.LightMode
                                "dark" -> Icons.Rounded.DarkMode
                                else -> Icons.Rounded.BrightnessAuto
                            },
                            contentDescription = "Toggle theme",
                            tint = c.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    if (appUpdateInfo?.hasUpdate == true) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(c.accentActivity.copy(alpha = 0.16f))
                                .border(1.dp, c.accentActivity.copy(alpha = 0.45f), CircleShape)
                                .clickable { currentTab = BanditTab.RING }
                                .padding(horizontal = 9.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "UPD #${appUpdateInfo!!.latestBuildNumber}",
                                fontFamily = GeistMono,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 10.sp,
                                color = c.accentActivity
                            )
                        }
                    }

                    // Live Ring Status Pill with animated TerminalPulseDot
                    val dotColor = when (live.connectionState) {
                        ConnectionState.CONNECTED -> c.accentVitals
                        ConnectionState.SCANNING, ConnectionState.CONNECTING -> c.accentActivity
                        ConnectionState.DISCONNECTED -> c.textTertiary
                    }
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(c.bgCard)
                            .border(1.dp, c.borderSubtle, CircleShape)
                            .clickable { currentTab = BanditTab.RING }
                            .padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        TerminalPulseDot(
                            color = dotColor,
                            active = live.connectionState != ConnectionState.DISCONNECTED,
                            size = 7.dp
                        )
                        Text(
                            text = if (live.connectionState == ConnectionState.CONNECTED) {
                                settings.displayRingName()
                            } else {
                                "CONNECT"
                            },
                            fontFamily = GeistMono,
                            fontWeight = FontWeight.Medium,
                            fontSize = 11.sp,
                            color = c.textPrimary,
                            maxLines = 1
                        )
                        if (live.batteryPercent != null) {
                            Text(
                                text = "${live.batteryPercent}%",
                                fontFamily = GeistMono,
                                fontSize = 11.sp,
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
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 114.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        Crossfade(
                            targetState = currentTab,
                            animationSpec = tween(durationMillis = 220),
                            label = "banditTabCrossfade"
                        ) { activeTab ->
                        when (activeTab) {
                            BanditTab.TODAY -> TodayScreen(
                                isFoldWide = isFoldWide,
                                live = live,
                                settings = settings,
                                recovery = viewModel.computeRecovery(live, settings),
                                hcGranted = hcGranted,
                                isSyncing = isSyncing,
                                isEstimatingBp = isEstimatingBp,
                                isMeasuringHrr = isMeasuringHrr,
                                onMeasureHrr = { viewModel.runHrrCooldownCheck() },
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
                                },
                                onEstimateBp = { viewModel.runEstimatedBpCheck() },
                                onOpenFitness = { currentTab = BanditTab.FITNESS },
                                isPullingRing = isPullingRing,
                                onPullRing = { viewModel.pullFromRingOnly() },
                                importedWorkouts = importedWorkouts,
                                openSleepConfirm = openSleepConfirm,
                                onConsumeOpenSleepConfirm = { viewModel.consumeOpenSleepConfirm() },
                                onConfirmSleepWindow = { sSec, eSec -> viewModel.confirmSleepWindow(sSec, eSec) },
                                onResetSleepWindow = { viewModel.resetSleepWindowToAuto() }
                            )

                            BanditTab.FITNESS -> FitnessScreen(
                                isFoldWide = isFoldWide,
                                live = live,
                                settings = settings,
                                recovery = viewModel.computeRecovery(live, settings),
                                isSyncing = isSyncing,
                                isMeasuringHrr = isMeasuringHrr,
                                hcReadWorkoutsGranted = hcReadWorkoutsGranted,
                                isLoadingWorkouts = isLoadingWorkouts,
                                importedWorkouts = importedWorkouts,
                                workoutDiagnostic = workoutDiagnostic,
                                onMeasureHrr = { viewModel.runHrrCooldownCheck() },
                                onGrantHealthPermissions = onRequestHealthPermissions,
                                onRefreshWorkouts = { viewModel.refreshImportedWorkouts(showFeedback = true) },
                                onStartWorkout = { sport -> viewModel.startSportSession(sport) },
                                onFinishWorkout = {
                                    if (!hcGranted) onRequestHealthPermissions()
                                    else viewModel.finishSportSession()
                                },
                                onCancelWorkout = { viewModel.cancelSportSession() },
                                onLogPastWorkout = { sport, startAgo, dur ->
                                    if (!hcGranted) onRequestHealthPermissions()
                                    else viewModel.logPastSportSession(sport, startAgo, dur)
                                },
                                previewPastWindow = { startAgo, dur -> viewModel.estimatePastWindowDelta(startAgo, dur) }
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
                                onOpenGoogleHealth = onOpenGoogleHealth,
                                onExportJson = { onShareJson(viewModel.buildExportJson()) },
                                onExportCsv = { onShareCsv(viewModel.buildExportCsv()) }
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
                                onFindRing = { viewModel.toggleFindMyRing() },
                                onSyncClock = { viewModel.bleManager.syncClock(); viewModel.showToast("Clock sync sent to ring") },
                                onPullRing = { viewModel.pullFromRingOnly() },
                                onAutoHrChange = { viewModel.setAutoHrInterval(it) },
                                onSelfieChange = { viewModel.setSelfieGesture(it) },
                                onAutoReconnectChange = { viewModel.setAutoReconnect(it) },
                                onAutoSpo2Change = { viewModel.setAutoSpo2Enabled(it) },
                                onUnitsChange = { viewModel.setMetricUnits(it) },
                                isBatteryUnrestricted = isBatteryUnrestricted,
                                onRequestBatteryUnrestricted = onRequestBatteryUnrestricted,
                                onRenameRing = { viewModel.setCustomRingName(it) },
                                onUpdateBodyProfile = { age, w, h, sex -> viewModel.setBodyProfile(age, w, h, sex) },
                                onToggleAlert = { key, on -> viewModel.setAlertToggle(key, on) },
                                onChangeHrThresholds = { hi, lo -> viewModel.setHrThresholds(hi, lo) },
                                onCalibrateStride = { viewModel.calibrateStrideFromGoogleFit() },
                                onResetStride = { viewModel.resetStrideCalibration() },
                                onPinWidget = { kind ->
                                    val ok = BanditWidgetUpdater.requestPinWidget(viewModel.getApplication(), kind)
                                    if (!ok) viewModel.showToast("Add Bandit widgets from your launcher's widget picker")
                                },
                                appUpdateInfo = appUpdateInfo,
                                isCheckingUpdate = isCheckingUpdate,
                                updateDownloadProgress = updateDownloadProgress,
                                onCheckUpdate = { viewModel.checkForAppUpdate(userInitiated = true) },
                                onInstallUpdate = { viewModel.downloadAndInstallUpdate() },
                                onToast = { viewModel.showToast(it) }
                            )
                        }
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
                .padding(bottom = 102.dp, start = 20.dp, end = 20.dp)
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

        // Terminal-framed floating pill navigation bar + animated circular quick-refresh button
        val dockRefreshSpin = if (isPullingRing) {
            val transition = rememberInfiniteTransition(label = "dockRefreshSpin")
            val a by transition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 850, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "dockSpinAngle"
            )
            a
        } else 0f

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(28.dp),
                color = c.bgCard,
                shadowElevation = if (c.isDark) 2.dp else 6.dp,
                border = BorderStroke(1.dp, c.borderSubtle)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DockItem(
                        label = "HOME",
                        icon = Icons.Rounded.Home,
                        selected = currentTab == BanditTab.TODAY,
                        onClick = { currentTab = BanditTab.TODAY },
                        modifier = Modifier.weight(1f)
                    )
                    DockItem(
                        label = "FIT",
                        icon = Icons.Rounded.DirectionsRun,
                        selected = currentTab == BanditTab.FITNESS,
                        onClick = {
                            currentTab = BanditTab.FITNESS
                            viewModel.refreshImportedWorkouts()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    DockItem(
                        label = "SYNC",
                        icon = Icons.Rounded.Sync,
                        selected = currentTab == BanditTab.SYNC,
                        onClick = { currentTab = BanditTab.SYNC },
                        modifier = Modifier.weight(1f)
                    )
                    DockItem(
                        label = "SET",
                        icon = Icons.Rounded.Settings,
                        selected = currentTab == BanditTab.RING,
                        onClick = { currentTab = BanditTab.RING },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Detached circular quick-refresh button with live rotation animation
            Surface(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .clickable(enabled = !isPullingRing) { viewModel.pullFromRingOnly() },
                shape = CircleShape,
                color = if (isPullingRing) c.accentVitals else c.bgCard,
                shadowElevation = if (c.isDark) 2.dp else 6.dp,
                border = BorderStroke(1.dp, if (isPullingRing) c.accentVitals else c.borderSubtle)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Pull latest ring data",
                        tint = if (isPullingRing) c.bgCanvas else c.textPrimary,
                        modifier = Modifier
                            .size(21.dp)
                            .graphicsLayer { rotationZ = dockRefreshSpin }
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
            .clip(RoundedCornerShape(22.dp))
            .background(if (selected) c.bgPill else Color.Transparent)
            .border(
                width = if (selected) 1.dp else 0.dp,
                color = if (selected) c.borderSubtle else Color.Transparent,
                shape = RoundedCornerShape(22.dp)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) c.textPrimary else c.textTertiary,
            modifier = Modifier.size(19.dp)
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            fontFamily = GeistMono,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            fontSize = 9.5.sp,
            letterSpacing = 0.5.sp,
            color = if (selected) c.textPrimary else c.textTertiary
        )
    }
}

@Composable
private fun BevelCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 18.dp,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable () -> Unit
) {
    val c = LocalBanditColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(cornerRadius),
        color = c.bgCard,
        border = BorderStroke(1.dp, c.borderSubtle),
        shadowElevation = 0.dp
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
    recovery: RecoveryBreakdown,
    hcGranted: Boolean,
    isSyncing: Boolean,
    isEstimatingBp: Boolean,
    isMeasuringHrr: Boolean,
    onMeasureHrr: () -> Unit,
    lastSyncTime: String,
    onSyncNow: () -> Unit,
    onMeasureHr: () -> Unit,
    onMeasureSpo2: () -> Unit,
    onEstimateBp: () -> Unit,
    onOpenFitness: () -> Unit,
    isPullingRing: Boolean,
    onPullRing: () -> Unit,
    importedWorkouts: List<ExternalWorkoutSession> = emptyList(),
    openSleepConfirm: Boolean = false,
    onConsumeOpenSleepConfirm: () -> Unit = {},
    onConfirmSleepWindow: (Long, Long) -> Unit = { _, _ -> },
    onResetSleepWindow: () -> Unit = {}
) {
    val todayDate = LocalDate.now()
    var selectedDate by remember { mutableStateOf(todayDate) }
    var activePopout by remember { mutableStateOf(TodayPopout.NONE) }
    val isToday = selectedDate == todayDate
    LaunchedEffect(openSleepConfirm) {
        if (openSleepConfirm) {
            selectedDate = todayDate
            activePopout = TodayPopout.SLEEP
            onConsumeOpenSleepConfirm()
        }
    }
    val confirmedSleepWin = settings.confirmedSleepWindowFor(todayDate)

    val savedTrends = remember(settings.dailyTrendsCsv) {
        BanditPreferences.parseDailyTrends(settings.dailyTrendsCsv)
    }
    val todayActiveCals = CalorieCalculator.estimateDailyActiveCalories(
        ringCalories = live.calories,
        steps = live.steps,
        storedHrTimed = live.storedHrTimed,
        age = settings.profileAge,
        weightKg = settings.profileWeightKg,
        heightCm = settings.profileHeightCm,
        sex = settings.profileSex
    )
    val todaySleepBlocks = remember(live.sleepBlocks, live.stepBlocks, live.storedHrTimed, todayDate, confirmedSleepWin) {
        BanditSleepEngine.resolveOvernightSleep(live.sleepBlocks, live.stepBlocks, live.storedHrTimed, todayDate, ZoneId.systemDefault(), confirmedSleepWin)
    }
    val todayPoint = DailyTrendPoint(
        dateIso = todayDate.toString(),
        sleepMinutes = BanditSleepEngine.asleepMinutes(todaySleepBlocks),
        readinessScore = recovery.readinessScore ?: 0,
        rhrBpm = recovery.rhrBpm ?: 0,
        strainScore = recovery.strainScore,
        steps = live.steps,
        calories = todayActiveCals,
        deepMinutes = todaySleepBlocks.sumOf { b -> b.samples.count { it == SleepStageSample.DEEP } },
        remMinutes = todaySleepBlocks.sumOf { b -> b.samples.count { it == SleepStageSample.REM } },
        spo2Pct = live.spo2Percent ?: 0
    )
    val allPointsByDate = remember(savedTrends, todayPoint) {
        val m = savedTrends.associateBy { it.dateIso }.toMutableMap()
        m[todayDate.toString()] = todayPoint
        m
    }
    val selectedPoint = allPointsByDate[selectedDate.toString()] ?: DailyTrendPoint(
        dateIso = selectedDate.toString(),
        sleepMinutes = 0,
        readinessScore = 0,
        rhrBpm = 0,
        strainScore = 0,
        steps = 0
    )
    val previousPoint = allPointsByDate[selectedDate.minusDays(1).toString()]
    val last7Points = (1L..7L).mapNotNull { allPointsByDate[selectedDate.minusDays(it).toString()] }
    val avg7dPoint = if (last7Points.isNotEmpty()) {
        val rhrVals = last7Points.map { it.rhrBpm }.filter { it > 0 }
        val rdVals = last7Points.map { it.readinessScore }.filter { it > 0 }
        DailyTrendPoint(
            dateIso = "7d avg",
            sleepMinutes = last7Points.map { it.sleepMinutes }.average().toInt(),
            readinessScore = if (rdVals.isNotEmpty()) rdVals.average().toInt() else 0,
            rhrBpm = if (rhrVals.isNotEmpty()) rhrVals.average().toInt() else 0,
            strainScore = last7Points.map { it.strainScore }.average().toInt(),
            steps = last7Points.map { it.steps }.average().toInt(),
            calories = last7Points.map { it.calories }.average().toInt()
        )
    } else null

    val effectiveRecovery = if (isToday) recovery else {
        val slScore = if (selectedPoint.sleepMinutes > 0) ((selectedPoint.sleepMinutes / 450f) * 100f).toInt().coerceIn(0, 100) else null
        RecoveryBreakdown(
            sleepScore = slScore,
            readinessScore = selectedPoint.readinessScore.takeIf { it > 0 },
            strainScore = selectedPoint.strainScore,
            statusLabel = if (selectedPoint.readinessScore >= 70) "Ready" else if (selectedPoint.steps > 0) "Logged" else "No Data",
            rhrBpm = selectedPoint.rhrBpm.takeIf { it > 0 },
            rhrBaseline7d = avg7dPoint?.rhrBpm?.takeIf { it > 0 },
            deepSleepPct = if (selectedPoint.sleepMinutes > 0 && selectedPoint.deepMinutes > 0) (selectedPoint.deepMinutes * 100 / selectedPoint.sleepMinutes) else null,
            spo2Pct = selectedPoint.spo2Pct.takeIf { it > 0 }
        )
    }

    val fullAnalytics = remember(live, settings, effectiveRecovery, savedTrends, importedWorkouts) {
        BanditHealthAnalytics.compute(
            live = live,
            settings = settings,
            recovery = effectiveRecovery,
            trends = savedTrends,
            todayWorkouts = importedWorkouts
        )
    }

    val left: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val estBounds = remember(todaySleepBlocks) { BanditSleepEngine.estimatedWindowBounds(todaySleepBlocks) }
            val showMorningConfirm = isToday &&
                confirmedSleepWin == null &&
                estBounds != null &&
                todaySleepBlocks.isNotEmpty() &&
                LocalTime.now().hour in 4..16
            if (showMorningConfirm && estBounds != null) {
                val zone = remember { ZoneId.systemDefault() }
                val hmFmt = remember { DateTimeFormatter.ofPattern("HH:mm") }
                val bedStr = Instant.ofEpochSecond(estBounds.first).atZone(zone).format(hmFmt)
                val wakeStr = Instant.ofEpochSecond(estBounds.second).atZone(zone).format(hmFmt)
                val estMin = BanditSleepEngine.asleepMinutes(todaySleepBlocks)
                val c = LocalBanditColors.current
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = c.bgCard,
                    border = BorderStroke(1.dp, c.accentSleep.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 15.dp, vertical = 13.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "CONFIRM LAST NIGHT'S SLEEP",
                                fontFamily = GeistMono,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 10.5.sp,
                                letterSpacing = 0.6.sp,
                                color = c.accentSleep
                            )
                            Text(
                                text = "${estMin / 60}h ${estMin % 60}m",
                                fontFamily = GeistMono,
                                fontSize = 11.sp,
                                color = c.textSecondary
                            )
                        }
                        Text(
                            text = "Estimated $bedStr → $wakeStr. Confirm or adjust your in-bed & wake times so Bandit can lock your sleep stages.",
                            fontFamily = GeistSans,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = c.textSecondary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(c.accentSleep.copy(alpha = 0.18f))
                                    .border(1.dp, c.accentSleep.copy(alpha = 0.55f), RoundedCornerShape(11.dp))
                                    .clickable { onConfirmSleepWindow(estBounds.first, estBounds.second) }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "CONFIRM",
                                    fontFamily = GeistMono,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp,
                                    letterSpacing = 0.5.sp,
                                    color = c.accentSleep
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(c.bgPill)
                                    .border(1.dp, c.borderSubtle, RoundedCornerShape(11.dp))
                                    .clickable { activePopout = TodayPopout.SLEEP }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "ADJUST TIMES",
                                    fontFamily = GeistMono,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 11.sp,
                                    letterSpacing = 0.5.sp,
                                    color = c.textPrimary
                                )
                            }
                        }
                    }
                }
            }
            BevelHeroTrioCard(
                live = live,
                recovery = effectiveRecovery,
                overrideSleepMinutes = if (isToday) null else selectedPoint.sleepMinutes,
                overrideSteps = if (isToday) null else selectedPoint.steps,
                confirmedSleepWindow = confirmedSleepWin,
                onOpenStrain = { activePopout = TodayPopout.ACTIVITY },
                onOpenRecovery = { activePopout = TodayPopout.HEART_RATE },
                onOpenSleep = { activePopout = TodayPopout.SLEEP }
            )
            BevelZoneCardioHeroCard(
                analytics = fullAnalytics,
                settings = settings,
                isMeasuringHrr = isMeasuringHrr,
                onMeasureHrr = onMeasureHrr,
                onOpenHr = onOpenFitness
            )
            BevelVitalsAndEnergySection(
                live = live,
                recovery = effectiveRecovery,
                analytics = fullAnalytics,
                lastSyncTime = lastSyncTime,
                onOpenHr = { activePopout = TodayPopout.HEART_RATE }
            )
            HealthConnectQuickCard(
                hcGranted = hcGranted,
                isSyncing = isSyncing,
                lastSyncTime = lastSyncTime,
                activeMetricsCount = listOf(
                    settings.syncHeartRate,
                    settings.syncRestingHeartRate,
                    settings.syncSpo2,
                    settings.syncSleep,
                    settings.syncSteps,
                    settings.syncCalories,
                    settings.syncVo2Max,
                    settings.syncBloodPressure,
                    settings.syncBodyProfile,
                    settings.syncBmr
                ).count { it },
                onSyncNow = onSyncNow
            )
        }
    }
    val right: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            BevelBaselineStatusBanner(baseline = fullAnalytics.baseline)
            HealthMonitorGrid(
                live = live,
                settings = settings,
                recovery = recovery,
                isEstimatingBp = isEstimatingBp,
                metricUnits = settings.metricUnits,
                onMeasureHr = onMeasureHr,
                onMeasureSpo2 = onMeasureSpo2,
                onEstimateBp = onEstimateBp,
                selectedPoint = selectedPoint,
                isToday = isToday,
                onOpenSleepPopout = { activePopout = TodayPopout.SLEEP },
                onOpenHrPopout = { activePopout = TodayPopout.HEART_RATE },
                onOpenActivityPopout = { activePopout = TodayPopout.ACTIVITY },
                onOpenSpo2Popout = { activePopout = TodayPopout.SPO2 }
            )
            SevenDayTrendsCard(
                trends = BanditPreferences.parseDailyTrends(settings.dailyTrendsCsv),
                live = live,
                recovery = recovery,
                confirmedSleepWindow = confirmedSleepWin
            )
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        DaySwitcherBar(
            selectedDate = selectedDate,
            todayDate = todayDate,
            isPullingRing = isPullingRing,
            onPrevDay = { selectedDate = selectedDate.minusDays(1) },
            onNextDay = { if (selectedDate < todayDate) selectedDate = selectedDate.plusDays(1) },
            onJumpToday = { selectedDate = todayDate },
            onOpenCompare = { activePopout = TodayPopout.COMPARE },
            onPullRing = onPullRing
        )
        if (isFoldWide) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
                Box(Modifier.weight(1f)) { left() }
                Box(Modifier.weight(1f)) { right() }
            }
        } else {
            left()
            right()
        }
    }

    val dayFmt = remember { DateTimeFormatter.ofPattern("EEE d MMM") }
    when (activePopout) {
        TodayPopout.COMPARE -> DayComparePopout(
            selectedLabel = if (isToday) "Today" else selectedDate.format(dayFmt),
            selectedPoint = selectedPoint,
            previousPoint = previousPoint,
            avg7dPoint = avg7dPoint,
            onDismiss = { activePopout = TodayPopout.NONE }
        )
        TodayPopout.SLEEP -> SleepDetailPopout(
            live = live,
            selectedPoint = selectedPoint,
            isToday = isToday,
            sleepGoalMinutes = settings.sleepGoalMinutes,
            sleepDepth = fullAnalytics.sleepDepth,
            confirmedWindow = confirmedSleepWin,
            onConfirmSleepWindow = onConfirmSleepWindow,
            onResetSleepWindow = onResetSleepWindow,
            onDismiss = { activePopout = TodayPopout.NONE }
        )
        TodayPopout.HEART_RATE -> HeartRateDetailPopout(
            live = live,
            settings = settings,
            recovery = recovery,
            onMeasureHr = onMeasureHr,
            onDismiss = { activePopout = TodayPopout.NONE }
        )
        TodayPopout.ACTIVITY -> ActivityDetailPopout(
            live = live,
            settings = settings,
            selectedPoint = selectedPoint,
            isToday = isToday,
            cadence = fullAnalytics.cadence,
            onDismiss = { activePopout = TodayPopout.NONE }
        )
        TodayPopout.SPO2 -> Spo2DetailPopout(
            live = live,
            settings = settings,
            onMeasureSpo2 = onMeasureSpo2,
            onDismiss = { activePopout = TodayPopout.NONE }
        )
        TodayPopout.NONE -> Unit
    }
}

@Composable
private fun DailyOverviewCard(
    live: RingLiveData,
    recovery: RecoveryBreakdown,
    overrideSleepMinutes: Int? = null,
    overrideSteps: Int? = null
) {
    val c = LocalBanditColors.current
    val sleepMinutes = overrideSleepMinutes ?: (live.sleepBlocks.size * 15)
    val displaySteps = overrideSteps ?: live.steps
    val sleepSub = if (sleepMinutes > 0) "${sleepMinutes / 60}h ${sleepMinutes % 60}m" else "No sleep"
    val rhrDeltaText = if (recovery.rhrBpm != null && recovery.rhrBaseline7d != null) {
        val diff = recovery.rhrBpm - recovery.rhrBaseline7d
        val sign = if (diff > 0) "+" else ""
        "RHR ${recovery.rhrBpm} (${sign}${diff} vs 7d)"
    } else if (recovery.rhrBpm != null) {
        "RHR ${recovery.rhrBpm} bpm"
    } else {
        "RHR pending"
    }

    BevelCard {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Daily Readiness", fontFamily = GeistSans, fontSize = 12.sp, color = c.textSecondary)
                    Text(
                        text = when (recovery.statusLabel) {
                            "Peak" -> "Primed for high output"
                            "Ready" -> "Good balance today"
                            "Moderate" -> "Pace your effort"
                            "Recover" -> "Prioritise rest today"
                            else -> if (live.connectionState == ConnectionState.CONNECTED) "Gathering baseline…" else "Connect ring to score"
                        },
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
                        text = recovery.statusLabel,
                        fontFamily = GeistMono,
                        fontSize = 11.sp,
                        color = when (recovery.statusLabel) {
                            "Peak", "Ready" -> c.accentVitals
                            "Moderate" -> c.accentActivity
                            "Recover" -> c.accentSleep
                            else -> c.textSecondary
                        }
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
                    valueText = recovery.sleepScore?.let { "$it%" } ?: "—",
                    subText = sleepSub,
                    progress = (recovery.sleepScore ?: 0) / 100f,
                    accent = c.accentSleep
                )
                CircularGauge(
                    label = "Readiness",
                    valueText = recovery.readinessScore?.let { "$it%" } ?: "—",
                    subText = recovery.rhrBpm?.let { "RHR $it" } ?: "tap HR",
                    progress = (recovery.readinessScore ?: 0) / 100f,
                    accent = c.accentVitals
                )
                CircularGauge(
                    label = "Strain",
                    valueText = "${recovery.strainScore}%",
                    subText = if (displaySteps >= 1000) String.format("%.1fk", displaySteps / 1000f) else "$displaySteps",
                    progress = recovery.strainScore / 100f,
                    accent = c.accentActivity
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DriverChip(rhrDeltaText, Modifier.weight(1f))
                DriverChip(recovery.deepSleepPct?.let { "Deep $it%" } ?: "Deep —", Modifier.weight(0.7f))
                DriverChip(recovery.spo2Pct?.let { "SpO₂ $it%" } ?: "SpO₂ —", Modifier.weight(0.7f))
            }
        }
    }
}

@Composable
private fun DriverChip(text: String, modifier: Modifier = Modifier) {
    val c = LocalBanditColors.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(c.bgCanvas)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontFamily = GeistMono,
            fontSize = 10.sp,
            color = c.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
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
private fun SportSessionCard(
    live: RingLiveData,
    settings: BanditSettings,
    isSyncing: Boolean,
    onStartWorkout: (SportOption) -> Unit,
    onFinishWorkout: () -> Unit,
    onCancelWorkout: () -> Unit,
    onLogPastWorkout: (SportOption, Int, Int) -> Unit,
    previewPastWindow: (Int, Int) -> Triple<Int, Int, Int>
) {
    val c = LocalBanditColors.current
    val context = LocalContext.current
    var selectedSport by remember { mutableStateOf(SportOption.FUTSAL) }
    var showSportPicker by remember { mutableStateOf(false) }
    var logPastMode by remember { mutableStateOf(false) }

    val nowTime = LocalTime.now()
    val nowTotalMin = (nowTime.hour * 60 + nowTime.minute).coerceAtLeast(15)
    val defaultEndMin = (nowTotalMin / 5) * 5
    val defaultStartMin = (defaultEndMin - 60).coerceAtLeast(0)
    var pastStartMinOfDay by remember { mutableStateOf(defaultStartMin) }
    var pastEndMinOfDay by remember { mutableStateOf(defaultEndMin.coerceAtLeast(defaultStartMin + 5)) }

    val activeSportName = settings.activeWorkoutSport
    val isActive = activeSportName != null

    BevelCard(contentPadding = PaddingValues(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (isActive) "Active Session · ${runCatching { SportOption.valueOf(activeSportName!!) }.getOrDefault(SportOption.FUTSAL).label}" else "Sport / Workout",
                        fontFamily = GeistSans,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        color = c.textPrimary
                    )
                    Text(
                        text = if (isActive) {
                            val activeSport = runCatching { SportOption.valueOf(activeSportName!!) }.getOrDefault(SportOption.FUTSAL)
                            val mins = ((Instant.now().epochSecond - settings.activeWorkoutStartEpoch).coerceAtLeast(0) / 60)
                            val dSteps = (live.steps - settings.activeWorkoutStartSteps).coerceAtLeast(0)
                            val rawDDist = (live.distanceMeters - settings.activeWorkoutStartDist).coerceAtLeast(0)
                            val dDist = if (dSteps > 0 && settings.calibratedStrideMeters in 0.45f..1.45f) settings.effectiveDistanceMeters(dSteps, rawDDist) else rawDDist
                            val dCals = (live.calories - settings.activeWorkoutStartCals).coerceAtLeast(0)
                            val distStr = if (settings.metricUnits) String.format("%.2f km", dDist / 1000f) else String.format("%.2f mi", (dDist / 1000f) * 0.621371f)
                            val bits = mutableListOf("${mins}m elapsed")
                            if (activeSport.trackSteps) bits += "+$dSteps steps"
                            if (activeSport.trackDistance) bits += distStr
                            bits += "$dCals kcal"
                            bits.joinToString(" · ")
                        } else {
                            when {
                                selectedSport.trackDistance && selectedSport.trackSteps -> "Tracks time, HR, steps, distance & kcal"
                                selectedSport.trackDistance -> "Tracks time, HR, distance & kcal"
                                else -> "Tracks time, HR & kcal"
                            }
                        },
                        fontFamily = GeistSans,
                        fontSize = 12.sp,
                        color = if (isActive) c.accentActivity else c.textSecondary
                    )
                }
                if (isActive) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(c.accentActivity.copy(alpha = 0.18f))
                            .padding(horizontal = 9.dp, vertical = 3.dp)
                    ) {
                        Text("REC", fontFamily = GeistMono, fontWeight = FontWeight.SemiBold, fontSize = 10.sp, color = c.accentActivity)
                    }
                }
            }

            if (!isActive) {
                // Compact Sport Selector Dropdown Row -> opens opaque terminal picker popout
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(c.bgPill)
                        .border(1.dp, c.borderSubtle, RoundedCornerShape(14.dp))
                        .clickable { showSportPicker = true }
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = "WORKOUT TYPE",
                            fontFamily = GeistMono,
                            fontSize = 9.5.sp,
                            letterSpacing = 0.6.sp,
                            color = c.textTertiary
                        )
                        Text(
                            text = selectedSport.label,
                            fontFamily = GeistSans,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            color = c.textPrimary
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "CHANGE",
                            fontFamily = GeistMono,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.sp,
                            color = c.accentGoogle
                        )
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Select workout",
                            tint = c.accentGoogle,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.bgPill)
                        .border(1.dp, c.borderSubtle, RoundedCornerShape(12.dp))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(false to "START NOW", true to "LOG PAST").forEach { (isPast, label) ->
                        val active = logPastMode == isPast
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (active) c.bgCard else Color.Transparent)
                                .clickable { logPastMode = isPast }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontFamily = GeistMono,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 10.5.sp,
                                letterSpacing = 0.4.sp,
                                color = if (active) c.textPrimary else c.textSecondary
                            )
                        }
                    }
                }

                if (!logPastMode) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(c.textPrimary)
                            .clickable { onStartWorkout(selectedSport) }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "START ${selectedSport.label.uppercase()} SESSION",
                            fontFamily = GeistMono,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.5.sp,
                            letterSpacing = 0.5.sp,
                            color = c.bgCanvas
                        )
                    }
                } else {
                    val safeEnd = pastEndMinOfDay.coerceIn(5, nowTotalMin)
                    val safeStart = pastStartMinOfDay.coerceIn(0, (safeEnd - 5).coerceAtLeast(0))
                    val computedDuration = (safeEnd - safeStart).coerceAtLeast(5)
                    val computedStartAgo = (nowTotalMin - safeStart).coerceAtLeast(5)
                    val startStr = "%02d:%02d".format(safeStart / 60, safeStart % 60)
                    val endStr = "%02d:%02d".format(safeEnd / 60, safeEnd % 60)

                    val (estSteps, estDist, estCals) = previewPastWindow(computedStartAgo, computedDuration)
                    val estDistStr = if (settings.metricUnits) String.format("%.2f km", estDist / 1000f) else String.format("%.2f mi", (estDist / 1000f) * 0.621371f)

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        // Start & End Wall-Clock Time Pickers (equal height side-by-side)
                        Row(
                            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Start Time Tile
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(c.bgPill)
                                    .border(1.dp, c.borderSubtle, RoundedCornerShape(14.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("START TIME", fontFamily = GeistMono, fontSize = 9.5.sp, letterSpacing = 0.5.sp, color = c.textTertiary)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(c.bgCard)
                                        .border(1.dp, c.borderSubtle, RoundedCornerShape(10.dp))
                                        .clickable {
                                            TimePickerDialog(
                                                context,
                                                { _, h, m ->
                                                    val picked = (h * 60 + m).coerceIn(0, (nowTotalMin - 5).coerceAtLeast(0))
                                                    pastStartMinOfDay = picked
                                                    if (pastEndMinOfDay <= picked + 5) {
                                                        pastEndMinOfDay = (picked + 30).coerceAtMost(nowTotalMin)
                                                    }
                                                },
                                                safeStart / 60,
                                                safeStart % 60,
                                                true
                                            ).show()
                                        }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(startStr, fontFamily = GeistMono, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = c.textPrimary)
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(c.bgCard)
                                            .clickable { pastStartMinOfDay = (safeStart - 15).coerceAtLeast(0) }
                                            .padding(vertical = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) { Text("−15m", fontFamily = GeistMono, fontSize = 10.sp, color = c.textSecondary) }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(c.bgCard)
                                            .clickable { pastStartMinOfDay = (safeStart + 15).coerceAtMost((safeEnd - 5).coerceAtLeast(0)) }
                                            .padding(vertical = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) { Text("+15m", fontFamily = GeistMono, fontSize = 10.sp, color = c.textSecondary) }
                                }
                            }

                            // End Time Tile
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(c.bgPill)
                                    .border(1.dp, c.borderSubtle, RoundedCornerShape(14.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("END TIME", fontFamily = GeistMono, fontSize = 9.5.sp, letterSpacing = 0.5.sp, color = c.textTertiary)
                                    Text("${computedDuration}m", fontFamily = GeistMono, fontWeight = FontWeight.SemiBold, fontSize = 9.5.sp, color = c.accentGoogle)
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(c.bgCard)
                                        .border(1.dp, c.borderSubtle, RoundedCornerShape(10.dp))
                                        .clickable {
                                            TimePickerDialog(
                                                context,
                                                { _, h, m ->
                                                    val picked = (h * 60 + m).coerceIn(5, nowTotalMin)
                                                    pastEndMinOfDay = picked
                                                    if (pastStartMinOfDay >= picked - 5) {
                                                        pastStartMinOfDay = (picked - 30).coerceAtLeast(0)
                                                    }
                                                },
                                                safeEnd / 60,
                                                safeEnd % 60,
                                                true
                                            ).show()
                                        }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(endStr, fontFamily = GeistMono, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = c.textPrimary)
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(c.bgCard)
                                            .clickable { pastEndMinOfDay = (safeEnd - 15).coerceAtLeast(safeStart + 5) }
                                            .padding(vertical = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) { Text("−15m", fontFamily = GeistMono, fontSize = 10.sp, color = c.textSecondary) }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(c.bgCard)
                                            .clickable { pastEndMinOfDay = (safeEnd + 15).coerceAtMost(nowTotalMin) }
                                            .padding(vertical = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) { Text("+15m", fontFamily = GeistMono, fontSize = 10.sp, color = c.textSecondary) }
                                }
                            }
                        }

                        Text(
                            text = buildString {
                                val bits = mutableListOf<String>()
                                if (selectedSport.trackSteps) bits += "+$estSteps steps"
                                if (selectedSport.trackDistance) bits += estDistStr
                                bits += "$estCals kcal"
                                append("$startStr–$endStr (${computedDuration}m) // ")
                                append(bits.joinToString(" · "))
                            },
                            fontFamily = GeistMono,
                            fontSize = 10.5.sp,
                            color = c.accentVitals
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(c.textPrimary)
                                .clickable(enabled = !isSyncing) { onLogPastWorkout(selectedSport, computedStartAgo, computedDuration) }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isSyncing) "SYNCING…" else "LOG ${selectedSport.label.uppercase()} ($startStr–$endStr)",
                                fontFamily = GeistMono,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.5.sp,
                                letterSpacing = 0.5.sp,
                                color = c.bgCanvas
                            )
                        }
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(c.accentVitals)
                            .clickable(enabled = !isSyncing, onClick = onFinishWorkout)
                            .padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isSyncing) "Syncing…" else "Finish & Sync to Fit",
                            fontFamily = GeistSans,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            color = Color(0xFF06281E)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(c.bgPill)
                            .clickable(onClick = onCancelWorkout)
                            .padding(horizontal = 16.dp, vertical = 11.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Discard", fontFamily = GeistSans, fontWeight = FontWeight.Medium, fontSize = 12.sp, color = c.textSecondary)
                    }
                }
            }
        }
    }

    if (showSportPicker) {
        BanditBottomSheetPopout(
            title = "Select Workout",
            subtitle = "Choose the sport type to track or log to Google Health",
            heroTint = c.accentActivity,
            onDismiss = { showSportPicker = false }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SportOption.entries.forEach { opt ->
                    val active = selectedSport == opt
                    val tracks = when {
                        opt.trackDistance && opt.trackSteps -> "Time · HR · Steps · Distance · kcal"
                        opt.trackDistance -> "Time · HR · Distance · kcal"
                        else -> "Time · HR · kcal"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (active) c.bgCard else c.bgPill)
                            .border(1.dp, if (active) c.accentActivity else c.borderSubtle, RoundedCornerShape(14.dp))
                            .clickable {
                                selectedSport = opt
                                showSportPicker = false
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = opt.label,
                                fontFamily = GeistSans,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                color = c.textPrimary
                            )
                            Text(
                                text = tracks,
                                fontFamily = GeistMono,
                                fontSize = 10.sp,
                                color = c.textTertiary
                            )
                        }
                        if (active) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(c.accentActivity.copy(alpha = 0.18f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text("ACTIVE", fontFamily = GeistMono, fontWeight = FontWeight.SemiBold, fontSize = 9.5.sp, color = c.accentActivity)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HealthMonitorGrid(
    live: RingLiveData,
    settings: BanditSettings,
    recovery: RecoveryBreakdown,
    isEstimatingBp: Boolean,
    metricUnits: Boolean,
    onMeasureHr: () -> Unit,
    onMeasureSpo2: () -> Unit,
    onEstimateBp: () -> Unit,
    selectedPoint: DailyTrendPoint,
    isToday: Boolean,
    onOpenSleepPopout: () -> Unit,
    onOpenHrPopout: () -> Unit,
    onOpenActivityPopout: () -> Unit,
    onOpenSpo2Popout: () -> Unit
) {
    val c = LocalBanditColors.current
    val confirmedSleepWin = settings.confirmedSleepWindowFor()
    val overnightSleepBlocks = remember(live.sleepBlocks, live.stepBlocks, live.storedHrTimed, confirmedSleepWin) { BanditSleepEngine.resolveOvernightSleep(live.sleepBlocks, live.stepBlocks, live.storedHrTimed, LocalDate.now(), ZoneId.systemDefault(), confirmedSleepWin) }
    val deepMin = if (isToday) overnightSleepBlocks.sumOf { b -> b.samples.count { it == SleepStageSample.DEEP } } else selectedPoint.deepMinutes
    val remMin = if (isToday) overnightSleepBlocks.sumOf { b -> b.samples.count { it == SleepStageSample.REM } } else selectedPoint.remMinutes
    val totalSleep = if (isToday) BanditSleepEngine.asleepMinutes(overnightSleepBlocks) else selectedPoint.sleepMinutes
    val lightMin = if (isToday) overnightSleepBlocks.sumOf { b -> b.samples.count { it == SleepStageSample.LIGHT } } else (totalSleep - deepMin - remMin).coerceAtLeast(0)
    val displaySteps = if (isToday) live.steps else selectedPoint.steps
    val displayActiveCals = if (isToday) {
        CalorieCalculator.estimateDailyActiveCalories(
            ringCalories = live.calories,
            steps = live.steps,
            storedHrTimed = live.storedHrTimed,
            age = settings.profileAge,
            weightKg = settings.profileWeightKg,
            heightCm = settings.profileHeightCm,
            sex = settings.profileSex
        )
    } else selectedPoint.calories
    val displayDistMeters = settings.effectiveDistanceMeters(displaySteps, if (isToday) live.distanceMeters else 0)
    val distStr = if (metricUnits) {
        String.format("%.2f km", displayDistMeters / 1000f)
    } else {
        String.format("%.2f mi", (displayDistMeters / 1000f) * 0.621371f)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Health Monitor", fontFamily = GeistSans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = c.textPrimary)
            Text("Live Sensors", fontFamily = GeistSans, fontSize = 11.sp, color = c.textTertiary)
        }

        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Heart Rate Tile (tap for popout)
            BevelCard(
                modifier = Modifier.weight(1f).fillMaxHeight().clickable(onClick = onOpenHrPopout),
                contentPadding = PaddingValues(15.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        Text(
                            text = if (live.measuringHr) "Hold still · scanning (~30s)…" else "Auto 10m · Live ~30s",
                            fontFamily = GeistSans,
                            fontSize = 10.sp,
                            color = c.textTertiary,
                            maxLines = 1
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    PillActionButton(
                        text = if (live.measuringHr) "Stop (~30s)" else "Measure (~30s)",
                        onClick = onMeasureHr
                    )
                }
            }

            // SpO2 Tile (tap for popout)
            BevelCard(
                modifier = Modifier.weight(1f).fillMaxHeight().clickable(onClick = onOpenSpo2Popout),
                contentPadding = PaddingValues(15.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        val spo2BarProg = live.spo2Percent?.let { ((it - 80f) / 20f).coerceIn(0.05f, 1f) } ?: 0f
                        DotMatrixBar(progress = spo2BarProg, color = c.accentGoogle, columns = 14, rows = 1, height = 8.dp)
                        Text(
                            text = if (live.measuringSpo2) "Rest flat · scanning (~40s)…" else if (settings.autoSpo2Enabled) "Auto still · Live ~40s" else "Manual ~40s · rest flat",
                            fontFamily = GeistSans,
                            fontSize = 10.sp,
                            color = c.textTertiary,
                            maxLines = 1
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    PillActionButton(
                        text = if (live.measuringSpo2) "Stop (~40s)" else "Check (~40s)",
                        onClick = onMeasureSpo2
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Sleep Tile (tap for popout)
            BevelCard(
                modifier = Modifier.weight(1f).fillMaxHeight().clickable(onClick = onOpenSleepPopout),
                contentPadding = PaddingValues(15.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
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
                    val deepFrac = if (totalSleep > 0) (deepMin.toFloat() / totalSleep).coerceIn(0.04f, 0.85f) else 0.25f
                    val remFrac = if (totalSleep > 0 && remMin > 0) (remMin.toFloat() / totalSleep).coerceIn(0.04f, 0.4f) else 0f
                    val lightFrac = if (totalSleep > 0) (lightMin.toFloat() / totalSleep).coerceIn(0.04f, 0.92f) else 0.75f
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(CircleShape)
                            .background(c.bgPill),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Box(Modifier.weight(deepFrac).fillMaxSize().background(Color(0xFF6366F1)))
                        if (remFrac > 0f) {
                            Box(Modifier.weight(remFrac).fillMaxSize().background(Color(0xFF38BDF8)))
                        }
                        Box(Modifier.weight(lightFrac).fillMaxSize().background(Color(0xFFA5B4FC)))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("D ${deepMin}m", fontFamily = GeistMono, fontSize = 9.5.sp, maxLines = 1, softWrap = false, color = Color(0xFF818CF8))
                        Text("~REM ${remMin}m", fontFamily = GeistMono, fontSize = 9.5.sp, maxLines = 1, softWrap = false, color = Color(0xFF38BDF8))
                        Text("L ${lightMin}m", fontFamily = GeistMono, fontSize = 9.5.sp, maxLines = 1, softWrap = false, color = c.textTertiary)
                    }
                    Text("Overnight · auto-detected", fontFamily = GeistSans, fontSize = 10.sp, color = c.textTertiary)
                }
            }

            // Steps Tile (tap for popout)
            BevelCard(
                modifier = Modifier.weight(1f).fillMaxHeight().clickable(onClick = onOpenActivityPopout),
                contentPadding = PaddingValues(15.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Steps", fontFamily = GeistSans, fontSize = 12.sp, color = c.textSecondary)
                        Box(Modifier.size(7.dp).clip(CircleShape).background(c.accentActivity))
                    }
                    Text(
                        text = String.format("%,d", displaySteps),
                        fontFamily = GeistMono,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 20.sp,
                        color = c.textPrimary
                    )
                    val pct = (displaySteps / 8000f).coerceIn(0.03f, 1f)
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
                        Text("$displayActiveCals kcal", fontFamily = GeistMono, fontSize = 10.sp, color = c.textTertiary)
                    }
                    Text("Updates every 15m", fontFamily = GeistSans, fontSize = 10.sp, color = c.textTertiary)
                }
            }
        }

        // Dedicated Resting Heart Rate Card (auto-derived from quiet HR, synced to Health Connect)
        BevelCard(contentPadding = PaddingValues(15.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(c.accentVitals))
                        Text("Resting Heart Rate", fontFamily = GeistSans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = c.textPrimary)
                        if (settings.syncRestingHeartRate) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(c.bgPill)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text("Synced", fontFamily = GeistMono, fontSize = 9.sp, color = c.textSecondary)
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = recovery.rhrBpm?.toString() ?: "—",
                            fontFamily = GeistMono,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 20.sp,
                            color = c.textPrimary
                        )
                        Text("bpm", fontFamily = GeistSans, fontSize = 12.sp, color = c.textSecondary, modifier = Modifier.padding(bottom = 2.dp))
                    }
                    val rhrSub = when {
                        recovery.rhrBpm != null && recovery.rhrBaseline7d != null -> {
                            val diff = recovery.rhrBpm - recovery.rhrBaseline7d
                            val sign = if (diff > 0) "+" else ""
                            "7d avg ${recovery.rhrBaseline7d} bpm (${sign}${diff}) · Auto from 10m HR"
                        }
                        recovery.rhrBpm != null -> "Auto from 10m quiet HR · Ready to sync"
                        else -> "Auto from 10m quiet HR · Or tap to sample (~30s)"
                    }
                    Text(
                        text = rhrSub,
                        fontFamily = GeistSans,
                        fontSize = 10.sp,
                        lineHeight = 13.sp,
                        color = c.textTertiary
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.bgPill)
                        .clickable(onClick = onMeasureHr)
                        .padding(horizontal = 12.dp, vertical = 9.dp)
                ) {
                    Text(
                        text = if (live.measuringHr) "Scanning…" else "Sample (~30s)",
                        fontFamily = GeistSans,
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.5.sp,
                        color = c.textPrimary
                    )
                }
            }
        }

        // In-App-Only Rough Estimated Blood Pressure Card (explicitly NOT synced to Google Health)
        BevelCard(contentPadding = PaddingValues(15.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Est. Blood Pressure", fontFamily = GeistSans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = c.textPrimary)
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(c.bgPill)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(if (settings.syncBloodPressure) "Sync On" else "In-App", fontFamily = GeistMono, fontSize = 9.sp, color = if (settings.syncBloodPressure) c.accentVitals else c.textSecondary)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    val bpText = if (settings.lastBpSystolic != null && settings.lastBpDiastolic != null) {
                        "${settings.lastBpSystolic}/${settings.lastBpDiastolic} mmHg"
                    } else {
                        "— / — mmHg"
                    }
                    Text(bpText, fontFamily = GeistMono, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = c.textPrimary)
                    Text(
                        text = buildString {
                            append(if (settings.syncBloodPressure) "~5s rough estimate · Syncs to Health Connect" else "~5s rough estimate · In-app only (toggle in Sync)")
                            if (settings.lastBpTimeLabel != null) append(" · ${settings.lastBpTimeLabel}")
                        },
                        fontFamily = GeistSans,
                        fontSize = 10.sp,
                        lineHeight = 13.sp,
                        color = c.textTertiary
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.bgPill)
                        .clickable(enabled = !isEstimatingBp, onClick = onEstimateBp)
                        .padding(horizontal = 12.dp, vertical = 9.dp)
                ) {
                    Text(
                        text = if (isEstimatingBp) "Reading…" else "Estimate (~5s)",
                        fontFamily = GeistSans,
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.5.sp,
                        color = c.textPrimary
                    )
                }
            }
        }
    }
}


private enum class TrendMetric(val label: String) {
    READINESS("Readiness"),
    SLEEP("Sleep"),
    RHR("RHR"),
    STEPS("Steps")
}

@Composable
private fun SevenDayTrendsCard(
    trends: List<DailyTrendPoint>,
    live: RingLiveData,
    recovery: RecoveryBreakdown,
    confirmedSleepWindow: Pair<Long, Long>? = null
) {
    val c = LocalBanditColors.current
    var selected by remember { mutableStateOf(TrendMetric.READINESS) }

    // Ensure today appears immediately even before the second day accumulates
    val todayDate = LocalDate.now()
    val todayIso = todayDate.toString()
    val displayPoints = remember(trends, live.steps, live.sleepBlocks.size, recovery.readinessScore, recovery.rhrBpm, confirmedSleepWindow) {
        val map = trends.associateBy { it.dateIso }.toMutableMap()
        val prevToday = map[todayIso]
        val resolvedMin = BanditSleepEngine.asleepMinutes(BanditSleepEngine.resolveOvernightSleep(live.sleepBlocks, live.stepBlocks, live.storedHrTimed, todayDate, ZoneId.systemDefault(), confirmedSleepWindow))
        map[todayIso] = DailyTrendPoint(
            dateIso = todayIso,
            sleepMinutes = if (confirmedSleepWindow != null) resolvedMin else maxOf(resolvedMin, prevToday?.sleepMinutes ?: 0),
            readinessScore = recovery.readinessScore ?: (prevToday?.readinessScore ?: 0),
            rhrBpm = recovery.rhrBpm ?: (prevToday?.rhrBpm ?: 0),
            strainScore = maxOf(recovery.strainScore, prevToday?.strainScore ?: 0),
            steps = maxOf(live.steps, prevToday?.steps ?: 0)
        )
        map.values.sortedBy { it.dateIso }.takeLast(7)
    }

    val accent = when (selected) {
        TrendMetric.READINESS -> c.accentVitals
        TrendMetric.SLEEP -> c.accentSleep
        TrendMetric.RHR -> c.accentGoogle
        TrendMetric.STEPS -> c.accentActivity
    }

    val rawValues = displayPoints.map { pt ->
        when (selected) {
            TrendMetric.READINESS -> pt.readinessScore.toFloat()
            TrendMetric.SLEEP -> (pt.sleepMinutes / 60f)
            TrendMetric.RHR -> pt.rhrBpm.toFloat()
            TrendMetric.STEPS -> pt.steps.toFloat()
        }
    }
    val maxVal = (rawValues.maxOrNull() ?: 1f).coerceAtLeast(1f)
    val avgNonZero = rawValues.filter { it > 0f }.let { if (it.isNotEmpty()) it.average() else null }
    val avgLabel = when (selected) {
        TrendMetric.READINESS -> avgNonZero?.let { "${it.roundToInt()}% avg" } ?: "Collecting"
        TrendMetric.SLEEP -> avgNonZero?.let { String.format("%.1fh avg", it) } ?: "Collecting"
        TrendMetric.RHR -> avgNonZero?.let { "${it.roundToInt()} bpm avg" } ?: "Collecting"
        TrendMetric.STEPS -> avgNonZero?.let { "${String.format("%,d", it.roundToInt())} avg" } ?: "Collecting"
    }

    BevelCard(contentPadding = PaddingValues(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Trends", fontFamily = GeistSans, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, letterSpacing = (-0.1).sp, color = c.textSecondary)
                Text(avgLabel, fontFamily = GeistMono, fontSize = 11.sp, color = accent)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.bgPill)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TrendMetric.entries.forEach { m ->
                    val active = selected == m
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (active) c.bgCard else Color.Transparent)
                            .clickable { selected = m }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(m.label, fontFamily = GeistSans, fontWeight = FontWeight.Medium, fontSize = 11.sp, color = if (active) c.textPrimary else c.textSecondary)
                    }
                }
            }

            // Minimal Bevel Bar Chart
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(86.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                val padCount = (7 - displayPoints.size).coerceAtLeast(0)
                repeat(padCount) {
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.65f)
                                .height(6.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(c.bgPill.copy(alpha = 0.45f))
                        )
                        Spacer(Modifier.height(6.dp))
                        Text("·", fontFamily = GeistMono, fontSize = 10.sp, color = c.textTertiary)
                    }
                }
                displayPoints.forEachIndexed { idx, pt ->
                    val v = rawValues[idx]
                    val frac = if (v > 0f) (v / maxVal).coerceIn(0.14f, 1f) else 0.08f
                    val dayTag = pt.dateIso.takeLast(2)
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.65f)
                                .height((62f * frac).dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (v > 0f) accent else c.bgPill)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(dayTag, fontFamily = GeistMono, fontSize = 10.sp, color = if (pt.dateIso == todayIso) c.textPrimary else c.textTertiary)
                    }
                }
            }

            if (displayPoints.size < 7) {
                Text(
                    text = "Day ${displayPoints.size} of 7 recorded · bars fill automatically as you sync",
                    fontFamily = GeistSans,
                    fontSize = 11.sp,
                    color = c.textTertiary
                )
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
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontFamily = GeistSans, fontWeight = FontWeight.Medium, fontSize = 11.sp, color = c.textPrimary)
    }
}

@Composable
private fun FitnessScreen(
    isFoldWide: Boolean,
    live: RingLiveData,
    settings: BanditSettings,
    recovery: RecoveryBreakdown,
    isSyncing: Boolean,
    isMeasuringHrr: Boolean,
    hcReadWorkoutsGranted: Boolean,
    isLoadingWorkouts: Boolean,
    importedWorkouts: List<ExternalWorkoutSession>,
    workoutDiagnostic: String = "",
    onMeasureHrr: () -> Unit,
    onGrantHealthPermissions: () -> Unit,
    onRefreshWorkouts: () -> Unit,
    onStartWorkout: (SportOption) -> Unit,
    onFinishWorkout: () -> Unit,
    onCancelWorkout: () -> Unit,
    onLogPastWorkout: (SportOption, Int, Int) -> Unit,
    previewPastWindow: (Int, Int) -> Triple<Int, Int, Int>
) {
    val savedTrends = remember(settings.dailyTrendsCsv) {
        BanditPreferences.parseDailyTrends(settings.dailyTrendsCsv)
    }
    val analytics = remember(live, settings, recovery, savedTrends, importedWorkouts) {
        BanditHealthAnalytics.compute(
            live = live,
            settings = settings,
            recovery = recovery,
            trends = savedTrends,
            todayWorkouts = importedWorkouts
        )
    }

    var showCardioPopout by remember { mutableStateOf(false) }
    var showSleepDebtPopout by remember { mutableStateOf(false) }
    var selectedWorkout by remember { mutableStateOf<ExternalWorkoutSession?>(null) }

    val left: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            BevelZoneCardioHeroCard(
                analytics = analytics,
                settings = settings,
                isMeasuringHrr = isMeasuringHrr,
                onMeasureHrr = onMeasureHrr,
                onOpenHr = { showCardioPopout = true }
            )
            SportSessionCard(
                live = live,
                settings = settings,
                isSyncing = isSyncing,
                onStartWorkout = onStartWorkout,
                onFinishWorkout = onFinishWorkout,
                onCancelWorkout = onCancelWorkout,
                onLogPastWorkout = onLogPastWorkout,
                previewPastWindow = previewPastWindow
            )
        }
    }

    val right: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SyncedWorkoutsCard(
                hcReadGranted = hcReadWorkoutsGranted,
                isLoading = isLoadingWorkouts,
                workouts = importedWorkouts,
                diagnostic = workoutDiagnostic,
                onGrantPermissions = onGrantHealthPermissions,
                onRefresh = onRefreshWorkouts,
                onSelectWorkout = { selectedWorkout = it }
            )
            HrZonesAndSleepDebtCard(
                live = live,
                settings = settings,
                trends = savedTrends,
                onClick = { showSleepDebtPopout = true }
            )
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

    if (showCardioPopout) {
        CardioDetailPopout(
            analytics = analytics,
            settings = settings,
            trends = savedTrends,
            isMeasuringHrr = isMeasuringHrr,
            onMeasureHrr = onMeasureHrr,
            onDismiss = { showCardioPopout = false }
        )
    }
    selectedWorkout?.let { workout ->
        WorkoutDetailPopout(
            workout = workout,
            settings = settings,
            onDismiss = { selectedWorkout = null }
        )
    }
    if (showSleepDebtPopout) {
        SleepDebtDetailPopout(
            live = live,
            settings = settings,
            trends = savedTrends,
            onDismiss = { showSleepDebtPopout = false }
        )
    }
}

@Composable
private fun SyncedWorkoutsCard(
    hcReadGranted: Boolean,
    isLoading: Boolean,
    workouts: List<ExternalWorkoutSession>,
    diagnostic: String = "",
    onGrantPermissions: () -> Unit,
    onRefresh: () -> Unit,
    onSelectWorkout: (ExternalWorkoutSession) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val c = LocalBanditColors.current
    val zone = remember { java.time.ZoneId.systemDefault() }
    val dateFmt = remember { DateTimeFormatter.ofPattern("EEE d MMM · HH:mm") }
    val z1Col = Color(0xFF38BDF8)
    val z2Col = Color(0xFF22C55E)
    val z3Col = Color(0xFFF59E0B)
    val z45Col = Color(0xFFEF4444)

    BevelCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Synced Workouts",
                        fontFamily = GeistSans,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = c.textPrimary
                    )
                    Text(
                        text = "Google Health & Bandit · Read-only (no duplicates)",
                        fontFamily = GeistSans,
                        fontSize = 11.sp,
                        color = c.textTertiary
                    )
                }
                if (hcReadGranted) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(c.bgPill)
                            .clickable(enabled = !isLoading, onClick = onRefresh)
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = if (isLoading) "Loading…" else "Refresh",
                            fontFamily = GeistSans,
                            fontWeight = FontWeight.Medium,
                            fontSize = 11.sp,
                            color = c.textPrimary
                        )
                    }
                }
            }

            if (!hcReadGranted) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(c.bgCanvas)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Track a workout in Google Health and view its Zone 1, 2 & 3 heart rate breakdown here automatically—Bandit only reads external workouts and never writes duplicates back.",
                        fontFamily = GeistSans,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = c.textSecondary
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.textPrimary)
                            .clickable(onClick = onGrantPermissions)
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Allow Read Workouts from Health Connect",
                            fontFamily = GeistSans,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            color = c.bgCanvas
                        )
                    }
                }
            } else if (workouts.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(c.bgCanvas)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = diagnostic.ifBlank {
                            "No workouts found in Health Connect (last 29 days). Make sure Google Health / Strava has Write Exercise enabled in Health Connect."
                        },
                        fontFamily = GeistSans,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = c.textSecondary
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.bgPill)
                            .border(1.dp, c.borderSubtle, RoundedCornerShape(12.dp))
                            .clickable {
                                runCatching {
                                    context.startActivity(
                                        android.content.Intent(androidx.health.connect.client.HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)
                                    )
                                }
                            }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Open Health Connect Permissions",
                            fontFamily = GeistMono,
                            fontWeight = FontWeight.Medium,
                            fontSize = 11.sp,
                            color = c.textPrimary
                        )
                    }
                }
            } else {
                workouts.take(10).forEachIndexed { idx, w ->
                    if (idx > 0) HorizontalDivider(color = c.borderSubtle)
                    val whenStr = w.startTime.atZone(zone).format(dateFmt)
                    val z45 = w.zone4Min + w.zone5Min
                    val zSum = (w.zone1Min + w.zone2Min + w.zone3Min + z45).coerceAtLeast(1)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectWorkout(w) }
                            .padding(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = w.title,
                                        fontFamily = GeistSans,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        color = c.textPrimary
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(if (w.isFromBandit) c.accentVitals.copy(alpha = 0.16f) else c.accentGoogle.copy(alpha = 0.16f))
                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = w.sourceLabel,
                                            fontFamily = GeistSans,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 9.5.sp,
                                            color = if (w.isFromBandit) c.accentVitals else c.accentGoogle
                                        )
                                    }
                                }
                                Text(
                                    text = "$whenStr · ${w.durationMinutes}m",
                                    fontFamily = GeistSans,
                                    fontSize = 11.sp,
                                    color = c.textTertiary
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = w.avgHrBpm?.let { "$it bpm" } ?: "No HR",
                                    fontFamily = GeistMono,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    color = c.textPrimary
                                )
                                Text(
                                    text = if (w.cardioLoad > 0) "Load ${w.cardioLoad}" else "Sync ring HR",
                                    fontFamily = GeistMono,
                                    fontSize = 10.sp,
                                    color = c.textTertiary
                                )
                            }
                        }

                        if (w.hrSampleCount > 0) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape)
                                    .background(c.bgPill),
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                if (w.zone1Min > 0) Box(Modifier.weight(w.zone1Min.toFloat() / zSum).fillMaxSize().background(z1Col))
                                if (w.zone2Min > 0) Box(Modifier.weight(w.zone2Min.toFloat() / zSum).fillMaxSize().background(z2Col))
                                if (w.zone3Min > 0) Box(Modifier.weight(w.zone3Min.toFloat() / zSum).fillMaxSize().background(z3Col))
                                if (z45 > 0) Box(Modifier.weight(z45.toFloat() / zSum).fillMaxSize().background(z45Col))
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("Z1 ${w.zone1Min}m", fontFamily = GeistMono, fontSize = 10.5.sp, color = z1Col)
                                Text("Z2 ${w.zone2Min}m", fontFamily = GeistMono, fontSize = 10.5.sp, color = z2Col)
                                Text("Z3 ${w.zone3Min}m", fontFamily = GeistMono, fontSize = 10.5.sp, color = z3Col)
                                if (z45 > 0) {
                                    Text("Z4–5 ${z45}m", fontFamily = GeistMono, fontSize = 10.5.sp, color = z45Col)
                                }
                                if (w.hrr1MinDrop != null) {
                                    Text("HRR −${w.hrr1MinDrop}", fontFamily = GeistMono, fontSize = 10.5.sp, color = c.accentVitals)
                                }
                            }
                        } else {
                            Text(
                                text = "Waiting for ring HR samples in this window",
                                fontFamily = GeistSans,
                                fontSize = 10.5.sp,
                                color = c.textTertiary
                            )
                        }
                    }
                }
            }
        }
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
    onOpenGoogleHealth: () -> Unit,
    onExportJson: () -> Unit,
    onExportCsv: () -> Unit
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
                                    hcGranted -> "Connected · Feeds Google Health & Samsung Health"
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

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.bgPill)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Auto-sync", fontFamily = GeistSans, fontSize = 12.sp, color = c.textSecondary)
                        Text("10m history · 30m sync", fontFamily = GeistMono, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = c.textPrimary)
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
                                .clickable(onClick = onOpenGoogleHealth)
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Open Health", fontFamily = GeistSans, fontWeight = FontWeight.Medium, fontSize = 12.sp, color = c.textPrimary)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(c.bgPill)
                                .clickable(onClick = onExportCsv)
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("CSV", fontFamily = GeistSans, fontWeight = FontWeight.Medium, fontSize = 12.sp, color = c.textPrimary)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(c.bgPill)
                                .clickable(onClick = onExportJson)
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("JSON", fontFamily = GeistSans, fontWeight = FontWeight.Medium, fontSize = 12.sp, color = c.textPrimary)
                        }
                    }
                }
            }

            if (syncHistory.isNotEmpty()) {
                BevelCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Recent Syncs", fontFamily = GeistSans, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, letterSpacing = (-0.1).sp, color = c.textSecondary)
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
                    Text("Metrics", fontFamily = GeistSans, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, letterSpacing = (-0.1).sp, color = c.textSecondary)
                    Text("Write-only", fontFamily = GeistMono, fontSize = 11.sp, color = c.textTertiary)
                }
                Spacer(Modifier.height(8.dp))
                ToggleRow("Heart Rate", live.heartRateBpm?.let { "$it bpm ready" } ?: "Periodic & live BPM", settings.syncHeartRate) { onToggleMetric("hr", it) }
                HorizontalDivider(color = c.borderSubtle)
                ToggleRow("Resting Heart Rate", live.restingHeartRateBpm?.let { "$it bpm baseline" } ?: "Auto-derived from quiet HR", settings.syncRestingHeartRate) { onToggleMetric("rhr", it) }
                HorizontalDivider(color = c.borderSubtle)
                ToggleRow("Blood Oxygen (SpO₂)", live.spo2Percent?.let { "$it% ready" } ?: "On-demand readings", settings.syncSpo2) { onToggleMetric("spo2", it) }
                HorizontalDivider(color = c.borderSubtle)
                ToggleRow("Sleep Sessions", "${live.sleepBlocks.size * 15}m pulled from ring", settings.syncSleep) { onToggleMetric("sleep", it) }
                HorizontalDivider(color = c.borderSubtle)
                ToggleRow("Steps & Distance", "${live.steps} steps today", settings.syncSteps) { onToggleMetric("steps", it) }
                HorizontalDivider(color = c.borderSubtle)
                ToggleRow("Active Calories", "${live.calories} kcal estimated", settings.syncCalories) { onToggleMetric("calories", it) }
                HorizontalDivider(color = c.borderSubtle)
                ToggleRow("Est. VO₂ Max", "Heart-rate ratio estimate (Max HR / RHR)", settings.syncVo2Max) { onToggleMetric("vo2max", it) }
                HorizontalDivider(color = c.borderSubtle)
                ToggleRow(
                    "Est. Blood Pressure",
                    if (settings.lastBpSystolic != null && settings.lastBpDiastolic != null)
                        "${settings.lastBpSystolic}/${settings.lastBpDiastolic} mmHg · rough optical estimate"
                    else "Rough optical estimate (off by default)",
                    settings.syncBloodPressure
                ) { onToggleMetric("bp", it) }
                HorizontalDivider(color = c.borderSubtle)
                ToggleRow(
                    "Body Weight & Height",
                    "${settings.profileWeightKg} kg · ${settings.profileHeightCm} cm from Body Profile",
                    settings.syncBodyProfile
                ) { onToggleMetric("body", it) }
                HorizontalDivider(color = c.borderSubtle)
                ToggleRow(
                    "Basal Metabolic Rate (BMR)",
                    "~${CalorieCalculator.bmrPerDay(settings.profileAge, settings.profileWeightKg, settings.profileHeightCm, settings.profileSex)} kcal/day resting burn",
                    settings.syncBmr
                ) { onToggleMetric("bmr", it) }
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
    onPullRing: () -> Unit,
    onAutoHrChange: (Int) -> Unit,
    onSelfieChange: (Boolean) -> Unit,
    onAutoReconnectChange: (Boolean) -> Unit,
    onAutoSpo2Change: (Boolean) -> Unit,
    onUnitsChange: (Boolean) -> Unit,
    isBatteryUnrestricted: Boolean,
    onRequestBatteryUnrestricted: () -> Unit,
    onRenameRing: (String) -> Unit,
    onUpdateBodyProfile: (Int, Int, Int, String) -> Unit,
    onToggleAlert: (String, Boolean) -> Unit,
    onChangeHrThresholds: (Int, Int) -> Unit,
    onCalibrateStride: () -> Unit,
    onResetStride: () -> Unit,
    onPinWidget: (BanditWidgetKind) -> Unit,
    appUpdateInfo: AppUpdateInfo?,
    isCheckingUpdate: Boolean,
    updateDownloadProgress: Float?,
    onCheckUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    onToast: (String) -> Unit
) {
    val c = LocalBanditColors.current
    val clipboard = LocalClipboardManager.current
    var showAllBle by remember { mutableStateOf(false) }
    var showDeveloperDrawer by remember { mutableStateOf(false) }
    var showPackets by remember { mutableStateOf(false) }
    val intervals = listOf(0 to "Off", 10 to "10m", 15 to "15m", 30 to "30m", 60 to "60m")

    val baseDays = when (settings.autoHrIntervalMinutes) {
        0 -> 11f
        60 -> 7f
        30 -> 5.5f
        15 -> 4f
        else -> 3.2f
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
                                text = settings.displayRingName(),
                                fontFamily = GeistSans,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 16.sp,
                                color = c.textPrimary
                            )
                            Text(
                                text = when (live.connectionState) {
                                    ConnectionState.CONNECTED -> "Connected & syncing automatically"
                                    ConnectionState.SCANNING -> "Searching for your ring…"
                                    ConnectionState.CONNECTING -> "Connecting to your ring…"
                                    ConnectionState.DISCONNECTED -> if (settings.savedRingAddress != null) "Paired · Tap Scan to reconnect" else "Not paired yet"
                                },
                                fontFamily = GeistSans,
                                fontSize = 12.sp,
                                color = c.textSecondary
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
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
                                            ConnectionState.CONNECTED -> "Online"
                                            ConnectionState.SCANNING -> "Scanning"
                                            ConnectionState.CONNECTING -> "Linking"
                                            ConnectionState.DISCONNECTED -> "Offline"
                                        },
                                        fontFamily = GeistSans,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        color = if (live.connectionState == ConnectionState.CONNECTED) c.accentVitals else c.textSecondary
                                    )
                                    Text("Status", fontFamily = GeistSans, fontSize = 10.sp, color = c.textSecondary)
                                }
                            }
                        }
                    }

                    // Live RSSI Proximity Radar (visible while Find My Ring is active)
                    if (live.findingRing) {
                        val rssi = live.rssiDbm
                        val proximityPct = if (rssi != null) ((rssi + 95f) / 55f).coerceIn(0.06f, 1f) else 0.15f
                        val proximityLabel = when {
                            rssi == null -> "Searching signal…"
                            rssi >= -55 -> "Right Here"
                            rssi >= -68 -> "Very Close"
                            rssi >= -80 -> "Nearby"
                            else -> "Far Away"
                        }
                        val barColor = when {
                            rssi == null -> c.textSecondary
                            rssi >= -68 -> c.accentVitals
                            rssi >= -80 -> c.accentActivity
                            else -> c.accentSleep
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(c.bgCanvas)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = proximityLabel,
                                    fontFamily = GeistSans,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    color = barColor
                                )
                                Text(
                                    text = rssi?.let { "$it dBm" } ?: "— dBm",
                                    fontFamily = GeistMono,
                                    fontSize = 12.sp,
                                    color = c.textPrimary
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(CircleShape)
                                    .background(c.bgPill)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(proximityPct)
                                        .height(8.dp)
                                        .clip(CircleShape)
                                        .background(barColor)
                                )
                            }
                            Text(
                                text = if (live.connectionState == ConnectionState.CONNECTED) {
                                    "Continuous green LED blink active · Tap Stop when found"
                                } else {
                                    "Auto-scanning for your ring to reconnect and blink LED…"
                                },
                                fontFamily = GeistSans,
                                fontSize = 11.sp,
                                color = c.textSecondary
                            )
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
                                    text = if (live.findingRing) "Stop Finding" else "Find My Ring",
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
                                    .clickable(onClick = onPullRing)
                                    .padding(vertical = 11.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Refresh Data", fontFamily = GeistSans, fontWeight = FontWeight.Medium, fontSize = 12.sp, color = c.textPrimary)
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
                            if (settings.savedRingAddress != null) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (live.findingRing) c.accentVitals else c.bgPill)
                                        .clickable {
                                            if (!hasBlePermissions) onRequestBlePermissions() else onFindRing()
                                        }
                                        .padding(vertical = 11.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (live.findingRing) "Stop Finding" else "Find My Ring",
                                        fontFamily = GeistSans,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp,
                                        color = if (live.findingRing) c.bgCanvas else c.textPrimary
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
                            Text("Nearby Devices", fontFamily = GeistSans, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, letterSpacing = (-0.1).sp, color = c.textSecondary)
                            Text(
                                text = if (showAllBle) "Rings only" else "Show all (${scanned.size})",
                                fontFamily = GeistSans,
                                fontWeight = FontWeight.Medium,
                                fontSize = 11.sp,
                                color = c.accentGoogle,
                                modifier = Modifier.clickable { showAllBle = !showAllBle }
                            )
                        }
                        if (filtered.isEmpty()) {
                            Text("Looking for your smart ring nearby…", fontFamily = GeistSans, fontSize = 12.sp, color = c.textSecondary)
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
                                                Text("Smart Ring", fontFamily = GeistSans, fontWeight = FontWeight.Medium, fontSize = 10.sp, color = c.accentVitals)
                                            }
                                        }
                                        Text(
                                            text = if (dev.rssi >= -65) "Strong signal" else if (dev.rssi >= -80) "Nearby" else "Weak signal",
                                            fontFamily = GeistSans,
                                            fontSize = 11.sp,
                                            color = c.textTertiary
                                        )
                                    }
                                    Text("Tap to pair", fontFamily = GeistSans, fontWeight = FontWeight.Medium, fontSize = 11.sp, color = c.accentGoogle)
                                }
                            }
                        }
                    }
                }
            }

            // Auto Heart Rate (fixed at 10m for maximum richness)
            BevelCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Auto Heart Rate", fontFamily = GeistSans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = c.textPrimary)
                        Text("Every 10m", fontFamily = GeistMono, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = c.accentVitals)
                    }
                    Text(
                        text = "Always recording on the 10-minute ring schedule so Google Health gets the richest possible timeline.",
                        fontFamily = GeistSans,
                        fontSize = 12.sp,
                        color = c.textSecondary
                    )
                }
            }
        }
    }

    val right: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            BevelCard {
                Column {
                    Text("Preferences", fontFamily = GeistSans, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, letterSpacing = (-0.1).sp, color = c.textSecondary)
                    Spacer(Modifier.height(6.dp))
                    ToggleRow("Wave-to-Shutter Gesture", "Shake hand to trigger camera", settings.selfieGesture, onSelfieChange)
                    HorizontalDivider(color = c.borderSubtle)
                    ToggleRow("Auto-Reconnect", "Reconnect automatically when in range", settings.autoReconnect, onAutoReconnectChange)
                    HorizontalDivider(color = c.borderSubtle)
                    ToggleRow("Auto Blood Oxygen (SpO₂)", "Quiet ~40s scan while still (4h overnight / 6h day)", settings.autoSpo2Enabled, onAutoSpo2Change)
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
                    HorizontalDivider(color = c.borderSubtle)
                    // Custom Ring Nickname editor
                    var nicknameDraft by remember(settings.customRingName, settings.savedRingName) {
                        mutableStateOf(settings.customRingName ?: settings.savedRingName ?: "")
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Ring Nickname", fontFamily = GeistSans, fontWeight = FontWeight.Medium, fontSize = 14.sp, color = c.textPrimary)
                            Spacer(Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(c.bgPill)
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                BasicTextField(
                                    value = nicknameDraft,
                                    onValueChange = { if (it.length <= 28) nicknameDraft = it },
                                    singleLine = true,
                                    textStyle = TextStyle(fontFamily = GeistSans, fontSize = 13.sp, color = c.textPrimary),
                                    cursorBrush = SolidColor(c.accentGoogle),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.textPrimary)
                                .clickable { onRenameRing(nicknameDraft) }
                                .padding(horizontal = 14.dp, vertical = 9.dp)
                        ) {
                            Text("Save", fontFamily = GeistSans, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = c.bgCanvas)
                        }
                    }
                    HorizontalDivider(color = c.borderSubtle)
                    // Background Battery Optimization status
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f).padding(end = 10.dp)) {
                            Text("Background Sync Power", fontFamily = GeistSans, fontWeight = FontWeight.Medium, fontSize = 14.sp, color = c.textPrimary)
                            Text(
                                text = if (isBatteryUnrestricted) "Unrestricted · reliable overnight sync" else "Restricted · One UI may pause overnight sync",
                                fontFamily = GeistSans,
                                fontSize = 12.sp,
                                color = if (isBatteryUnrestricted) c.accentVitals else c.accentActivity
                            )
                        }
                        if (!isBatteryUnrestricted) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(c.textPrimary)
                                    .clickable(onClick = onRequestBatteryUnrestricted)
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text("Allow", fontFamily = GeistSans, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = c.bgCanvas)
                            }
                        } else {
                            Text("OK", fontFamily = GeistMono, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.accentVitals)
                        }
                    }
                }
            }

            // Body Profile for Keytel HR Active Calories & Max HR Zones
            BevelCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val bmr = CalorieCalculator.bmrPerDay(
                        settings.profileAge,
                        settings.profileWeightKg,
                        settings.profileHeightCm,
                        settings.profileSex
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Body Profile (Active Burn)", fontFamily = GeistSans, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, letterSpacing = (-0.1).sp, color = c.textSecondary)
                        Text("BMR ~${bmr} kcal/d", fontFamily = GeistMono, fontSize = 11.sp, color = c.textTertiary)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Sex", fontFamily = GeistSans, fontSize = 13.sp, color = c.textPrimary)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("M" to "Male", "F" to "Female").forEach { (code, label) ->
                                val active = settings.profileSex.equals(code, ignoreCase = true)
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(if (active) c.textPrimary else c.bgPill)
                                        .clickable {
                                            onUpdateBodyProfile(settings.profileAge, settings.profileWeightKg, settings.profileHeightCm, code)
                                        }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(label, fontFamily = GeistSans, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = if (active) c.bgCanvas else c.textSecondary)
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Age", fontFamily = GeistSans, fontSize = 13.sp, color = c.textPrimary)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(c.bgPill)
                                    .clickable { onUpdateBodyProfile((settings.profileAge - 1).coerceAtLeast(14), settings.profileWeightKg, settings.profileHeightCm, settings.profileSex) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) { Text("−", fontFamily = GeistMono, fontSize = 13.sp, color = c.textPrimary) }
                            Text("${settings.profileAge} yrs", fontFamily = GeistMono, fontSize = 12.sp, color = c.textPrimary)
                            Box(
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(c.bgPill)
                                    .clickable { onUpdateBodyProfile((settings.profileAge + 1).coerceAtMost(95), settings.profileWeightKg, settings.profileHeightCm, settings.profileSex) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) { Text("+", fontFamily = GeistMono, fontSize = 13.sp, color = c.textPrimary) }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Weight", fontFamily = GeistSans, fontSize = 13.sp, color = c.textPrimary)
                        val wLabel = if (settings.metricUnits) "${settings.profileWeightKg} kg" else "${(settings.profileWeightKg * 2.20462).toInt()} lb"
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(c.bgPill)
                                    .clickable { onUpdateBodyProfile(settings.profileAge, (settings.profileWeightKg - 1).coerceAtLeast(35), settings.profileHeightCm, settings.profileSex) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) { Text("−", fontFamily = GeistMono, fontSize = 13.sp, color = c.textPrimary) }
                            Text(wLabel, fontFamily = GeistMono, fontSize = 12.sp, color = c.textPrimary)
                            Box(
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(c.bgPill)
                                    .clickable { onUpdateBodyProfile(settings.profileAge, (settings.profileWeightKg + 1).coerceAtMost(220), settings.profileHeightCm, settings.profileSex) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) { Text("+", fontFamily = GeistMono, fontSize = 13.sp, color = c.textPrimary) }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Height", fontFamily = GeistSans, fontSize = 13.sp, color = c.textPrimary)
                        val hLabel = if (settings.metricUnits) "${settings.profileHeightCm} cm" else "${(settings.profileHeightCm / 2.54).toInt()} in"
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(c.bgPill)
                                    .clickable { onUpdateBodyProfile(settings.profileAge, settings.profileWeightKg, (settings.profileHeightCm - 1).coerceAtLeast(120), settings.profileSex) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) { Text("−", fontFamily = GeistMono, fontSize = 13.sp, color = c.textPrimary) }
                            Text(hLabel, fontFamily = GeistMono, fontSize = 12.sp, color = c.textPrimary)
                            Box(
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(c.bgPill)
                                    .clickable { onUpdateBodyProfile(settings.profileAge, settings.profileWeightKg, (settings.profileHeightCm + 1).coerceAtMost(230), settings.profileSex) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) { Text("+", fontFamily = GeistMono, fontSize = 13.sp, color = c.textPrimary) }
                        }
                    }
                    Text(
                        text = "Used for Keytel HR workout burn, weight-scaled daily active kcal & Max HR (${settings.maxHrBpm} bpm).",
                        fontFamily = GeistSans,
                        fontSize = 11.sp,
                        color = c.textTertiary
                    )
                }
            }

            // Smart Notifications & Vitals Alerts
            BevelCard {
                Column {
                    Text("Smart Alerts", fontFamily = GeistSans, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, letterSpacing = (-0.1).sp, color = c.textSecondary)
                    Spacer(Modifier.height(6.dp))
                    ToggleRow("High Heart Rate Alert", "Ping at ≥ ${settings.highHrThreshold} bpm outside workouts", settings.highHrAlertEnabled) {
                        onToggleAlert("high_hr", it)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("High threshold", fontFamily = GeistSans, fontSize = 12.sp, color = c.textSecondary, modifier = Modifier.weight(1f))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.bgPill)
                                .clickable { onChangeHrThresholds(settings.highHrThreshold - 5, settings.lowHrThreshold) }
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        ) { Text("−5", fontFamily = GeistMono, fontSize = 11.sp, color = c.textPrimary) }
                        Text("${settings.highHrThreshold}", fontFamily = GeistMono, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = c.textPrimary)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.bgPill)
                                .clickable { onChangeHrThresholds(settings.highHrThreshold + 5, settings.lowHrThreshold) }
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        ) { Text("+5", fontFamily = GeistMono, fontSize = 11.sp, color = c.textPrimary) }
                    }
                    HorizontalDivider(color = c.borderSubtle)
                    ToggleRow("Low Heart Rate Alert", "Ping at ≤ ${settings.lowHrThreshold} bpm", settings.lowHrAlertEnabled) {
                        onToggleAlert("low_hr", it)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Low threshold", fontFamily = GeistSans, fontSize = 12.sp, color = c.textSecondary, modifier = Modifier.weight(1f))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.bgPill)
                                .clickable { onChangeHrThresholds(settings.highHrThreshold, settings.lowHrThreshold - 2) }
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        ) { Text("−2", fontFamily = GeistMono, fontSize = 11.sp, color = c.textPrimary) }
                        Text("${settings.lowHrThreshold}", fontFamily = GeistMono, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = c.textPrimary)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.bgPill)
                                .clickable { onChangeHrThresholds(settings.highHrThreshold, settings.lowHrThreshold + 2) }
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        ) { Text("+2", fontFamily = GeistMono, fontSize = 11.sp, color = c.textPrimary) }
                    }
                    HorizontalDivider(color = c.borderSubtle)
                    ToggleRow("Morning Sleep Brief", "Daily summary once overnight sleep syncs", settings.morningBriefEnabled) {
                        onToggleAlert("morning_brief", it)
                    }
                    HorizontalDivider(color = c.borderSubtle)
                    ToggleRow("Auto-Workout Nudge", "Prompt to Log Past after big step bursts", settings.autoWorkoutNudgeEnabled) {
                        onToggleAlert("workout_nudge", it)
                    }
                    HorizontalDivider(color = c.borderSubtle)
                    ToggleRow("Missed-Sync Watchdog", "Nudge if ring hasn't synced in 6+ hours", settings.missedSyncAlertEnabled) {
                        onToggleAlert("missed_sync", it)
                    }
                }
            }

            // GPS Stride Calibration (Google Health / Strava)
            BevelCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "GPS Stride Calibration",
                                fontFamily = GeistSans,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                color = c.textPrimary
                            )
                            Text(
                                text = if (settings.calibratedStrideMeters in 0.45f..1.45f) {
                                    settings.strideCalibrationLabel.ifBlank {
                                        String.format("%.2f m/step (GPS calibrated)", settings.calibratedStrideMeters)
                                    }
                                } else {
                                    "Uses Google Health / Strava GPS runs to calibrate ring steps → distance"
                                },
                                fontFamily = GeistMono,
                                fontSize = 11.sp,
                                color = if (settings.calibratedStrideMeters in 0.45f..1.45f) c.accentVitals else c.textSecondary
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(c.textPrimary)
                                .clickable(onClick = onCalibrateStride)
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "Calibrate from Health / Strava",
                                fontFamily = GeistSans,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                color = c.bgCanvas
                            )
                        }
                        if (settings.calibratedStrideMeters in 0.45f..1.45f) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(c.bgPill)
                                    .clickable(onClick = onResetStride)
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "Reset",
                                    fontFamily = GeistSans,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 12.sp,
                                    color = c.textPrimary
                                )
                            }
                        }
                    }
                }
            }

            // Home Screen Widgets (Direct Pinning)
            BevelCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column {
                        Text(
                            "Home Screen Widgets",
                            fontFamily = GeistSans,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            color = c.textPrimary
                        )
                        Text(
                            "Pin RAD Weather terminal widgets directly to your launcher",
                            fontFamily = GeistSans,
                            fontSize = 12.sp,
                            color = c.textSecondary
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            BanditWidgetKind.OVERVIEW to "4×2 Rings",
                            BanditWidgetKind.VITALS to "2×2 Vitals",
                            BanditWidgetKind.STRIP to "4×1 Strip"
                        ).forEach { (kind, label) ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(c.bgPill)
                                    .clickable { onPinWidget(kind) }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    label,
                                    fontFamily = GeistMono,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp,
                                    color = c.textPrimary
                                )
                            }
                        }
                    }
                }
            }

            // In-App GitHub Releases Updater
            BevelCard {
                val context = LocalContext.current
                val (curVerName, curBuildNum) = remember { BanditUpdater.currentVersion(context) }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "App Updates",
                                fontFamily = GeistSans,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                color = c.textPrimary
                            )
                            Text(
                                text = "Installed v$curVerName · Build #$curBuildNum",
                                fontFamily = GeistMono,
                                fontSize = 11.sp,
                                color = c.textSecondary
                            )
                        }
                        val badgeText = when {
                            updateDownloadProgress != null -> "${(updateDownloadProgress * 100).toInt()}%"
                            isCheckingUpdate -> "CHECKING"
                            appUpdateInfo?.hasUpdate == true -> "BUILD #${appUpdateInfo.latestBuildNumber}"
                            else -> "UP TO DATE"
                        }
                        val badgeColor = if (appUpdateInfo?.hasUpdate == true) c.accentActivity else c.accentVitals
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(badgeColor.copy(alpha = 0.14f))
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = badgeText,
                                fontFamily = GeistMono,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 10.sp,
                                color = badgeColor
                            )
                        }
                    }

                    if (appUpdateInfo?.hasUpdate == true && appUpdateInfo.releaseNotes.isNotBlank()) {
                        Text(
                            text = appUpdateInfo.releaseNotes.lines().firstOrNull()?.take(120) ?: "",
                            fontFamily = GeistSans,
                            fontSize = 12.sp,
                            color = c.textSecondary,
                            maxLines = 2
                        )
                    }

                    if (updateDownloadProgress != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .background(c.bgPill)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(updateDownloadProgress.coerceIn(0.02f, 1f))
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(c.accentActivity)
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(c.bgPill)
                                .clickable(enabled = !isCheckingUpdate && updateDownloadProgress == null) { onCheckUpdate() }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isCheckingUpdate) "Checking..." else "Check GitHub",
                                fontFamily = GeistSans,
                                fontWeight = FontWeight.Medium,
                                fontSize = 12.sp,
                                color = c.textPrimary
                            )
                        }
                        if (appUpdateInfo?.hasUpdate == true) {
                            Box(
                                modifier = Modifier
                                    .weight(1.2f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(c.textPrimary)
                                    .clickable(enabled = updateDownloadProgress == null) { onInstallUpdate() }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (updateDownloadProgress != null) {
                                        "Downloading ${(updateDownloadProgress * 100).toInt()}%"
                                    } else {
                                        "Install Build #${appUpdateInfo.latestBuildNumber}"
                                    },
                                    fontFamily = GeistSans,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                    color = c.bgCard
                                )
                            }
                        }
                    }
                }
            }

            // Collapsed Developer & Diagnostics Drawer (protocol codes, MAC address, clock sync & packet logs hidden here)
            BevelCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showDeveloperDrawer = !showDeveloperDrawer },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Developer & Diagnostics", fontFamily = GeistSans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = c.textPrimary)
                            Text("Protocol info, clock sync & raw BLE logs", fontFamily = GeistSans, fontSize = 12.sp, color = c.textSecondary)
                        }
                        Icon(
                            imageVector = if (showDeveloperDrawer) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                            contentDescription = if (showDeveloperDrawer) "Collapse" else "Expand",
                            tint = c.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    if (showDeveloperDrawer) {
                        HorizontalDivider(color = c.borderSubtle)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(c.bgCanvas)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Protocol", fontFamily = GeistSans, fontSize = 12.sp, color = c.textSecondary)
                                Text("JRing 0x56ff", fontFamily = GeistMono, fontSize = 12.sp, color = c.textPrimary)
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("MAC Address", fontFamily = GeistSans, fontSize = 12.sp, color = c.textSecondary)
                                Text(live.connectedAddress ?: settings.savedRingAddress ?: "Not paired", fontFamily = GeistMono, fontSize = 11.sp, color = c.textPrimary)
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Signal (RSSI)", fontFamily = GeistSans, fontSize = 12.sp, color = c.textSecondary)
                                Text(live.rssiDbm?.let { "$it dBm" } ?: "—", fontFamily = GeistMono, fontSize = 12.sp, color = c.textPrimary)
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (live.connectionState == ConnectionState.CONNECTED) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(c.bgPill)
                                        .clickable(onClick = onSyncClock)
                                        .padding(vertical = 9.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Sync Ring Clock", fontFamily = GeistSans, fontWeight = FontWeight.Medium, fontSize = 12.sp, color = c.textPrimary)
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(c.bgPill)
                                    .clickable { showPackets = !showPackets }
                                    .padding(vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (showPackets) "Hide BLE Log" else "BLE Log (${packets.size})",
                                    fontFamily = GeistSans,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 12.sp,
                                    color = c.textPrimary
                                )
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


@Composable
private fun HrZonesAndSleepDebtCard(
    live: RingLiveData,
    settings: BanditSettings,
    trends: List<DailyTrendPoint>,
    onClick: () -> Unit = {}
) {
    val c = LocalBanditColors.current
    val maxHr = settings.maxHrBpm.coerceIn(150, 220)
    val pool = live.storedHrHistory.ifEmpty { live.hrHistory }.filter { it in 35..220 }
    val z1 = pool.count { it < (maxHr * 0.60f) }
    val z2 = pool.count { it >= (maxHr * 0.60f) && it < (maxHr * 0.70f) }
    val z3 = pool.count { it >= (maxHr * 0.70f) && it < (maxHr * 0.80f) }
    val z4 = pool.count { it >= (maxHr * 0.80f) && it < (maxHr * 0.90f) }
    val z5 = pool.count { it >= (maxHr * 0.90f) }
    val totalPts = pool.size.coerceAtLeast(1)

    val goalMin = settings.sleepGoalMinutes.coerceIn(300, 600)
    val recentSleep = trends.takeLast(7).map { it.sleepMinutes }.filter { it > 0 }
    val todayOvernightMin = BanditSleepEngine.asleepMinutes(BanditSleepEngine.resolveOvernightSleep(live.sleepBlocks, live.stepBlocks, live.storedHrTimed, LocalDate.now(), ZoneId.systemDefault(), settings.confirmedSleepWindowFor()))
    val avgSleepMin = if (recentSleep.isNotEmpty()) recentSleep.average().roundToInt() else todayOvernightMin
    val debtMin = if (recentSleep.isNotEmpty()) {
        recentSleep.sumOf { (goalMin - it).coerceAtLeast(0) }
    } else if (todayOvernightMin > 0) {
        (goalMin - todayOvernightMin).coerceAtLeast(0)
    } else 0

    BevelCard(modifier = Modifier.clickable(onClick = onClick), contentPadding = PaddingValues(15.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("HR Zones & Sleep Debt", fontFamily = GeistSans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = c.textPrimary)
                Text(
                    text = if (pool.isNotEmpty()) "${pool.size} HR pts" else "Waiting for HR",
                    fontFamily = GeistMono,
                    fontSize = 10.sp,
                    color = c.textTertiary
                )
            }

            // 5-Zone stacked bar
            val zones = listOf(
                Triple("Z1", z1, Color(0xFF64748B)),
                Triple("Z2", z2, c.accentGoogle),
                Triple("Z3", z3, c.accentVitals),
                Triple("Z4", z4, c.accentActivity),
                Triple("Z5", z5, Color(0xFFFF453A))
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(c.bgPill),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (pool.isEmpty()) {
                    Box(Modifier.fillMaxSize().background(c.bgPill))
                } else {
                    zones.forEach { (_, count, col) ->
                        if (count > 0) {
                            Box(
                                Modifier
                                    .weight(count.toFloat() / totalPts)
                                    .fillMaxSize()
                                    .background(col)
                            )
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                zones.forEach { (lbl, count, col) ->
                    val mins = count * 10
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(lbl, fontFamily = GeistMono, fontSize = 10.sp, color = col)
                        Text("${mins}m", fontFamily = GeistMono, fontSize = 10.sp, color = c.textSecondary)
                    }
                }
            }

            HorizontalDivider(color = c.borderSubtle)

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("Sleep Consistency", fontFamily = GeistSans, fontSize = 12.sp, color = c.textSecondary)
                    Text(
                        text = if (avgSleepMin > 0) "Avg ${avgSleepMin / 60}h ${avgSleepMin % 60}m · Target ${goalMin / 60}h ${goalMin % 60}m" else "Target ${goalMin / 60}h ${goalMin % 60}m",
                        fontFamily = GeistMono,
                        fontSize = 10.sp,
                        color = c.textTertiary
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (avgSleepMin > 0) "${debtMin / 60}h ${debtMin % 60}m" else "—",
                        fontFamily = GeistMono,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        color = if (debtMin > 120) c.accentActivity else c.accentSleep
                    )
                    Text("7d sleep debt", fontFamily = GeistSans, fontSize = 10.sp, color = c.textTertiary)
                }
            }
        }
    }
}
