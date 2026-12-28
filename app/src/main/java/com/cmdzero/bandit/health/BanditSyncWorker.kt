package com.cmdzero.bandit.health

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.cmdzero.bandit.ble.BanditBleManager
import com.cmdzero.bandit.ble.ConnectionState
import com.cmdzero.bandit.data.BanditPreferences
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.util.concurrent.TimeUnit

class BanditSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = BanditPreferences(applicationContext)
        val settings = prefs.settingsFlow.first()
        val address = settings.savedRingAddress ?: return Result.success()
        if (settings.syncCadence == "Manual") return Result.success()

        val hc = HealthConnectManager(applicationContext)
        if (!hc.isAvailable()) return Result.success()

        val ble = BanditBleManager(applicationContext)
        return try {
            ble.connect(address, settings.savedRingName ?: "Anko Ring")
            // Wait up to 12 seconds for BLE connection + startup pull
            var waited = 0
            while (waited < 12_000 && ble.liveData.value.connectionState != ConnectionState.CONNECTED) {
                delay(400)
                waited += 400
            }
            if (ble.liveData.value.connectionState == ConnectionState.CONNECTED) {
                // Allow startup sequence (activity + sleep + HR history) to stream back
                delay(4_500)
                val snap = ble.liveData.value
                prefs.saveCachedStats(
                    battery = snap.batteryPercent,
                    hr = snap.heartRateBpm,
                    rhr = snap.restingHeartRateBpm,
                    spo2 = snap.spo2Percent,
                    steps = snap.steps,
                    distMeters = snap.distanceMeters,
                    calories = snap.calories
                )
                val bat = snap.batteryPercent
                if (bat != null && bat <= BatteryNotifier.LOW_THRESHOLD_PCT && !settings.lowBatteryNotified) {
                    BatteryNotifier.sendLowBatteryAlert(applicationContext, bat)
                    prefs.setLowBatteryNotified(true)
                } else if (bat != null && bat > BatteryNotifier.RESET_THRESHOLD_PCT && settings.lowBatteryNotified) {
                    prefs.setLowBatteryNotified(false)
                }
                prefs.recordActivitySnapshot(
                    epochSec = Instant.now().epochSecond,
                    steps = snap.steps,
                    distanceMeters = snap.distanceMeters,
                    calories = snap.calories,
                    heartRateBpm = snap.heartRateBpm
                )
                hc.syncRingData(
                    data = ble.liveData.value,
                    options = HealthSyncOptions(
                        syncHeartRate = settings.syncHeartRate,
                        syncRestingHeartRate = settings.syncRestingHeartRate,
                        syncSpo2 = settings.syncSpo2,
                        syncSleep = settings.syncSleep,
                        syncSteps = settings.syncSteps,
                        syncCalories = settings.syncCalories
                    )
                )
            }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        } finally {
            ble.disconnect()
        }
    }

    companion object {
        private const val WORK_NAME = "bandit_periodic_google_sync"

        fun schedule(context: Context, cadence: String) {
            val wm = WorkManager.getInstance(context)
            val minutes = when (cadence) {
                "15m" -> 15L
                "30m" -> 30L
                "1h" -> 60L
                else -> {
                    wm.cancelUniqueWork(WORK_NAME)
                    return
                }
            }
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
