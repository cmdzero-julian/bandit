package com.cmdzero.bandit.health

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.cmdzero.bandit.ble.BanditBleHolder
import com.cmdzero.bandit.ble.BanditBleService
import com.cmdzero.bandit.ble.ConnectionState
import com.cmdzero.bandit.ble.JRingProtocol
import com.cmdzero.bandit.ble.SleepStageSample
import com.cmdzero.bandit.data.BanditPreferences
import com.cmdzero.bandit.data.DailyTrendPoint
import com.cmdzero.bandit.widget.BanditWidgetUpdater
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

class BanditSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = BanditPreferences(applicationContext)
        val settings = prefs.settingsFlow.first()
        val address = settings.savedRingAddress ?: return Result.success()
        val ringName = settings.displayRingName()
        val nowEpoch = Instant.now().epochSecond
        val todayIso = LocalDate.now().toString()

        val hc = HealthConnectManager(applicationContext)
        if (!hc.isAvailable()) return Result.success()

        val ble = BanditBleHolder.get(applicationContext)
        return try {
            if (settings.autoReconnect) {
                BanditBleService.start(applicationContext)
            }
            val alreadyConnected = ble.liveData.value.connectionState == ConnectionState.CONNECTED && ble.gattReady.value
            if (alreadyConnected) {
                ble.pullAllData()
                delay(7_500)
            } else {
                ble.connect(address, ringName)
                var waited = 0
                while (waited < 15_000 && !ble.gattReady.value) {
                    delay(400)
                    waited += 400
                }
                if (ble.gattReady.value) {
                    delay(8_500)
                }
            }
            if (ble.gattReady.value) {
                val snap = ble.liveData.value
                val prevSnapshots = BanditPreferences.parseSnapshots(settings.snapshotsCsv)

                prefs.saveCachedStats(
                    battery = snap.batteryPercent,
                    hr = snap.heartRateBpm,
                    rhr = snap.restingHeartRateBpm,
                    spo2 = snap.spo2Percent,
                    steps = snap.steps,
                    distMeters = snap.distanceMeters,
                    calories = snap.calories,
                    dateIso = todayIso
                )
                if (snap.sleepBlocks.isNotEmpty()) {
                    prefs.saveCachedSleepBlocks(snap.sleepBlocks)
                }
                if (snap.storedHrTimed.isNotEmpty()) {
                    prefs.saveCachedHrTimed(snap.storedHrTimed)
                }
                if (snap.stepBlocks.isNotEmpty()) {
                    prefs.saveCachedStepBlocks(snap.stepBlocks)
                    val zone = ZoneId.systemDefault()
                    val byDate = snap.stepBlocks.groupBy { b ->
                        JRingProtocol.ringLocalEpochToInstant(b.ringEpochSec, zone).atZone(zone).toLocalDate().toString()
                    }
                    byDate.forEach { (dateIso, blocks) ->
                        val daySteps = blocks.sumOf { it.steps }
                        if (daySteps > 0) {
                            val estCals = CalorieCalculator.estimateDailyActiveCalories(
                                ringCalories = 0,
                                steps = daySteps,
                                storedHrTimed = emptyList(),
                                age = settings.profileAge,
                                weightKg = settings.profileWeightKg,
                                heightCm = settings.profileHeightCm,
                                sex = settings.profileSex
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

                // Low battery alert
                val bat = snap.batteryPercent
                if (bat != null && bat <= BatteryNotifier.LOW_THRESHOLD_PCT && !settings.lowBatteryNotified) {
                    BatteryNotifier.sendLowBatteryAlert(applicationContext, bat, ringName)
                    prefs.setLowBatteryNotified(true)
                } else if (bat != null && bat > BatteryNotifier.RESET_THRESHOLD_PCT && settings.lowBatteryNotified) {
                    prefs.setLowBatteryNotified(false)
                }

                // High / Low HR alerts (2h cooldown; high HR suppressed during active workouts)
                val hrPool = (snap.storedHrHistory.takeLast(4) + listOfNotNull(snap.heartRateBpm))
                    .filter { it in 35..220 }
                val hrCooldownOk = (nowEpoch - settings.lastHrAlertEpoch) >= 7200L
                if (hrPool.isNotEmpty() && hrCooldownOk) {
                    val maxSeen = hrPool.max()
                    val minSeen = hrPool.min()
                    if (settings.highHrAlertEnabled && settings.activeWorkoutSport == null && maxSeen >= settings.highHrThreshold) {
                        BatteryNotifier.sendHighHrAlert(applicationContext, maxSeen, settings.highHrThreshold, ringName)
                        prefs.setLastHrAlertEpoch(nowEpoch)
                    } else if (settings.lowHrAlertEnabled && minSeen <= settings.lowHrThreshold) {
                        BatteryNotifier.sendLowHrAlert(applicationContext, minSeen, settings.lowHrThreshold, ringName)
                        prefs.setLastHrAlertEpoch(nowEpoch)
                    }
                }

                // Auto-detected workout nudge (>= 1500 steps in last 45m with no active workout; 4h cooldown)
                val recentAnchor = prevSnapshots.lastOrNull { (nowEpoch - it.epochSec) in 600L..2700L }
                if (settings.autoWorkoutNudgeEnabled &&
                    settings.activeWorkoutSport == null &&
                    recentAnchor != null &&
                    (nowEpoch - settings.lastWorkoutNudgeEpoch) >= 4 * 3600L
                ) {
                    val burst = (snap.steps - recentAnchor.steps).coerceAtLeast(0)
                    if (burst >= 1500) {
                        BatteryNotifier.sendAutoWorkoutNudge(applicationContext, burst)
                        prefs.setLastWorkoutNudgeEpoch(nowEpoch)
                    }
                }

                prefs.recordActivitySnapshot(
                    epochSec = nowEpoch,
                    steps = snap.steps,
                    distanceMeters = snap.distanceMeters,
                    calories = snap.calories,
                    heartRateBpm = snap.heartRateBpm
                )
                snap.restingHeartRateBpm?.let { rhr ->
                    prefs.recordDailyRhr(todayIso, rhr)
                }

                val confirmedWin = settings.confirmedSleepWindowFor(LocalDate.now())
                val overnightSleep = BanditSleepEngine.resolveOvernightSleep(snap.sleepBlocks, snap.stepBlocks, snap.storedHrTimed, LocalDate.now(), ZoneId.systemDefault(), confirmedWin)
                val sleepMin = BanditSleepEngine.asleepMinutes(overnightSleep)
                if (snap.steps > 0 || sleepMin > 0 || snap.restingHeartRateBpm != null) {
                    val activeCals = CalorieCalculator.estimateDailyActiveCalories(
                        ringCalories = snap.calories,
                        steps = snap.steps,
                        storedHrTimed = snap.storedHrTimed,
                        age = settings.profileAge,
                        weightKg = settings.profileWeightKg,
                        heightCm = settings.profileHeightCm,
                        sex = settings.profileSex
                    )
                    val deepMin = overnightSleep.sumOf { b -> b.samples.count { it == SleepStageSample.DEEP } }
                    val remMin = overnightSleep.sumOf { b -> b.samples.count { it == SleepStageSample.REM } }
                    prefs.recordDailyTrend(
                        DailyTrendPoint(
                            dateIso = todayIso,
                            sleepMinutes = sleepMin,
                            readinessScore = 0,
                            rhrBpm = snap.restingHeartRateBpm ?: 0,
                            strainScore = ((snap.steps / 100f) + (activeCals / 25f)).toInt().coerceIn(0, 100),
                            steps = snap.steps,
                            calories = activeCals,
                            deepMinutes = deepMin,
                            remMinutes = remMin,
                            spo2Pct = snap.spo2Percent ?: 0
                        )
                    )
                }

                val syncRes = hc.syncRingData(
                    data = snap,
                    options = HealthSyncOptions(
                        syncHeartRate = settings.syncHeartRate,
                        syncRestingHeartRate = settings.syncRestingHeartRate,
                        syncSpo2 = settings.syncSpo2,
                        syncSleep = settings.syncSleep,
                        syncSteps = settings.syncSteps,
                        syncCalories = settings.syncCalories,
                        syncVo2Max = settings.syncVo2Max,
                        syncBloodPressure = settings.syncBloodPressure,
                        syncBodyProfile = settings.syncBodyProfile,
                        syncBmr = settings.syncBmr,
                        hrIntervalMinutes = 10,
                        maxHrBpm = settings.maxHrBpm,
                        lastBpSystolic = settings.lastBpSystolic,
                        lastBpDiastolic = settings.lastBpDiastolic,
                        profileAge = settings.profileAge,
                        profileWeightKg = settings.profileWeightKg,
                        profileHeightCm = settings.profileHeightCm,
                        profileSex = settings.profileSex,
                        calibratedStrideMeters = settings.calibratedStrideMeters,
                        confirmedSleepWindow = confirmedWin
                    )
                )
                val nowStr = LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm a"))
                if (syncRes.success) {
                    prefs.saveLastSyncTime(nowStr, nowEpoch)
                    if (syncRes.recordsWritten > 0) {
                        prefs.appendSyncHistory(nowStr, syncRes.recordsWritten, "Auto: ${syncRes.summary}")
                    }
                } else {
                    prefs.appendSyncHistory(nowStr, 0, "Auto failed: ${syncRes.summary}")
                }

                // Morning Sleep Confirmation & Brief (05:00 - 12:59, once per day when overnight sleep is estimated)
                val hour = LocalTime.now().hour
                if (settings.morningBriefEnabled &&
                    hour in 5..12 &&
                    sleepMin >= 45 &&
                    settings.lastMorningBriefDate != todayIso
                ) {
                    val zone = ZoneId.systemDefault()
                    val hmFmt = DateTimeFormatter.ofPattern("HH:mm")
                    val bounds = BanditSleepEngine.estimatedWindowBounds(overnightSleep, zone)
                    val bedLabel = bounds?.first?.let { Instant.ofEpochSecond(it).atZone(zone).format(hmFmt) }
                    val wakeLabel = bounds?.second?.let { Instant.ofEpochSecond(it).atZone(zone).format(hmFmt) }
                    val deepMin = overnightSleep.sumOf { b -> b.samples.count { it == SleepStageSample.DEEP } }
                    val deepPct = if (sleepMin > 0) ((deepMin * 100f) / sleepMin).toInt().coerceIn(0, 100) else 0
                    val needsConfirm = settings.confirmedSleepDate != todayIso
                    BatteryNotifier.sendMorningBrief(
                        context = applicationContext,
                        sleepMinutes = sleepMin,
                        deepPct = deepPct,
                        rhrBpm = snap.restingHeartRateBpm,
                        bedLabel = bedLabel,
                        wakeLabel = wakeLabel,
                        needsConfirm = needsConfirm
                    )
                    prefs.setLastMorningBriefDate(todayIso)
                }
                BanditWidgetUpdater.refreshAll(applicationContext)
            } else {
                // Missed-sync watchdog (> 6h since last successful sync, once per day)
                if (settings.missedSyncAlertEnabled &&
                    settings.lastSyncEpoch > 0L &&
                    settings.lastMissedSyncAlertDate != todayIso
                ) {
                    val hours = (nowEpoch - settings.lastSyncEpoch) / 3600L
                    if (hours >= 6L) {
                        BatteryNotifier.sendMissedSyncAlert(applicationContext, ringName, hours)
                        prefs.setLastMissedSyncAlertDate(todayIso)
                    }
                }
            }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        } finally {
            // Keep ring persistently attached when autoReconnect is enabled
            if (!settings.autoReconnect) {
                ble.disconnect()
            }
        }
    }

    companion object {
        private const val WORK_NAME = "bandit_periodic_google_sync"

        fun schedule(context: Context, @Suppress("UNUSED_PARAMETER") cadence: String = "30m") {
            val wm = WorkManager.getInstance(context)
            val minutes = 30L // Background sync every 30m; ring records HR every 10m
            val request = PeriodicWorkRequestBuilder<BanditSyncWorker>(minutes, TimeUnit.MINUTES)
                .build()
            wm.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }
    }
}
