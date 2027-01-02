package com.cmdzero.bandit.ui

import com.cmdzero.bandit.health.BanditSleepEngine
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cmdzero.bandit.ble.BanditBleHolder
import com.cmdzero.bandit.ble.BanditBleManager
import com.cmdzero.bandit.ble.BanditBleService
import com.cmdzero.bandit.ble.ConnectionState
import com.cmdzero.bandit.ble.JRingProtocol
import com.cmdzero.bandit.ble.PacketLogEntry
import com.cmdzero.bandit.ble.RingLiveData
import com.cmdzero.bandit.ble.ScannedRing
import com.cmdzero.bandit.ble.SleepStageSample
import com.cmdzero.bandit.data.ActivitySnapshot
import com.cmdzero.bandit.data.DailyTrendPoint
import com.cmdzero.bandit.data.BanditPreferences
import com.cmdzero.bandit.data.BanditSettings
import com.cmdzero.bandit.health.BanditSyncWorker
import com.cmdzero.bandit.health.BatteryNotifier
import com.cmdzero.bandit.health.BanditHealthAnalytics
import com.cmdzero.bandit.health.CalorieCalculator
import com.cmdzero.bandit.health.ExternalWorkoutSession
import com.cmdzero.bandit.health.HealthConnectManager
import com.cmdzero.bandit.health.HealthSyncOptions
import com.cmdzero.bandit.update.AppUpdateInfo
import com.cmdzero.bandit.update.BanditUpdater
import com.cmdzero.bandit.widget.BanditWidgetUpdater
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import androidx.health.connect.client.records.ExerciseSessionRecord
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter


enum class SportOption(
    val label: String,
    val exerciseType: Int,
    val trackDistance: Boolean,
    val trackSteps: Boolean
) {
    FUTSAL("Futsal", ExerciseSessionRecord.EXERCISE_TYPE_SOCCER, trackDistance = true, trackSteps = true),
    FOOTBALL("Football", ExerciseSessionRecord.EXERCISE_TYPE_SOCCER, trackDistance = true, trackSteps = true),
    RUNNING("Run", ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, trackDistance = true, trackSteps = true),
    WALKING("Walk", ExerciseSessionRecord.EXERCISE_TYPE_WALKING, trackDistance = true, trackSteps = true),
    HIKING("Hike", ExerciseSessionRecord.EXERCISE_TYPE_HIKING, trackDistance = true, trackSteps = true),
    BASKETBALL("Basketball", ExerciseSessionRecord.EXERCISE_TYPE_BASKETBALL, trackDistance = true, trackSteps = true),
    TENNIS("Tennis", ExerciseSessionRecord.EXERCISE_TYPE_TENNIS, trackDistance = true, trackSteps = true),
    CYCLING("Ride", ExerciseSessionRecord.EXERCISE_TYPE_BIKING, trackDistance = true, trackSteps = false),
    SWIMMING("Swim", ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL, trackDistance = true, trackSteps = false),
    STRENGTH("Gym", ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING, trackDistance = false, trackSteps = false),
    HIIT("HIIT", ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING, trackDistance = false, trackSteps = false),
    YOGA("Yoga", ExerciseSessionRecord.EXERCISE_TYPE_YOGA, trackDistance = false, trackSteps = false)
}


data class RecoveryBreakdown(
    val sleepScore: Int?,
    val readinessScore: Int?,
    val strainScore: Int,
    val statusLabel: String,
    val rhrBpm: Int?,
    val rhrBaseline7d: Int?,
    val deepSleepPct: Int?,
    val spo2Pct: Int?
)

data class SyncLogItem(
    val time: String,
    val records: Int,
    val detail: String
)

class BanditViewModel(app: Application) : AndroidViewModel(app) {
    val bleManager: BanditBleManager = BanditBleHolder.get(app)
    val healthConnect = HealthConnectManager(app)
    private val prefs = BanditPreferences(app)

    val liveData: StateFlow<RingLiveData> = bleManager.liveData
    val scannedDevices: StateFlow<List<ScannedRing>> = bleManager.scannedDevices
    val packetLog: StateFlow<List<PacketLogEntry>> = bleManager.packetLog

    val settings: StateFlow<BanditSettings> = prefs.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, BanditSettings())

    private val _hcAvailable = MutableStateFlow(healthConnect.isAvailable())
    val hcAvailable: StateFlow<Boolean> = _hcAvailable.asStateFlow()

    private val _hcGranted = MutableStateFlow(false)
    val hcGranted: StateFlow<Boolean> = _hcGranted.asStateFlow()

    private val _isEstimatingBp = MutableStateFlow(false)
    val isEstimatingBp: StateFlow<Boolean> = _isEstimatingBp.asStateFlow()

    private val _isMeasuringHrr = MutableStateFlow(false)
    val isMeasuringHrr: StateFlow<Boolean> = _isMeasuringHrr.asStateFlow()

    private val _hcReadWorkoutsGranted = MutableStateFlow(false)
    val hcReadWorkoutsGranted: StateFlow<Boolean> = _hcReadWorkoutsGranted.asStateFlow()

    private val _importedWorkouts = MutableStateFlow<List<ExternalWorkoutSession>>(emptyList())
    val importedWorkouts: StateFlow<List<ExternalWorkoutSession>> = _importedWorkouts.asStateFlow()

    private val _isLoadingWorkouts = MutableStateFlow(false)
    val isLoadingWorkouts: StateFlow<Boolean> = _isLoadingWorkouts.asStateFlow()

    private val _workoutReadDiagnostic = MutableStateFlow("")
    val workoutReadDiagnostic: StateFlow<String> = _workoutReadDiagnostic.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _openSleepConfirmEvent = MutableStateFlow(false)
    val openSleepConfirmEvent: StateFlow<Boolean> = _openSleepConfirmEvent.asStateFlow()

    fun requestOpenSleepConfirm() {
        _openSleepConfirmEvent.value = true
    }

    fun consumeOpenSleepConfirm() {
        _openSleepConfirmEvent.value = false
    }

    private val _isPullingRing = MutableStateFlow(false)
    val isPullingRing: StateFlow<Boolean> = _isPullingRing.asStateFlow()

    private val _lastSyncTime = MutableStateFlow("Not synced yet")
    private val _themeModeOverride = MutableStateFlow<String?>(null)
    val themeModeOverride: StateFlow<String?> = _themeModeOverride.asStateFlow()
    val lastSyncTime: StateFlow<String> = _lastSyncTime.asStateFlow()

    private val _syncHistory = MutableStateFlow<List<SyncLogItem>>(emptyList())
    val syncHistory: StateFlow<List<SyncLogItem>> = _syncHistory.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _appUpdateInfo = MutableStateFlow<AppUpdateInfo?>(null)
    val appUpdateInfo: StateFlow<AppUpdateInfo?> = _appUpdateInfo.asStateFlow()

    private val _isCheckingUpdate = MutableStateFlow(false)
    val isCheckingUpdate: StateFlow<Boolean> = _isCheckingUpdate.asStateFlow()

    private val _updateDownloadProgress = MutableStateFlow<Float?>(null)
    val updateDownloadProgress: StateFlow<Float?> = _updateDownloadProgress.asStateFlow()

    private val shortTimeFmt = DateTimeFormatter.ofPattern("h:mm a")
    private var lastWidgetRefreshMs: Long = 0L

    init {
        refreshHealthConnectStatus()
        checkForAppUpdate(userInitiated = false)
        viewModelScope.launch {
            // Hydrate persisted stats, sleep blocks, HR sparkline, and 15m step blocks immediately on launch
            val s = prefs.settingsFlow.first()
            val todayIso = LocalDate.now().toString()
            val cachedSleep = BanditPreferences.parseCachedSleepBlocks(s.cachedSleepCsv)
            val cachedHrTimed = BanditPreferences.parseCachedHrTimed(s.cachedHrTimedCsv)
            val cachedSteps = BanditPreferences.parseCachedStepBlocks(s.cachedStepBlocksCsv)
            bleManager.hydrateCachedStats(
                name = s.displayRingName(),
                address = s.savedRingAddress,
                battery = s.cachedBattery,
                hr = s.cachedHr,
                rhr = s.cachedRhr,
                spo2 = s.cachedSpo2,
                steps = s.cachedSteps,
                distMeters = s.cachedDistMeters,
                calories = s.cachedCalories,
                sleepBlocks = cachedSleep,
                storedHrTimed = cachedHrTimed,
                stepBlocks = cachedSteps,
                isSameDay = (s.cachedStatsDate == todayIso || s.cachedStatsDate.isBlank())
            )
            if (s.cachedLastSyncTime != "Not synced yet") {
                _lastSyncTime.value = s.cachedLastSyncTime
            }
            BanditSyncWorker.schedule(getApplication(), s.syncCadence)
            if (s.autoReconnect && s.savedRingAddress != null) {
                BanditBleService.start(getApplication())
                if (liveData.value.connectionState == ConnectionState.DISCONNECTED) {
                    bleManager.connect(s.savedRingAddress, s.displayRingName())
                }
            }
        }
        viewModelScope.launch {
            prefs.settingsFlow.collect { s ->
                if (s.cachedLastSyncTime != "Not synced yet") {
                    _lastSyncTime.value = s.cachedLastSyncTime
                }
                val persisted = BanditPreferences.parseSyncHistory(s.syncHistoryCsv)
                if (persisted.isNotEmpty()) {
                    _syncHistory.value = persisted.map { SyncLogItem(it.time, it.records, it.detail) }
                }
            }
        }
        viewModelScope.launch {
            bleManager.liveData.collect { d ->
                val rhr = d.restingHeartRateBpm
                if (rhr != null) {
                    prefs.recordDailyRhr(LocalDate.now().toString(), rhr)
                }
                if (d.steps > 0 || d.distanceMeters > 0 || d.heartRateBpm != null) {
                    prefs.recordActivitySnapshot(
                        epochSec = Instant.now().epochSecond,
                        steps = d.steps,
                        distanceMeters = d.distanceMeters,
                        calories = d.calories,
                        heartRateBpm = d.heartRateBpm
                    )
                }
                val todayDate = LocalDate.now()
                val todayIso = todayDate.toString()
                val sCur = settings.value
                val rec = computeRecovery(d, sCur)
                val todaySleepBlocks = BanditSleepEngine.resolveOvernightSleep(
                    d.sleepBlocks, d.stepBlocks, d.storedHrTimed, todayDate, ZoneId.systemDefault(), sCur.confirmedSleepWindowFor(todayDate)
                )
                val sleepMin = BanditSleepEngine.asleepMinutes(todaySleepBlocks)
                if (d.steps > 0 || sleepMin > 0 || rec.rhrBpm != null || rec.readinessScore != null) {
                    val activeCals = CalorieCalculator.estimateDailyActiveCalories(
                        ringCalories = d.calories,
                        steps = d.steps,
                        storedHrTimed = d.storedHrTimed,
                        age = sCur.profileAge,
                        weightKg = sCur.profileWeightKg,
                        heightCm = sCur.profileHeightCm,
                        sex = sCur.profileSex
                    )
                    val deepMin = todaySleepBlocks.sumOf { b -> b.samples.count { it == SleepStageSample.DEEP } }
                    val remMin = todaySleepBlocks.sumOf { b -> b.samples.count { it == SleepStageSample.REM } }
                    val analytics = BanditHealthAnalytics.compute(
                        live = d,
                        settings = sCur,
                        recovery = rec,
                        trends = BanditPreferences.parseDailyTrends(sCur.dailyTrendsCsv)
                    )
                    prefs.recordDailyTrend(
                        DailyTrendPoint(
                            dateIso = todayIso,
                            sleepMinutes = sleepMin,
                            readinessScore = rec.readinessScore ?: 0,
                            rhrBpm = rec.rhrBpm ?: 0,
                            strainScore = rec.strainScore,
                            steps = d.steps,
                            calories = activeCals,
                            deepMinutes = deepMin,
                            remMinutes = remMin,
                            spo2Pct = d.spo2Percent ?: 0,
                            cardioLoad = analytics.cardio.cardioLoadToday,
                            bedtimeMinOfDay = analytics.sleepDepth.bedtimeMinOfDay ?: -1
                        )
                    )
                }
                prefs.saveCachedStats(
                    battery = d.batteryPercent,
                    hr = d.heartRateBpm,
                    rhr = d.restingHeartRateBpm,
                    spo2 = d.spo2Percent,
                    steps = d.steps,
                    distMeters = d.distanceMeters,
                    calories = d.calories,
                    dateIso = todayIso
                )
                if (d.sleepBlocks.isNotEmpty()) {
                    prefs.saveCachedSleepBlocks(d.sleepBlocks)
                }
                val nowMs = System.currentTimeMillis()
                if (nowMs - lastWidgetRefreshMs >= 20_000L) {
                    lastWidgetRefreshMs = nowMs
                    BanditWidgetUpdater.refreshAll(getApplication())
                }
                if (d.storedHrTimed.isNotEmpty()) {
                    prefs.saveCachedHrTimed(d.storedHrTimed)
                }
                if (d.stepBlocks.isNotEmpty()) {
                    prefs.saveCachedStepBlocks(d.stepBlocks)
                    // Backfill missed/prior days from 0x10 15-minute step blocks without clobbering sleep/HR
                    val zone = ZoneId.systemDefault()
                    val byDate = d.stepBlocks.groupBy { b ->
                        JRingProtocol.ringLocalEpochToInstant(b.ringEpochSec, zone).atZone(zone).toLocalDate().toString()
                    }
                    byDate.forEach { (dateIso, blocks) ->
                        val daySteps = blocks.sumOf { it.steps }
                        if (daySteps > 0) {
                            val estCals = CalorieCalculator.estimateDailyActiveCalories(
                                ringCalories = 0,
                                steps = daySteps,
                                storedHrTimed = emptyList(),
                                age = sCur.profileAge,
                                weightKg = sCur.profileWeightKg,
                                heightCm = sCur.profileHeightCm,
                                sex = sCur.profileSex
                            )
                            prefs.recordDailyTrend(
                                DailyTrendPoint(
                                    dateIso = dateIso,
                                    sleepMinutes = 0,
                                    readinessScore = 0,
                                    rhrBpm = 0,
                                    strainScore = ((daySteps / 8000f) * 85f).toInt().coerceIn(0, 100),
                                    steps = daySteps,
                                    calories = estCals
                                )
                            )
                        }
                    }
                }
                val sNow = settings.value
                val rName = sNow.displayRingName()
                val bat = d.batteryPercent
                if (bat != null && bat <= BatteryNotifier.LOW_THRESHOLD_PCT && !sNow.lowBatteryNotified) {
                    BatteryNotifier.sendLowBatteryAlert(getApplication(), bat, rName)
                    prefs.setLowBatteryNotified(true)
                } else if (bat != null && bat > BatteryNotifier.RESET_THRESHOLD_PCT && sNow.lowBatteryNotified) {
                    prefs.setLowBatteryNotified(false)
                }
                val liveHr = d.heartRateBpm
                val nowEpoch = Instant.now().epochSecond
                if (liveHr != null && liveHr in 35..220 && (nowEpoch - sNow.lastHrAlertEpoch) >= 7200L) {
                    if (sNow.highHrAlertEnabled && sNow.activeWorkoutSport == null && liveHr >= sNow.highHrThreshold) {
                        BatteryNotifier.sendHighHrAlert(getApplication(), liveHr, sNow.highHrThreshold, rName)
                        prefs.setLastHrAlertEpoch(nowEpoch)
                    } else if (sNow.lowHrAlertEnabled && liveHr <= sNow.lowHrThreshold) {
                        BatteryNotifier.sendLowHrAlert(getApplication(), liveHr, sNow.lowHrThreshold, rName)
                        prefs.setLastHrAlertEpoch(nowEpoch)
                    }
                }
            }
        }
    }

    fun computeRecovery(live: RingLiveData, s: BanditSettings): RecoveryBreakdown {
        val today = LocalDate.now()
        val overnightBlocks = BanditSleepEngine.resolveOvernightSleep(
            live.sleepBlocks, live.stepBlocks, live.storedHrTimed, today, ZoneId.systemDefault(), s.confirmedSleepWindowFor(today)
        )
        val totalSleepMin = BanditSleepEngine.asleepMinutes(overnightBlocks)
        val deepMin = overnightBlocks.sumOf { b -> b.samples.count { it == SleepStageSample.DEEP } }
        val deepPct = if (totalSleepMin > 0) ((deepMin * 100f) / totalSleepMin).toInt() else null

        val sleepScore: Int? = if (totalSleepMin > 0) {
            val durScore = ((totalSleepMin / 450f) * 100f).coerceIn(0f, 100f) // 7.5h target
            val deepScore = (((deepPct ?: 0) / 22f) * 100f).coerceIn(0f, 100f)
            (durScore * 0.72f + deepScore * 0.28f).toInt().coerceIn(0, 100)
        } else null

        val rhrEntries = s.rhrHistoryCsv.split(",").mapNotNull { e ->
            val parts = e.split(":")
            if (parts.size == 2) parts[1].toIntOrNull() else null
        }
        val baseline7d = if (rhrEntries.isNotEmpty()) rhrEntries.average().toInt() else null
        val rhr = live.restingHeartRateBpm
        val rhrScore: Int? = when {
            rhr != null && baseline7d != null -> (88 - (rhr - baseline7d) * 5).coerceIn(30, 100)
            rhr != null -> (100 - ((rhr - 55).coerceAtLeast(0) * 2)).coerceIn(40, 96)
            else -> null
        }

        val spo2 = live.spo2Percent
        val spo2Score: Int? = spo2?.let {
            when {
                it >= 97 -> 96
                it >= 95 -> 84
                else -> 65
            }
        }

        val readinessParts = buildList {
            rhrScore?.let { add(it to 0.45f) }
            sleepScore?.let { add(it to 0.40f) }
            spo2Score?.let { add(it to 0.15f) }
        }
        val readinessScore: Int? = if (readinessParts.isNotEmpty()) {
            val wSum = readinessParts.sumOf { it.second.toDouble() }.toFloat()
            (readinessParts.sumOf { (it.first * it.second).toDouble() }.toFloat() / wSum).toInt().coerceIn(0, 100)
        } else null

        val strainScore = ((live.steps / 8000f) * 85f + (live.calories / 500f) * 15f).toInt().coerceIn(0, 100)

        val statusLabel = when {
            readinessScore == null -> if (live.connectionState == ConnectionState.CONNECTED) "Collecting" else "Idle"
            readinessScore >= 85 -> "Peak"
            readinessScore >= 70 -> "Ready"
            readinessScore >= 55 -> "Moderate"
            else -> "Recover"
        }

        return RecoveryBreakdown(
            sleepScore = sleepScore,
            readinessScore = readinessScore,
            strainScore = strainScore,
            statusLabel = statusLabel,
            rhrBpm = rhr,
            rhrBaseline7d = baseline7d,
            deepSleepPct = deepPct,
            spo2Pct = spo2
        )
    }

    fun refreshHealthConnectStatus() {
        viewModelScope.launch {
            _hcAvailable.value = healthConnect.isAvailable()
            _hcGranted.value = healthConnect.hasAllPermissions()
            _hcReadWorkoutsGranted.value = healthConnect.hasReadWorkoutPermissions()
            if (_hcReadWorkoutsGranted.value) {
                refreshImportedWorkouts()
            }
        }
    }

    fun refreshImportedWorkouts(showFeedback: Boolean = false) {
        viewModelScope.launch {
            _isLoadingWorkouts.value = true
            val canRead = healthConnect.hasReadWorkoutPermissions()
            _hcReadWorkoutsGranted.value = canRead
            if (canRead) {
                val list = healthConnect.readRecentWorkouts(
                    maxHrBpm = settings.value.maxHrBpm,
                    ringHrTimed = liveData.value.storedHrTimed,
                    lookbackDays = 29
                )
                _importedWorkouts.value = list
                _workoutReadDiagnostic.value = healthConnect.lastWorkoutReadDiagnostic
                // Auto-calibrate ring steps-to-distance stride using GPS workouts from Fit/Strava (persisted permanently)
                val cal = healthConnect.calibrateStrideFromWorkouts(
                    ringStepBlocks = liveData.value.stepBlocks,
                    lookbackDays = 90
                )
                if (cal.success) {
                    val cur = settings.value
                    val prevStride = cur.calibratedStrideMeters
                    val prevSamples = cur.strideCalibrationSamples
                    val (finalStride, finalSamples, finalLabel) = if (prevStride in 0.45f..1.45f && prevSamples > cal.sampleCount) {
                        // Preserve lifetime accuracy even as older runs age out of the 90-day window
                        val blended = ((prevStride * prevSamples) + (cal.strideMeters * cal.sampleCount)) / (prevSamples + cal.sampleCount)
                        val totalSamples = (prevSamples + cal.sampleCount).coerceAtMost(999)
                        Triple(
                            blended.coerceIn(0.45f, 1.45f),
                            totalSamples,
                            String.format("%.2f m/step · permanent (%d GPS runs)", blended, totalSamples)
                        )
                    } else {
                        Triple(cal.strideMeters, cal.sampleCount, cal.summary)
                    }
                    prefs.saveStrideCalibration(finalStride, finalSamples, finalLabel)
                }
                // Auto-populate HRR from most recent imported workout if dense HR was present
                val bestHrr = list.firstOrNull { it.hrr1MinDrop != null }
                if (bestHrr != null && bestHrr.hrr1MinDrop != null) {
                    val label = bestHrr.endTime.atZone(ZoneId.systemDefault()).toLocalTime().format(shortTimeFmt)
                    if (settings.value.lastHrrTimeLabel != label) {
                        prefs.recordHrrResult(
                            dropBpm = bestHrr.hrr1MinDrop,
                            peakBpm = bestHrr.maxHrBpm ?: (bestHrr.avgHrBpm ?: 120),
                            timeLabel = label
                        )
                    }
                } else {
                    // If an external workout (e.g. Google Health) ended within the last 90s while ring is connected,
                    // auto-trigger a 60s ring HRR cooldown scan
                    val justEnded = list.firstOrNull {
                        !it.isFromBandit &&
                            (Instant.now().epochSecond - it.endTime.epochSecond) in 0L..90L
                    }
                    if (justEnded != null &&
                        liveData.value.connectionState == ConnectionState.CONNECTED &&
                        !_isMeasuringHrr.value
                    ) {
                        runHrrCooldownCheck(justEnded.maxHrBpm ?: liveData.value.heartRateBpm)
                    }
                }
                if (showFeedback) {
                    val fitCount = list.count { !it.isFromBandit }
                    showToast(
                        if (list.isEmpty()) healthConnect.lastWorkoutReadDiagnostic.ifBlank { "No workouts found in Health Connect (last 29d)" }
                        else "Loaded ${list.size} workouts ($fitCount external)"
                    )
                }
            } else if (showFeedback) {
                showToast("Grant Health Connect read access to import Google Health workouts")
            }
            _isLoadingWorkouts.value = false
        }
    }

    fun calibrateStrideFromGoogleFit() {
        viewModelScope.launch {
            val res = healthConnect.calibrateStrideFromWorkouts(
                ringStepBlocks = liveData.value.stepBlocks,
                lookbackDays = 90
            )
            if (res.success) {
                prefs.saveStrideCalibration(res.strideMeters, res.sampleCount, res.summary)
                showToast("Stride calibrated: ${res.summary}")
            } else {
                showToast(res.summary)
            }
        }
    }

    fun resetStrideCalibration() {
        viewModelScope.launch {
            prefs.resetStrideCalibration()
            showToast("Reset to ring default stride")
        }
    }

    fun showToast(msg: String) {
        _toastMessage.value = msg
        viewModelScope.launch {
            delay(2800)
            if (_toastMessage.value == msg) {
                _toastMessage.value = null
            }
        }
    }

    fun startScan() {
        bleManager.startScan()
        showToast("Scanning for your smart ring…")
    }

    fun stopScan() {
        bleManager.stopScan()
    }

    fun connectToRing(ring: ScannedRing) {
        BanditBleService.start(getApplication())
        bleManager.connect(ring.address, ring.name)
        viewModelScope.launch {
            prefs.saveRing(ring.address, ring.name)
        }
        showToast("Connecting to ${ring.name}…")
    }

    fun reconnectSavedRing() {
        val s = settings.value
        val addr = s.savedRingAddress
        if (addr != null) {
            if (s.autoReconnect) {
                BanditBleService.start(getApplication())
            }
            bleManager.connect(addr, s.displayRingName())
            showToast("Reconnecting to ${s.displayRingName()}…")
        } else {
            startScan()
        }
    }

    fun disconnectRing() {
        BanditBleService.stop(getApplication())
        bleManager.disconnect()
        showToast("Ring disconnected")
    }

    fun toggleFindMyRing() {
        if (liveData.value.findingRing) {
            bleManager.stopFindingRing()
            showToast("Stopped Find My Ring")
        } else {
            bleManager.startFindingRing(settings.value.savedRingAddress)
            showToast("Finding ring: live RSSI + continuous blink")
        }
    }

    fun syncToGoogleNow() {
        if (_isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            if (liveData.value.connectionState == ConnectionState.CONNECTED) {
                bleManager.pullAllData()
                delay(6200)
            }
            val s = settings.value
            val result = healthConnect.syncRingData(
                data = liveData.value,
                options = HealthSyncOptions(
                    syncHeartRate = s.syncHeartRate,
                    syncRestingHeartRate = s.syncRestingHeartRate,
                    syncSpo2 = s.syncSpo2,
                    syncSleep = s.syncSleep,
                    syncSteps = s.syncSteps,
                    syncCalories = s.syncCalories,
                    syncVo2Max = s.syncVo2Max,
                    syncBloodPressure = s.syncBloodPressure,
                    syncBodyProfile = s.syncBodyProfile,
                    syncBmr = s.syncBmr,
                    hrIntervalMinutes = s.autoHrIntervalMinutes.coerceAtLeast(10),
                    maxHrBpm = s.maxHrBpm,
                    lastBpSystolic = s.lastBpSystolic,
                    lastBpDiastolic = s.lastBpDiastolic,
                    profileAge = s.profileAge,
                    profileWeightKg = s.profileWeightKg,
                    profileHeightCm = s.profileHeightCm,
                    profileSex = s.profileSex,
                    calibratedStrideMeters = s.calibratedStrideMeters,
                    confirmedSleepWindow = s.confirmedSleepWindowFor(LocalDate.now())
                )
            )
            _isSyncing.value = false
            if (result.success) {
                val nowStr = LocalTime.now().format(shortTimeFmt)
                _lastSyncTime.value = nowStr
                viewModelScope.launch {
                    prefs.saveLastSyncTime(nowStr)
                    if (result.recordsWritten > 0) {
                        prefs.appendSyncHistory(nowStr, result.recordsWritten, result.summary)
                    }
                }
                refreshImportedWorkouts()
                showToast(
                    if (result.recordsWritten > 0) "Synced ${result.recordsWritten} records to Health Connect"
                    else result.summary
                )
            } else {
                showToast(result.summary)
            }
        }
    }

    fun confirmSleepWindow(startEpochSec: Long, endEpochSec: Long) {
        if (endEpochSec <= startEpochSec + 900L) {
            showToast("Wake time must be after bedtime")
            return
        }
        viewModelScope.launch {
            val today = LocalDate.now()
            val todayIso = today.toString()
            val zone = ZoneId.systemDefault()
            prefs.setConfirmedSleepWindow(todayIso, startEpochSec, endEpochSec)
            prefs.setLastMorningBriefDate(todayIso)

            val d = liveData.value
            val s = settings.value.copy(
                confirmedSleepDate = todayIso,
                confirmedSleepStartEpoch = startEpochSec,
                confirmedSleepEndEpoch = endEpochSec
            )
            val resolved = BanditSleepEngine.resolveOvernightSleep(
                d.sleepBlocks, d.stepBlocks, d.storedHrTimed, today, zone, startEpochSec to endEpochSec
            )
            val sleepMin = BanditSleepEngine.asleepMinutes(resolved)
            val deepMin = resolved.sumOf { b -> b.samples.count { it == SleepStageSample.DEEP } }
            val remMin = resolved.sumOf { b -> b.samples.count { it == SleepStageSample.REM } }
            val rec = computeRecovery(d, s)
            val activeCals = CalorieCalculator.estimateDailyActiveCalories(
                ringCalories = d.calories,
                steps = d.steps,
                storedHrTimed = d.storedHrTimed,
                age = s.profileAge,
                weightKg = s.profileWeightKg,
                heightCm = s.profileHeightCm,
                sex = s.profileSex
            )
            val bedZdt = Instant.ofEpochSecond(startEpochSec).atZone(zone)
            val wakeZdt = Instant.ofEpochSecond(endEpochSec).atZone(zone)
            val bedMinOfDay = bedZdt.hour * 60 + bedZdt.minute
            prefs.recordDailyTrend(
                DailyTrendPoint(
                    dateIso = todayIso,
                    sleepMinutes = sleepMin,
                    readinessScore = rec.readinessScore ?: 0,
                    rhrBpm = rec.rhrBpm ?: 0,
                    strainScore = rec.strainScore,
                    steps = d.steps,
                    calories = activeCals,
                    deepMinutes = deepMin,
                    remMinutes = remMin,
                    spo2Pct = d.spo2Percent ?: 0,
                    bedtimeMinOfDay = bedMinOfDay
                )
            )
            BanditWidgetUpdater.refreshAll(getApplication())

            val hmFmt = DateTimeFormatter.ofPattern("HH:mm")
            val spanLabel = "${bedZdt.format(hmFmt)} → ${wakeZdt.format(hmFmt)}"
            val durLabel = "${sleepMin / 60}h ${sleepMin % 60}m"

            if (_hcGranted.value && s.syncSleep) {
                val res = healthConnect.syncRingData(
                    data = d,
                    options = HealthSyncOptions(
                        syncHeartRate = false,
                        syncRestingHeartRate = false,
                        syncSpo2 = false,
                        syncSleep = true,
                        syncSteps = false,
                        syncCalories = false,
                        syncVo2Max = false,
                        syncBloodPressure = false,
                        syncBodyProfile = false,
                        syncBmr = false,
                        confirmedSleepWindow = startEpochSec to endEpochSec
                    )
                )
                if (res.success && res.recordsWritten > 0) {
                    val nowStr = LocalTime.now().format(shortTimeFmt)
                    prefs.appendSyncHistory(nowStr, res.recordsWritten, "Sleep confirmed: $spanLabel ($durLabel)")
                }
            }
            showToast("Sleep confirmed: $spanLabel ($durLabel)")
        }
    }

    fun resetSleepWindowToAuto() {
        viewModelScope.launch {
            prefs.clearConfirmedSleepWindow()
            BanditWidgetUpdater.refreshAll(getApplication())
            showToast("Sleep window reset to auto-detect")
        }
    }

    fun cycleThemeMode() {
        val current = _themeModeOverride.value ?: settings.value.themeMode
        val next = when (current) {
            "system" -> "light"
            "light" -> "dark"
            else -> "system"
        }
        _themeModeOverride.value = next
        viewModelScope.launch {
            prefs.setThemeMode(next)
            BanditWidgetUpdater.refreshAll(getApplication())
        }
        showToast(
            when (next) {
                "system" -> "Theme: Follow System"
                "light" -> "Theme: Light"
                else -> "Theme: Dark"
            }
        )
    }

    fun setAutoHrInterval(minutes: Int) {
        viewModelScope.launch { prefs.setAutoHrInterval(minutes) }
        if (liveData.value.connectionState == ConnectionState.CONNECTED) {
            bleManager.setAutoHrInterval(minutes)
        }
        showToast(if (minutes == 0) "Auto HR set to Off" else "Auto HR set to every ${minutes}m")
    }

    fun setSelfieGesture(enabled: Boolean) {
        viewModelScope.launch { prefs.setSelfieGesture(enabled) }
        if (liveData.value.connectionState == ConnectionState.CONNECTED) {
            bleManager.setSelfieGesture(enabled)
        }
        showToast("Wave-to-shutter ${if (enabled) "enabled" else "disabled"}")
    }

    fun setAutoSpo2Enabled(enabled: Boolean) {
        viewModelScope.launch { prefs.setAutoSpo2Enabled(enabled) }
        showToast(if (enabled) "Auto SpO₂ while still enabled" else "Auto SpO₂ disabled")
    }

    fun setAutoReconnect(enabled: Boolean) {
        viewModelScope.launch { prefs.setAutoReconnect(enabled) }
        if (enabled && settings.value.savedRingAddress != null) {
            BanditBleService.start(getApplication())
        } else if (!enabled) {
            BanditBleService.stop(getApplication())
        }
    }

    fun setMetricUnits(metric: Boolean) {
        viewModelScope.launch { prefs.setMetricUnits(metric) }
    }

    fun setSyncCadence(cadence: String) {
        viewModelScope.launch { prefs.setSyncCadence(cadence) }
        BanditSyncWorker.schedule(getApplication(), cadence)
        showToast("Background Google sync: $cadence")
    }

    fun setSyncToggle(key: String, enabled: Boolean) {
        viewModelScope.launch { prefs.setSyncToggle(key, enabled) }
    }


    fun startSportSession(sport: SportOption) {
        viewModelScope.launch {
            if (liveData.value.connectionState == ConnectionState.CONNECTED) {
                bleManager.pullAllData()
                delay(700)
            }
            val d = liveData.value
            prefs.startWorkout(
                sport = sport.name,
                startEpoch = Instant.now().epochSecond,
                steps = d.steps,
                distMeters = d.distanceMeters,
                cals = d.calories
            )
            showToast(
                when {
                    sport.trackDistance && sport.trackSteps -> "${sport.label} started — tracking steps, distance, HR & kcal"
                    sport.trackDistance -> "${sport.label} started — tracking distance, HR & kcal"
                    else -> "${sport.label} started — tracking time, HR & kcal"
                }
            )
        }
    }

    fun finishSportSession() {
        val s = settings.value
        val sportName = s.activeWorkoutSport ?: return
        val sport = runCatching { SportOption.valueOf(sportName) }.getOrDefault(SportOption.FUTSAL)
        val startInstant = Instant.ofEpochSecond(s.activeWorkoutStartEpoch.coerceAtLeast(1L))

        viewModelScope.launch {
            _isSyncing.value = true
            if (liveData.value.connectionState == ConnectionState.CONNECTED) {
                bleManager.pullAllData()
                delay(1400)
            } else if (s.savedRingAddress != null) {
                bleManager.connect(s.savedRingAddress, s.savedRingName ?: "Anko Ring")
                var waited = 0
                while (waited < 6000 && liveData.value.connectionState != ConnectionState.CONNECTED) {
                    delay(300)
                    waited += 300
                }
                if (liveData.value.connectionState == ConnectionState.CONNECTED) {
                    delay(2000)
                }
            }

            val endInstant = Instant.now()
            val d = liveData.value
            val deltaSteps = (d.steps - s.activeWorkoutStartSteps).coerceAtLeast(0)
            val rawDeltaDist = (d.distanceMeters - s.activeWorkoutStartDist).coerceAtLeast(0)
            val deltaDist = if (sport.trackSteps && deltaSteps > 0 && s.calibratedStrideMeters in 0.45f..1.45f) {
                s.effectiveDistanceMeters(deltaSteps, rawDeltaDist)
            } else rawDeltaDist
            val deltaCals = (d.calories - s.activeWorkoutStartCals).coerceAtLeast(0)
            val windowHrs = buildWindowHrSamples(d, startInstant, endInstant, s.autoHrIntervalMinutes)
            val durationMin = ((endInstant.epochSecond - startInstant.epochSecond).coerceAtLeast(60L)) / 60.0
            val avgHr = if (windowHrs.isNotEmpty()) windowHrs.map { it.second }.average() else null
            val activeCals = CalorieCalculator.estimateWorkoutActiveCalories(
                durationMinutes = durationMin,
                avgHrBpm = avgHr,
                ringDeltaCalories = deltaCals,
                sportKey = sport.name,
                trackSteps = sport.trackSteps,
                age = s.profileAge,
                weightKg = s.profileWeightKg,
                heightCm = s.profileHeightCm,
                sex = s.profileSex
            )

            val res = healthConnect.writeWorkoutSession(
                sportTitle = sport.label,
                exerciseType = sport.exerciseType,
                startTime = startInstant,
                endTime = endInstant,
                deltaSteps = if (sport.trackSteps) deltaSteps else 0,
                deltaDistanceMeters = if (sport.trackDistance) deltaDist else 0,
                deltaCalories = activeCals,
                hrSamples = windowHrs
            )
            prefs.clearWorkout()
            _isSyncing.value = false
            if (res.success) {
                val nowStr = LocalTime.now().format(shortTimeFmt)
                _lastSyncTime.value = nowStr
                viewModelScope.launch {
                    prefs.saveLastSyncTime(nowStr)
                    prefs.appendSyncHistory(nowStr, res.recordsWritten, res.summary)
                }
                showToast("Saved ${res.summary} → Google Health · Measuring 1m HRR…")
                if (liveData.value.connectionState == ConnectionState.CONNECTED) {
                    val peakHint = windowHrs.maxOfOrNull { it.second } ?: liveData.value.heartRateBpm
                    runHrrCooldownCheck(peakHint)
                }
            } else {
                showToast(res.summary)
            }
        }
    }

    /**
     * 1-Minute Heart Rate Recovery (HRR) check:
     * Streams live HR for 60s after exercise (or on demand), captures starting/peak BPM and 60s cooldown BPM,
     * and records the recovery drop (HR_peak - HR_60s).
     */
    fun runHrrCooldownCheck(peakHrHint: Int? = null) {
        if (_isMeasuringHrr.value) return
        if (liveData.value.connectionState != ConnectionState.CONNECTED) {
            showToast("Connect your ring to measure 1-minute HRR")
            return
        }
        viewModelScope.launch {
            _isMeasuringHrr.value = true
            showToast("1m HRR cooldown started — rest quietly for 60s")
            bleManager.startLiveHeartRate()
            var peakHr = peakHrHint ?: (liveData.value.heartRateBpm ?: 0)
            var endHr = liveData.value.heartRateBpm ?: 0
            // Sample every 2s for 60 seconds
            repeat(30) { idx ->
                delay(2000)
                val cur = liveData.value.heartRateBpm
                if (cur != null && cur in 40..220) {
                    if (idx < 10 && cur > peakHr) peakHr = cur
                    endHr = cur
                }
            }
            bleManager.stopLiveHeartRate()
            _isMeasuringHrr.value = false
            if (peakHr in 50..220 && endHr in 40..220) {
                val drop = (peakHr - endHr).coerceAtLeast(0)
                val nowStr = LocalTime.now().format(shortTimeFmt)
                prefs.recordHrrResult(drop, peakHr, nowStr)
                showToast("1m HRR: −$drop bpm (from $peakHr → $endHr bpm)")
            } else {
                showToast("Could not lock HR during 1m cooldown — try again")
            }
        }
    }


    fun estimatePastWindowDelta(startMinutesAgo: Int, durationMinutes: Int): Triple<Int, Int, Int> {
        val nowSec = Instant.now().epochSecond
        val startSec = nowSec - startMinutesAgo * 60L
        val endSec = (startSec + durationMinutes * 60L).coerceAtMost(nowSec)
        val snaps = BanditPreferences.parseSnapshots(settings.value.snapshotsCsv)
        if (snaps.size < 2) {
            return Triple(0, 0, 0)
        }
        val startSnap = snaps.minByOrNull { kotlin.math.abs(it.epochSec - startSec) } ?: snaps.first()
        val endSnap = snaps.minByOrNull { kotlin.math.abs(it.epochSec - endSec) } ?: snaps.last()
        val dSteps = (endSnap.steps - startSnap.steps).coerceAtLeast(0)
        val dDist = (endSnap.distanceMeters - startSnap.distanceMeters).coerceAtLeast(0)
        val dCals = (endSnap.calories - startSnap.calories).coerceAtLeast(0)
        return Triple(dSteps, dDist, dCals)
    }

    fun logPastSportSession(sport: SportOption, startMinutesAgo: Int, durationMinutes: Int) {
        viewModelScope.launch {
            _isSyncing.value = true
            val nowSec = Instant.now().epochSecond
            val startSec = nowSec - startMinutesAgo * 60L
            val endSec = (startSec + durationMinutes * 60L).coerceAtMost(nowSec)
            val snaps = BanditPreferences.parseSnapshots(settings.value.snapshotsCsv)
            val (dSteps, rawPastDist, dCals) = estimatePastWindowDelta(startMinutesAgo, durationMinutes)
            val dDist = if (sport.trackSteps && dSteps > 0 && settings.value.calibratedStrideMeters in 0.45f..1.45f) {
                settings.value.effectiveDistanceMeters(dSteps, rawPastDist)
            } else rawPastDist
            val snapHrs = snaps
                .filter { it.epochSec in (startSec - 1800L)..(endSec + 1800L) && it.heartRateBpm != null }
                .map { Instant.ofEpochSecond(it.epochSec.coerceIn(startSec, endSec)) to it.heartRateBpm!! }
            val windowHrs = if (snapHrs.size >= 2) snapHrs else buildWindowHrSamples(
                liveData.value,
                Instant.ofEpochSecond(startSec),
                Instant.ofEpochSecond(endSec),
                settings.value.autoHrIntervalMinutes
            )

            val sNow = settings.value
            val avgHr = if (windowHrs.isNotEmpty()) windowHrs.map { it.second }.average() else null
            val activeCals = CalorieCalculator.estimateWorkoutActiveCalories(
                durationMinutes = durationMinutes.toDouble(),
                avgHrBpm = avgHr,
                ringDeltaCalories = dCals,
                sportKey = sport.name,
                trackSteps = sport.trackSteps,
                age = sNow.profileAge,
                weightKg = sNow.profileWeightKg,
                heightCm = sNow.profileHeightCm,
                sex = sNow.profileSex
            )
            val res = healthConnect.writeWorkoutSession(
                sportTitle = sport.label,
                exerciseType = sport.exerciseType,
                startTime = Instant.ofEpochSecond(startSec),
                endTime = Instant.ofEpochSecond(endSec),
                deltaSteps = if (sport.trackSteps) dSteps else 0,
                deltaDistanceMeters = if (sport.trackDistance) dDist else 0,
                deltaCalories = activeCals,
                hrSamples = windowHrs
            )
            _isSyncing.value = false
            if (res.success) {
                val nowStr = LocalTime.now().format(shortTimeFmt)
                _lastSyncTime.value = nowStr
                viewModelScope.launch {
                    prefs.saveLastSyncTime(nowStr)
                    prefs.appendSyncHistory(nowStr, res.recordsWritten, "Backdated: ${res.summary}")
                }
                showToast("Logged past ${res.summary} → Google Health")
            } else {
                showToast(res.summary)
            }
        }
    }


    private fun buildWindowHrSamples(
        d: RingLiveData,
        start: Instant,
        end: Instant,
        intervalMinutes: Int
    ): List<Pair<Instant, Int>> {
        val stepSec = (intervalMinutes.coerceAtLeast(10)) * 60L
        val pool = d.storedHrHistory.ifEmpty { d.hrHistory }
        if (pool.isEmpty()) return emptyList()
        val durationSec = (end.epochSecond - start.epochSecond).coerceAtLeast(60L)
        val count = ((durationSec / stepSec).toInt() + 1).coerceIn(1, pool.size)
        val slice = pool.takeLast(count)
        return slice.mapIndexed { idx, bpm ->
            val t = Instant.ofEpochSecond((start.epochSecond + idx * stepSec).coerceAtMost(end.epochSecond))
            t to bpm
        }
    }

    fun cancelSportSession() {
        viewModelScope.launch {
            prefs.clearWorkout()
            showToast("Workout session discarded")
        }
    }


    /**
     * In-app-only rough optical pulse-wave estimate for blood pressure.
     * Deliberately NOT written to Health Connect / Google Health.
     */
    fun runEstimatedBpCheck() {
        if (_isEstimatingBp.value) return
        viewModelScope.launch {
            _isEstimatingBp.value = true
            val wasConnected = liveData.value.connectionState == ConnectionState.CONNECTED
            if (wasConnected) {
                bleManager.startLiveHeartRate()
                delay(4_500)
                bleManager.stopLiveHeartRate()
            } else {
                delay(600)
            }
            val d = liveData.value
            val hr = d.heartRateBpm ?: d.restingHeartRateBpm
            if (hr == null) {
                _isEstimatingBp.value = false
                showToast("Connect ring or take a Heart Rate reading first")
                return@launch
            }
            val baseline = d.restingHeartRateBpm ?: 64
            // Rough empirical trend estimate relative to resting HR (explicitly marked inaccurate in UI)
            val delta = (hr - baseline).coerceIn(-12, 35)
            val sys = (116 + (delta * 0.65)).toInt().coerceIn(96, 155)
            val dia = (76 + (delta * 0.35)).toInt().coerceIn(60, 100)
            val timeLabel = LocalTime.now().format(shortTimeFmt)
            prefs.recordEstimatedBp(sys, dia, timeLabel)
            _isEstimatingBp.value = false
            showToast("Est. BP: $sys/$dia mmHg (in-app rough trend only)")
        }
    }

    fun buildExportJson(): String {
        val d = liveData.value
        val zone = ZoneId.systemDefault()
        val dtFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
        val overnightBlocks = BanditSleepEngine.resolveOvernightSleep(
            d.sleepBlocks, d.stepBlocks, d.storedHrTimed, LocalDate.now(zone), zone, settings.value.confirmedSleepWindowFor(LocalDate.now(zone))
        )
        val totalSleepMin = BanditSleepEngine.asleepMinutes(overnightBlocks)
        val deepMin = overnightBlocks.sumOf { b -> b.samples.count { it == SleepStageSample.DEEP } }
        val remMin = overnightBlocks.sumOf { b -> b.samples.count { it == SleepStageSample.REM } }
        val lightMin = overnightBlocks.sumOf { b -> b.samples.count { it == SleepStageSample.LIGHT } }

        fun fmtRingTs(ringEpoch: Long): String =
            JRingProtocol.ringLocalEpochToInstant(ringEpoch, zone).atZone(zone).format(dtFmt)

        val hrJson = d.storedHrTimed.sortedBy { it.first }.joinToString(", ") { (ts, bpm) ->
            "{\"t\": \"${fmtRingTs(ts)}\", \"bpm\": $bpm}"
        }
        val stepJson = d.stepBlocks.sortedBy { it.ringEpochSec }.joinToString(", ") { b ->
            "{\"t\": \"${fmtRingTs(b.ringEpochSec)}\", \"steps\": ${b.steps}, \"mins\": [${b.minuteSteps.joinToString(",")}]}"
        }
        val rawSleepJson = d.sleepBlocks.sortedBy { it.ringEpochSec }.joinToString(", ") { b ->
            val dp = b.samples.count { it == SleepStageSample.DEEP }
            val lt = b.samples.count { it == SleepStageSample.LIGHT }
            val rm = b.samples.count { it == SleepStageSample.REM }
            val aw = b.samples.count { it == SleepStageSample.AWAKE }
            "{\"t\": \"${fmtRingTs(b.ringEpochSec)}\", \"deep\": $dp, \"light\": $lt, \"rem\": $rm, \"awake\": $aw}"
        }
        val resolvedSleepJson = overnightBlocks.sortedBy { it.ringEpochSec }.joinToString(", ") { b ->
            val dp = b.samples.count { it == SleepStageSample.DEEP }
            val lt = b.samples.count { it == SleepStageSample.LIGHT }
            val rm = b.samples.count { it == SleepStageSample.REM }
            val aw = b.samples.count { it == SleepStageSample.AWAKE }
            "{\"t\": \"${fmtRingTs(b.ringEpochSec)}\", \"deep\": $dp, \"light\": $lt, \"rem\": $rm, \"awake\": $aw}"
        }

        return buildString {
            appendLine("{")
            appendLine("  \"app\": \"Bandit\",")
            appendLine("  \"ring\": \"${d.connectedName ?: settings.value.savedRingName ?: "Unpaired"}\",")
            appendLine("  \"address\": \"${d.connectedAddress ?: settings.value.savedRingAddress ?: ""}\",")
            appendLine("  \"batteryPercent\": ${d.batteryPercent ?: -1},")
            appendLine("  \"heartRateBpm\": ${d.heartRateBpm ?: -1},")
            appendLine("  \"spo2Percent\": ${d.spo2Percent ?: -1},")
            appendLine("  \"steps\": ${d.steps},")
            appendLine("  \"distanceMeters\": ${d.distanceMeters},")
            appendLine("  \"calories\": ${d.calories},")
            appendLine("  \"sleep\": { \"totalMinutes\": $totalSleepMin, \"deepMinutes\": $deepMin, \"estRemMinutes\": $remMin, \"lightMinutes\": $lightMin },")
            appendLine("  \"rawHrTimed\": [$hrJson],")
            appendLine("  \"rawStepBlocks\": [$stepJson],")
            appendLine("  \"rawRingSleepBlocks\": [$rawSleepJson],")
            appendLine("  \"resolvedSleepBlocks\": [$resolvedSleepJson]")
            append("}")
        }
    }

    private var lastResumePullEpoch: Long = 0L

    fun onAppResumed() {
        val s = settings.value
        val nowSec = Instant.now().epochSecond
        if (s.autoReconnect && s.savedRingAddress != null) {
            BanditBleService.start(getApplication())
            if (liveData.value.connectionState != ConnectionState.CONNECTED) {
                bleManager.connect(s.savedRingAddress, s.displayRingName())
                return
            }
        }
        if (liveData.value.connectionState == ConnectionState.CONNECTED && (nowSec - lastResumePullEpoch) >= 120L) {
            lastResumePullEpoch = nowSec
            bleManager.pullAllData()
        }
    }

    fun setBodyProfile(age: Int, weightKg: Int, heightCm: Int, sex: String) {
        viewModelScope.launch {
            prefs.setBodyProfile(age, weightKg, heightCm, sex)
        }
    }

    fun pullFromRingOnly() {
        if (_isPullingRing.value) return
        val s = settings.value
        if (liveData.value.connectionState != ConnectionState.CONNECTED && s.savedRingAddress == null) {
            showToast("Pair a ring first")
            return
        }
        viewModelScope.launch {
            _isPullingRing.value = true
            try {
                if (liveData.value.connectionState == ConnectionState.CONNECTED) {
                    bleManager.pullAllData()
                    delay(6200)
                } else if (s.savedRingAddress != null) {
                    bleManager.connect(s.savedRingAddress, s.displayRingName())
                    var waited = 0
                    while (waited < 10_000 && !bleManager.gattReady.value) {
                        delay(350)
                        waited += 350
                    }
                    if (bleManager.gattReady.value) {
                        delay(7200)
                    }
                }
                val d = liveData.value
                val hrStr = d.heartRateBpm?.let { "$it bpm" } ?: "HR —"
                val batStr = d.batteryPercent?.let { "$it%" } ?: "—"
                showToast("Ring updated · ${d.steps} steps · $hrStr · $batStr")
            } finally {
                _isPullingRing.value = false
            }
        }
    }

    fun setCustomRingName(name: String) {
        viewModelScope.launch { prefs.setCustomRingName(name) }
        showToast(if (name.trim().isEmpty()) "Reset ring name to default" else "Ring renamed to ${name.trim()}")
    }

    fun setAlertToggle(key: String, enabled: Boolean) {
        viewModelScope.launch { prefs.setAlertToggle(key, enabled) }
    }

    fun setHrThresholds(highBpm: Int, lowBpm: Int) {
        viewModelScope.launch { prefs.setHrThresholds(highBpm, lowBpm) }
        showToast("HR alerts: High ≥ ${highBpm.coerceIn(95, 190)} · Low ≤ ${lowBpm.coerceIn(35, 65)} bpm")
    }

    fun buildExportCsv(): String {
        val trends = BanditPreferences.parseDailyTrends(settings.value.dailyTrendsCsv)
        return buildString {
            appendLine("Date,SleepMinutes,ReadinessScore,RestingHrBpm,StrainScore,Steps")
            trends.forEach { t ->
                appendLine("${t.dateIso},${t.sleepMinutes},${t.readinessScore},${t.rhrBpm},${t.strainScore},${t.steps}")
            }
        }
    }


    fun checkForAppUpdate(userInitiated: Boolean) {
        if (_isCheckingUpdate.value || _updateDownloadProgress.value != null) return
        viewModelScope.launch {
            _isCheckingUpdate.value = true
            try {
                val res = BanditUpdater.checkLatestRelease(getApplication())
                res.onSuccess { info ->
                    _appUpdateInfo.value = info
                    if (userInitiated) {
                        if (info.hasUpdate) {
                            showToast("Update available: Build #${info.latestBuildNumber}")
                        } else {
                            showToast("Bandit is up to date (Build #${info.currentBuildNumber})")
                        }
                    }
                }.onFailure { err ->
                    if (userInitiated) {
                        showToast("Update check failed: ${err.message ?: "network error"}")
                    }
                }
            } finally {
                _isCheckingUpdate.value = false
            }
        }
    }

    fun downloadAndInstallUpdate() {
        val info = _appUpdateInfo.value
        if (info == null || !info.hasUpdate || info.downloadUrl.isBlank()) {
            checkForAppUpdate(userInitiated = true)
            return
        }
        if (_updateDownloadProgress.value != null) return
        viewModelScope.launch {
            _updateDownloadProgress.value = 0f
            try {
                val res = BanditUpdater.downloadApk(
                    context = getApplication(),
                    downloadUrl = info.downloadUrl,
                    onProgress = { pct -> _updateDownloadProgress.value = pct }
                )
                res.onSuccess { apkFile ->
                    val launched = BanditUpdater.launchInstaller(getApplication(), apkFile)
                    if (!launched) {
                        showToast("Allow 'Install unknown apps' for Bandit, then tap Install again")
                    }
                }.onFailure { err ->
                    showToast("Download failed: ${err.message ?: "network error"}")
                }
            } finally {
                _updateDownloadProgress.value = null
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        // Keep BanditBleHolder singleton attached to the ring when UI closes;
        // only disconnect explicitly when user taps Disconnect or disables autoReconnect.
        if (!settings.value.autoReconnect) {
            bleManager.disconnect()
        }
    }
}
