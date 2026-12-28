package com.cmdzero.bandit.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "bandit_prefs")

data class DailyTrendPoint(
    val dateIso: String,
    val sleepMinutes: Int,
    val readinessScore: Int,
    val rhrBpm: Int,
    val strainScore: Int,
    val steps: Int
)

data class ActivitySnapshot(
    val epochSec: Long,
    val steps: Int,
    val distanceMeters: Int,
    val calories: Int,
    val heartRateBpm: Int?
)

data class BanditSettings(
    val savedRingAddress: String? = null,
    val savedRingName: String? = null,
    val darkMode: Boolean = true,
    val themeMode: String = "system",
    val autoHrIntervalMinutes: Int = 10,
    val selfieGesture: Boolean = false,
    val autoReconnect: Boolean = true,
    val metricUnits: Boolean = true,
    val syncCadence: String = "30m",
    val syncHeartRate: Boolean = true,
    val syncRestingHeartRate: Boolean = true,
    val syncSpo2: Boolean = true,
    val syncSleep: Boolean = true,
    val syncSteps: Boolean = true,
    val syncCalories: Boolean = false,
    val activeWorkoutSport: String? = null,
    val activeWorkoutStartEpoch: Long = 0L,
    val activeWorkoutStartSteps: Int = 0,
    val activeWorkoutStartDist: Int = 0,
    val activeWorkoutStartCals: Int = 0,
    val rhrHistoryCsv: String = "",
    val snapshotsCsv: String = "",
    val dailyTrendsCsv: String = "",
    val lastBpSystolic: Int? = null,
    val lastBpDiastolic: Int? = null,
    val lastBpTimeLabel: String? = null,
    val cachedBattery: Int? = null,
    val cachedHr: Int? = null,
    val cachedRhr: Int? = null,
    val cachedSpo2: Int? = null,
    val cachedSteps: Int = 0,
    val cachedDistMeters: Int = 0,
    val cachedCalories: Int = 0,
    val cachedLastSyncTime: String = "Not synced yet",
    val lowBatteryNotified: Boolean = false
)

class BanditPreferences(private val context: Context) {
    private object Keys {
        val RING_ADDRESS = stringPreferencesKey("ring_address")
        val RING_NAME = stringPreferencesKey("ring_name")
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val AUTO_HR_MIN = intPreferencesKey("auto_hr_min")
        val SELFIE_GESTURE = booleanPreferencesKey("selfie_gesture")
        val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
        val METRIC_UNITS = booleanPreferencesKey("metric_units")
        val SYNC_CADENCE = stringPreferencesKey("sync_cadence")
        val SYNC_HR = booleanPreferencesKey("sync_hr")
        val SYNC_RHR = booleanPreferencesKey("sync_rhr")
        val SYNC_SPO2 = booleanPreferencesKey("sync_spo2")
        val SYNC_SLEEP = booleanPreferencesKey("sync_sleep")
        val SYNC_STEPS = booleanPreferencesKey("sync_steps")
        val SYNC_CALORIES = booleanPreferencesKey("sync_calories")
        val WORKOUT_SPORT = stringPreferencesKey("workout_sport")
        val WORKOUT_START_EPOCH = longPreferencesKey("workout_start_epoch")
        val WORKOUT_START_STEPS = intPreferencesKey("workout_start_steps")
        val WORKOUT_START_DIST = intPreferencesKey("workout_start_dist")
        val WORKOUT_START_CALS = intPreferencesKey("workout_start_cals")
        val RHR_HISTORY_CSV = stringPreferencesKey("rhr_history_csv")
        val SNAPSHOTS_CSV = stringPreferencesKey("snapshots_csv")
        val DAILY_TRENDS_CSV = stringPreferencesKey("daily_trends_csv")
        val LAST_BP_SYS = intPreferencesKey("last_bp_sys")
        val LAST_BP_DIA = intPreferencesKey("last_bp_dia")
        val LAST_BP_TIME = stringPreferencesKey("last_bp_time")
        val CACHED_BATTERY = intPreferencesKey("cached_battery")
        val CACHED_HR = intPreferencesKey("cached_hr")
        val CACHED_RHR = intPreferencesKey("cached_rhr")
        val CACHED_SPO2 = intPreferencesKey("cached_spo2")
        val CACHED_STEPS = intPreferencesKey("cached_steps")
        val CACHED_DIST = intPreferencesKey("cached_dist")
        val CACHED_CALS = intPreferencesKey("cached_cals")
        val CACHED_LAST_SYNC = stringPreferencesKey("cached_last_sync")
        val LOW_BATTERY_NOTIFIED = booleanPreferencesKey("low_battery_notified")
    }

    val settingsFlow: Flow<BanditSettings> = context.dataStore.data.map { p ->
        BanditSettings(
            savedRingAddress = p[Keys.RING_ADDRESS],
            savedRingName = p[Keys.RING_NAME],
            darkMode = p[Keys.DARK_MODE] ?: true,
            themeMode = p[Keys.THEME_MODE] ?: "system",
            autoHrIntervalMinutes = p[Keys.AUTO_HR_MIN] ?: 10,
            selfieGesture = p[Keys.SELFIE_GESTURE] ?: false,
            autoReconnect = p[Keys.AUTO_RECONNECT] ?: true,
            metricUnits = p[Keys.METRIC_UNITS] ?: true,
            syncCadence = p[Keys.SYNC_CADENCE] ?: "30m",
            syncHeartRate = p[Keys.SYNC_HR] ?: true,
            syncRestingHeartRate = p[Keys.SYNC_RHR] ?: true,
            syncSpo2 = p[Keys.SYNC_SPO2] ?: true,
            syncSleep = p[Keys.SYNC_SLEEP] ?: true,
            syncSteps = p[Keys.SYNC_STEPS] ?: true,
            syncCalories = p[Keys.SYNC_CALORIES] ?: false,
            activeWorkoutSport = p[Keys.WORKOUT_SPORT],
            activeWorkoutStartEpoch = p[Keys.WORKOUT_START_EPOCH] ?: 0L,
            activeWorkoutStartSteps = p[Keys.WORKOUT_START_STEPS] ?: 0,
            activeWorkoutStartDist = p[Keys.WORKOUT_START_DIST] ?: 0,
            activeWorkoutStartCals = p[Keys.WORKOUT_START_CALS] ?: 0,
            rhrHistoryCsv = p[Keys.RHR_HISTORY_CSV] ?: "",
            snapshotsCsv = p[Keys.SNAPSHOTS_CSV] ?: "",
            dailyTrendsCsv = p[Keys.DAILY_TRENDS_CSV] ?: "",
            lastBpSystolic = p[Keys.LAST_BP_SYS],
            lastBpDiastolic = p[Keys.LAST_BP_DIA],
            lastBpTimeLabel = p[Keys.LAST_BP_TIME],
            cachedBattery = p[Keys.CACHED_BATTERY],
            cachedHr = p[Keys.CACHED_HR],
            cachedRhr = p[Keys.CACHED_RHR],
            cachedSpo2 = p[Keys.CACHED_SPO2],
            cachedSteps = p[Keys.CACHED_STEPS] ?: 0,
            cachedDistMeters = p[Keys.CACHED_DIST] ?: 0,
            cachedCalories = p[Keys.CACHED_CALS] ?: 0,
            cachedLastSyncTime = p[Keys.CACHED_LAST_SYNC] ?: "Not synced yet",
            lowBatteryNotified = p[Keys.LOW_BATTERY_NOTIFIED] ?: false
        )
    }

    suspend fun saveRing(address: String, name: String) {
        context.dataStore.edit {
            it[Keys.RING_ADDRESS] = address
            it[Keys.RING_NAME] = name
        }
    }

    suspend fun setThemeMode(mode: String) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode }
    }

    suspend fun setAutoHrInterval(minutes: Int) {
        context.dataStore.edit { it[Keys.AUTO_HR_MIN] = minutes }
    }

    suspend fun setSelfieGesture(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SELFIE_GESTURE] = enabled }
    }

    suspend fun setAutoReconnect(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_RECONNECT] = enabled }
    }

    suspend fun setMetricUnits(metric: Boolean) {
        context.dataStore.edit { it[Keys.METRIC_UNITS] = metric }
    }

    suspend fun setSyncCadence(cadence: String) {
        context.dataStore.edit { it[Keys.SYNC_CADENCE] = cadence }
    }

    suspend fun setSyncToggle(key: String, enabled: Boolean) {
        context.dataStore.edit {
            when (key) {
                "hr" -> it[Keys.SYNC_HR] = enabled
                "rhr" -> it[Keys.SYNC_RHR] = enabled
                "spo2" -> it[Keys.SYNC_SPO2] = enabled
                "sleep" -> it[Keys.SYNC_SLEEP] = enabled
                "steps" -> it[Keys.SYNC_STEPS] = enabled
                "calories" -> it[Keys.SYNC_CALORIES] = enabled
            }
        }
    }

    suspend fun startWorkout(sport: String, startEpoch: Long, steps: Int, distMeters: Int, cals: Int) {
        context.dataStore.edit {
            it[Keys.WORKOUT_SPORT] = sport
            it[Keys.WORKOUT_START_EPOCH] = startEpoch
            it[Keys.WORKOUT_START_STEPS] = steps
            it[Keys.WORKOUT_START_DIST] = distMeters
            it[Keys.WORKOUT_START_CALS] = cals
        }
    }

    suspend fun clearWorkout() {
        context.dataStore.edit {
            it.remove(Keys.WORKOUT_SPORT)
            it.remove(Keys.WORKOUT_START_EPOCH)
            it.remove(Keys.WORKOUT_START_STEPS)
            it.remove(Keys.WORKOUT_START_DIST)
            it.remove(Keys.WORKOUT_START_CALS)
        }
    }

    suspend fun recordDailyRhr(dateIso: String, rhrBpm: Int) {
        context.dataStore.edit { p ->
            val current = (p[Keys.RHR_HISTORY_CSV] ?: "")
                .split(",")
                .mapNotNull { entry ->
                    val parts = entry.split(":")
                    if (parts.size == 2) parts[0] to (parts[1].toIntOrNull() ?: return@mapNotNull null) else null
                }
                .toMap()
                .toMutableMap()
            current[dateIso] = rhrBpm
            val trimmed = current.entries.sortedBy { it.key }.takeLast(7)
            p[Keys.RHR_HISTORY_CSV] = trimmed.joinToString(",") { "${it.key}:${it.value}" }
        }
    }

    suspend fun recordActivitySnapshot(
        epochSec: Long,
        steps: Int,
        distanceMeters: Int,
        calories: Int,
        heartRateBpm: Int?
    ) {
        if (steps <= 0 && distanceMeters <= 0 && heartRateBpm == null) return
        context.dataStore.edit { p ->
            val cutoff = epochSec - 6 * 3600L // retain 6h so the full 4h window always has clean boundary anchors
            val existing = parseSnapshots(p[Keys.SNAPSHOTS_CSV] ?: "")
                .filter { it.epochSec >= cutoff }
                .toMutableList()
            val last = existing.lastOrNull()
            // Avoid spamming duplicates within 2 minutes unless HR changed
            if (last != null && (epochSec - last.epochSec) < 120L) {
                existing[existing.lastIndex] = ActivitySnapshot(epochSec, steps, distanceMeters, calories, heartRateBpm ?: last.heartRateBpm)
            } else {
                existing += ActivitySnapshot(epochSec, steps, distanceMeters, calories, heartRateBpm)
            }
            p[Keys.SNAPSHOTS_CSV] = existing.takeLast(32).joinToString(";") {
                "${it.epochSec},${it.steps},${it.distanceMeters},${it.calories},${it.heartRateBpm ?: -1}"
            }
        }
    }


    suspend fun recordDailyTrend(point: DailyTrendPoint) {
        context.dataStore.edit { p ->
            val map = parseDailyTrends(p[Keys.DAILY_TRENDS_CSV] ?: "")
                .associateBy { it.dateIso }
                .toMutableMap()
            val prev = map[point.dateIso]
            map[point.dateIso] = DailyTrendPoint(
                dateIso = point.dateIso,
                sleepMinutes = maxOf(point.sleepMinutes, prev?.sleepMinutes ?: 0),
                readinessScore = if (point.readinessScore > 0) point.readinessScore else (prev?.readinessScore ?: 0),
                rhrBpm = if (point.rhrBpm > 0) point.rhrBpm else (prev?.rhrBpm ?: 0),
                strainScore = maxOf(point.strainScore, prev?.strainScore ?: 0),
                steps = maxOf(point.steps, prev?.steps ?: 0)
            )
            val trimmed = map.values.sortedBy { it.dateIso }
            p[Keys.DAILY_TRENDS_CSV] = trimmed.joinToString(";") {
                "${it.dateIso},${it.sleepMinutes},${it.readinessScore},${it.rhrBpm},${it.strainScore},${it.steps}"
            }
        }
    }


    suspend fun saveCachedStats(
        battery: Int?,
        hr: Int?,
        rhr: Int?,
        spo2: Int?,
        steps: Int,
        distMeters: Int,
        calories: Int
    ) {
        context.dataStore.edit {
            if (battery != null) it[Keys.CACHED_BATTERY] = battery
            if (hr != null) it[Keys.CACHED_HR] = hr
            if (rhr != null) it[Keys.CACHED_RHR] = rhr
            if (spo2 != null) it[Keys.CACHED_SPO2] = spo2
            if (steps > 0) it[Keys.CACHED_STEPS] = steps
            if (distMeters > 0) it[Keys.CACHED_DIST] = distMeters
            if (calories > 0) it[Keys.CACHED_CALS] = calories
        }
    }

    suspend fun saveLastSyncTime(label: String) {
        context.dataStore.edit { it[Keys.CACHED_LAST_SYNC] = label }
    }

    suspend fun setLowBatteryNotified(notified: Boolean) {
        context.dataStore.edit { it[Keys.LOW_BATTERY_NOTIFIED] = notified }
    }

    suspend fun recordEstimatedBp(systolic: Int, diastolic: Int, timeLabel: String) {
        context.dataStore.edit {
            it[Keys.LAST_BP_SYS] = systolic
            it[Keys.LAST_BP_DIA] = diastolic
            it[Keys.LAST_BP_TIME] = timeLabel
        }
    }

    companion object {
        fun parseSnapshots(csv: String): List<ActivitySnapshot> {
            if (csv.isBlank()) return emptyList()
            return csv.split(";").mapNotNull { row ->
                val parts = row.split(",")
                if (parts.size < 5) return@mapNotNull null
                val ts = parts[0].toLongOrNull() ?: return@mapNotNull null
                val st = parts[1].toIntOrNull() ?: return@mapNotNull null
                val dm = parts[2].toIntOrNull() ?: return@mapNotNull null
                val cal = parts[3].toIntOrNull() ?: return@mapNotNull null
                val hr = parts[4].toIntOrNull()?.takeIf { it > 0 }
                ActivitySnapshot(ts, st, dm, cal, hr)
            }.sortedBy { it.epochSec }
        }

        fun parseDailyTrends(csv: String): List<DailyTrendPoint> {
            if (csv.isBlank()) return emptyList()
            return csv.split(";").mapNotNull { row ->
                val parts = row.split(",")
                if (parts.size < 6) return@mapNotNull null
                val date = parts[0]
                val sl = parts[1].toIntOrNull() ?: return@mapNotNull null
                val rd = parts[2].toIntOrNull() ?: return@mapNotNull null
                val rhr = parts[3].toIntOrNull() ?: return@mapNotNull null
                val stn = parts[4].toIntOrNull() ?: return@mapNotNull null
                val stp = parts[5].toIntOrNull() ?: return@mapNotNull null
                DailyTrendPoint(date, sl, rd, rhr, stn, stp)
            }.sortedBy { it.dateIso }
        }
    }
}