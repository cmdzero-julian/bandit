package com.cmdzero.bandit.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.cmdzero.bandit.ble.DecodedPacket
import com.cmdzero.bandit.ble.SleepStageSample
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "bandit_prefs")

data class DailyTrendPoint(
    val dateIso: String,
    val sleepMinutes: Int,
    val readinessScore: Int,
    val rhrBpm: Int,
    val strainScore: Int,
    val steps: Int,
    val calories: Int = 0,
    val deepMinutes: Int = 0,
    val remMinutes: Int = 0,
    val spo2Pct: Int = 0,
    val cardioLoad: Int = 0,
    val bedtimeMinOfDay: Int = -1
)

data class ActivitySnapshot(
    val epochSec: Long,
    val steps: Int,
    val distanceMeters: Int,
    val calories: Int,
    val heartRateBpm: Int?
)

data class PersistedSyncEntry(
    val time: String,
    val records: Int,
    val detail: String
)

data class BanditSettings(
    val savedRingAddress: String? = null,
    val savedRingName: String? = null,
    val customRingName: String? = null,
    val darkMode: Boolean = true,
    val themeMode: String = "system",
    val autoHrIntervalMinutes: Int = 10,
    val selfieGesture: Boolean = false,
    val autoReconnect: Boolean = true,
    val autoSpo2Enabled: Boolean = true,
    val lastAutoSpo2Epoch: Long = 0L,
    val metricUnits: Boolean = true,
    val syncCadence: String = "30m",
    val syncHeartRate: Boolean = true,
    val syncRestingHeartRate: Boolean = true,
    val syncSpo2: Boolean = true,
    val syncSleep: Boolean = true,
    val syncSteps: Boolean = true,
    val syncCalories: Boolean = false,
    val syncVo2Max: Boolean = false,
    val syncBloodPressure: Boolean = false,
    val syncBodyProfile: Boolean = false,
    val syncBmr: Boolean = false,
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
    val lastHrrDropBpm: Int? = null,
    val lastHrrPeakBpm: Int? = null,
    val lastHrrTimeLabel: String? = null,
    val cachedBattery: Int? = null,
    val cachedHr: Int? = null,
    val cachedRhr: Int? = null,
    val cachedSpo2: Int? = null,
    val cachedSteps: Int = 0,
    val cachedDistMeters: Int = 0,
    val cachedCalories: Int = 0,
    val cachedStatsDate: String = "",
    val cachedSleepCsv: String = "",
    val cachedHrTimedCsv: String = "",
    val cachedStepBlocksCsv: String = "",
    val cachedLastSyncTime: String = "Not synced yet",
    val lastSyncEpoch: Long = 0L,
    val syncHistoryCsv: String = "",
    val lowBatteryNotified: Boolean = false,
    val highHrAlertEnabled: Boolean = true,
    val highHrThreshold: Int = 120,
    val lowHrAlertEnabled: Boolean = true,
    val lowHrThreshold: Int = 45,
    val morningBriefEnabled: Boolean = true,
    val lastMorningBriefDate: String = "",
    val missedSyncAlertEnabled: Boolean = true,
    val lastMissedSyncAlertDate: String = "",
    val autoWorkoutNudgeEnabled: Boolean = true,
    val lastWorkoutNudgeEpoch: Long = 0L,
    val lastHrAlertEpoch: Long = 0L,
    val maxHrBpm: Int = 190,
    val sleepGoalMinutes: Int = 450,
    val profileAge: Int = 30,
    val profileWeightKg: Int = 75,
    val profileHeightCm: Int = 175,
    val profileSex: String = "M",
    val calibratedStrideMeters: Float = 0f,
    val strideCalibrationSamples: Int = 0,
    val strideCalibrationLabel: String = "",
    val confirmedSleepDate: String = "",
    val confirmedSleepStartEpoch: Long = 0L,
    val confirmedSleepEndEpoch: Long = 0L
) {
    fun confirmedSleepWindowFor(targetDate: java.time.LocalDate = java.time.LocalDate.now()): Pair<Long, Long>? {
        if (confirmedSleepDate != targetDate.toString()) return null
        if (confirmedSleepStartEpoch <= 0L || confirmedSleepEndEpoch <= confirmedSleepStartEpoch) return null
        return confirmedSleepStartEpoch to confirmedSleepEndEpoch
    }

    fun effectiveDistanceMeters(steps: Int, ringDistanceMeters: Int): Int {
        if (calibratedStrideMeters in 0.45f..1.45f && steps > 0) {
            return kotlin.math.round(steps * calibratedStrideMeters).toInt()
        }
        return if (ringDistanceMeters > 0) ringDistanceMeters else (steps * 0.72f).toInt()
    }

    fun displayRingName(): String =
        customRingName?.trim()?.takeIf { it.isNotEmpty() }
            ?: savedRingName?.trim()?.takeIf { it.isNotEmpty() }
            ?: "Anko Ring"
}

class BanditPreferences(private val context: Context) {
    private object Keys {
        val RING_ADDRESS = stringPreferencesKey("ring_address")
        val RING_NAME = stringPreferencesKey("ring_name")
        val CUSTOM_RING_NAME = stringPreferencesKey("custom_ring_name")
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val AUTO_HR_MIN = intPreferencesKey("auto_hr_min")
        val SELFIE_GESTURE = booleanPreferencesKey("selfie_gesture")
        val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
        val AUTO_SPO2_ENABLED = booleanPreferencesKey("auto_spo2_enabled")
        val LAST_AUTO_SPO2_EPOCH = longPreferencesKey("last_auto_spo2_epoch")
        val METRIC_UNITS = booleanPreferencesKey("metric_units")
        val SYNC_CADENCE = stringPreferencesKey("sync_cadence")
        val SYNC_HR = booleanPreferencesKey("sync_hr")
        val SYNC_RHR = booleanPreferencesKey("sync_rhr")
        val SYNC_SPO2 = booleanPreferencesKey("sync_spo2")
        val SYNC_SLEEP = booleanPreferencesKey("sync_sleep")
        val SYNC_STEPS = booleanPreferencesKey("sync_steps")
        val SYNC_CALORIES = booleanPreferencesKey("sync_calories")
        val SYNC_VO2_MAX = booleanPreferencesKey("sync_vo2_max")
        val SYNC_BLOOD_PRESSURE = booleanPreferencesKey("sync_blood_pressure")
        val SYNC_BODY_PROFILE = booleanPreferencesKey("sync_body_profile")
        val SYNC_BMR = booleanPreferencesKey("sync_bmr")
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
        val LAST_HRR_DROP = intPreferencesKey("last_hrr_drop")
        val LAST_HRR_PEAK = intPreferencesKey("last_hrr_peak")
        val LAST_HRR_TIME = stringPreferencesKey("last_hrr_time")
        val CACHED_BATTERY = intPreferencesKey("cached_battery")
        val CACHED_HR = intPreferencesKey("cached_hr")
        val CACHED_RHR = intPreferencesKey("cached_rhr")
        val CACHED_SPO2 = intPreferencesKey("cached_spo2")
        val CACHED_STEPS = intPreferencesKey("cached_steps")
        val CACHED_DIST = intPreferencesKey("cached_dist")
        val CACHED_CALS = intPreferencesKey("cached_cals")
        val CACHED_STATS_DATE = stringPreferencesKey("cached_stats_date")
        val CACHED_SLEEP_CSV = stringPreferencesKey("cached_sleep_csv")
        val CACHED_HR_TIMED_CSV = stringPreferencesKey("cached_hr_timed_csv")
        val CACHED_STEP_BLOCKS_CSV = stringPreferencesKey("cached_step_blocks_csv")
        val CACHED_LAST_SYNC = stringPreferencesKey("cached_last_sync")
        val LAST_SYNC_EPOCH = longPreferencesKey("last_sync_epoch")
        val SYNC_HISTORY_CSV = stringPreferencesKey("sync_history_csv")
        val LOW_BATTERY_NOTIFIED = booleanPreferencesKey("low_battery_notified")
        val HIGH_HR_ALERT_ON = booleanPreferencesKey("high_hr_alert_on")
        val HIGH_HR_THRESHOLD = intPreferencesKey("high_hr_threshold")
        val LOW_HR_ALERT_ON = booleanPreferencesKey("low_hr_alert_on")
        val LOW_HR_THRESHOLD = intPreferencesKey("low_hr_threshold")
        val MORNING_BRIEF_ON = booleanPreferencesKey("morning_brief_on")
        val LAST_MORNING_BRIEF_DATE = stringPreferencesKey("last_morning_brief_date")
        val MISSED_SYNC_ALERT_ON = booleanPreferencesKey("missed_sync_alert_on")
        val LAST_MISSED_SYNC_DATE = stringPreferencesKey("last_missed_sync_date")
        val AUTO_WORKOUT_NUDGE_ON = booleanPreferencesKey("auto_workout_nudge_on")
        val LAST_WORKOUT_NUDGE_EPOCH = longPreferencesKey("last_workout_nudge_epoch")
        val LAST_HR_ALERT_EPOCH = longPreferencesKey("last_hr_alert_epoch")
        val MAX_HR_BPM = intPreferencesKey("max_hr_bpm")
        val SLEEP_GOAL_MIN = intPreferencesKey("sleep_goal_min")
        val PROFILE_AGE = intPreferencesKey("profile_age")
        val PROFILE_WEIGHT_KG = intPreferencesKey("profile_weight_kg")
        val PROFILE_HEIGHT_CM = intPreferencesKey("profile_height_cm")
        val PROFILE_SEX = stringPreferencesKey("profile_sex")
        val CALIBRATED_STRIDE_M = floatPreferencesKey("calibrated_stride_m")
        val STRIDE_CAL_SAMPLES = intPreferencesKey("stride_cal_samples")
        val STRIDE_CAL_LABEL = stringPreferencesKey("stride_cal_label")
        val CONFIRMED_SLEEP_DATE = stringPreferencesKey("confirmed_sleep_date")
        val CONFIRMED_SLEEP_START_EPOCH = longPreferencesKey("confirmed_sleep_start_epoch")
        val CONFIRMED_SLEEP_END_EPOCH = longPreferencesKey("confirmed_sleep_end_epoch")
    }

    val settingsFlow: Flow<BanditSettings> = context.dataStore.data.map { p ->
        BanditSettings(
            savedRingAddress = p[Keys.RING_ADDRESS],
            savedRingName = p[Keys.RING_NAME],
            customRingName = p[Keys.CUSTOM_RING_NAME],
            darkMode = p[Keys.DARK_MODE] ?: true,
            themeMode = p[Keys.THEME_MODE] ?: "system",
            autoHrIntervalMinutes = 10,
            selfieGesture = p[Keys.SELFIE_GESTURE] ?: false,
            autoReconnect = p[Keys.AUTO_RECONNECT] ?: true,
            autoSpo2Enabled = p[Keys.AUTO_SPO2_ENABLED] ?: true,
            lastAutoSpo2Epoch = p[Keys.LAST_AUTO_SPO2_EPOCH] ?: 0L,
            metricUnits = p[Keys.METRIC_UNITS] ?: true,
            syncCadence = "30m",
            syncHeartRate = p[Keys.SYNC_HR] ?: true,
            syncRestingHeartRate = p[Keys.SYNC_RHR] ?: true,
            syncSpo2 = p[Keys.SYNC_SPO2] ?: true,
            syncSleep = p[Keys.SYNC_SLEEP] ?: true,
            syncSteps = p[Keys.SYNC_STEPS] ?: true,
            syncCalories = p[Keys.SYNC_CALORIES] ?: false,
            syncVo2Max = p[Keys.SYNC_VO2_MAX] ?: false,
            syncBloodPressure = p[Keys.SYNC_BLOOD_PRESSURE] ?: false,
            syncBodyProfile = p[Keys.SYNC_BODY_PROFILE] ?: false,
            syncBmr = p[Keys.SYNC_BMR] ?: false,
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
            lastHrrDropBpm = p[Keys.LAST_HRR_DROP],
            lastHrrPeakBpm = p[Keys.LAST_HRR_PEAK],
            lastHrrTimeLabel = p[Keys.LAST_HRR_TIME],
            cachedBattery = p[Keys.CACHED_BATTERY],
            cachedHr = p[Keys.CACHED_HR],
            cachedRhr = p[Keys.CACHED_RHR],
            cachedSpo2 = p[Keys.CACHED_SPO2],
            cachedSteps = p[Keys.CACHED_STEPS] ?: 0,
            cachedDistMeters = p[Keys.CACHED_DIST] ?: 0,
            cachedCalories = p[Keys.CACHED_CALS] ?: 0,
            cachedStatsDate = p[Keys.CACHED_STATS_DATE] ?: "",
            cachedSleepCsv = p[Keys.CACHED_SLEEP_CSV] ?: "",
            cachedHrTimedCsv = p[Keys.CACHED_HR_TIMED_CSV] ?: "",
            cachedStepBlocksCsv = p[Keys.CACHED_STEP_BLOCKS_CSV] ?: "",
            cachedLastSyncTime = p[Keys.CACHED_LAST_SYNC] ?: "Not synced yet",
            lastSyncEpoch = p[Keys.LAST_SYNC_EPOCH] ?: 0L,
            syncHistoryCsv = p[Keys.SYNC_HISTORY_CSV] ?: "",
            lowBatteryNotified = p[Keys.LOW_BATTERY_NOTIFIED] ?: false,
            highHrAlertEnabled = p[Keys.HIGH_HR_ALERT_ON] ?: true,
            highHrThreshold = p[Keys.HIGH_HR_THRESHOLD] ?: 120,
            lowHrAlertEnabled = p[Keys.LOW_HR_ALERT_ON] ?: true,
            lowHrThreshold = p[Keys.LOW_HR_THRESHOLD] ?: 45,
            morningBriefEnabled = p[Keys.MORNING_BRIEF_ON] ?: true,
            lastMorningBriefDate = p[Keys.LAST_MORNING_BRIEF_DATE] ?: "",
            missedSyncAlertEnabled = p[Keys.MISSED_SYNC_ALERT_ON] ?: true,
            lastMissedSyncAlertDate = p[Keys.LAST_MISSED_SYNC_DATE] ?: "",
            autoWorkoutNudgeEnabled = p[Keys.AUTO_WORKOUT_NUDGE_ON] ?: true,
            lastWorkoutNudgeEpoch = p[Keys.LAST_WORKOUT_NUDGE_EPOCH] ?: 0L,
            lastHrAlertEpoch = p[Keys.LAST_HR_ALERT_EPOCH] ?: 0L,
            maxHrBpm = p[Keys.MAX_HR_BPM] ?: 190,
            sleepGoalMinutes = p[Keys.SLEEP_GOAL_MIN] ?: 450,
            profileAge = p[Keys.PROFILE_AGE] ?: 30,
            profileWeightKg = p[Keys.PROFILE_WEIGHT_KG] ?: 75,
            profileHeightCm = p[Keys.PROFILE_HEIGHT_CM] ?: 175,
            profileSex = p[Keys.PROFILE_SEX] ?: "M",
            calibratedStrideMeters = p[Keys.CALIBRATED_STRIDE_M] ?: 0f,
            strideCalibrationSamples = p[Keys.STRIDE_CAL_SAMPLES] ?: 0,
            strideCalibrationLabel = p[Keys.STRIDE_CAL_LABEL] ?: "",
            confirmedSleepDate = p[Keys.CONFIRMED_SLEEP_DATE] ?: "",
            confirmedSleepStartEpoch = p[Keys.CONFIRMED_SLEEP_START_EPOCH] ?: 0L,
            confirmedSleepEndEpoch = p[Keys.CONFIRMED_SLEEP_END_EPOCH] ?: 0L
        )
    }

    suspend fun saveRing(address: String, name: String) {
        context.dataStore.edit {
            it[Keys.RING_ADDRESS] = address
            it[Keys.RING_NAME] = name
        }
    }

    suspend fun saveStrideCalibration(strideMeters: Float, samples: Int, label: String) {
        context.dataStore.edit {
            it[Keys.CALIBRATED_STRIDE_M] = strideMeters.coerceIn(0.45f, 1.45f)
            it[Keys.STRIDE_CAL_SAMPLES] = samples.coerceAtLeast(1)
            it[Keys.STRIDE_CAL_LABEL] = label
        }
    }

    suspend fun resetStrideCalibration() {
        context.dataStore.edit {
            it.remove(Keys.CALIBRATED_STRIDE_M)
            it.remove(Keys.STRIDE_CAL_SAMPLES)
            it.remove(Keys.STRIDE_CAL_LABEL)
        }
    }

    suspend fun setBodyProfile(age: Int, weightKg: Int, heightCm: Int, sex: String) {
        val safeAge = age.coerceIn(14, 95)
        context.dataStore.edit {
            it[Keys.PROFILE_AGE] = safeAge
            it[Keys.PROFILE_WEIGHT_KG] = weightKg.coerceIn(35, 220)
            it[Keys.PROFILE_HEIGHT_CM] = heightCm.coerceIn(120, 230)
            it[Keys.PROFILE_SEX] = if (sex.equals("F", ignoreCase = true)) "F" else "M"
            it[Keys.MAX_HR_BPM] = (220 - safeAge).coerceIn(130, 210)
        }
    }

    suspend fun setCustomRingName(name: String) {
        context.dataStore.edit {
            val cleaned = name.trim()
            if (cleaned.isEmpty()) it.remove(Keys.CUSTOM_RING_NAME)
            else it[Keys.CUSTOM_RING_NAME] = cleaned.take(28)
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

    suspend fun setAutoSpo2Enabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_SPO2_ENABLED] = enabled }
    }

    suspend fun setLastAutoSpo2Epoch(epochSec: Long) {
        context.dataStore.edit { it[Keys.LAST_AUTO_SPO2_EPOCH] = epochSec }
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
                "vo2max" -> it[Keys.SYNC_VO2_MAX] = enabled
                "bp" -> it[Keys.SYNC_BLOOD_PRESSURE] = enabled
                "body" -> it[Keys.SYNC_BODY_PROFILE] = enabled
                "bmr" -> it[Keys.SYNC_BMR] = enabled
            }
        }
    }

    suspend fun setAlertToggle(key: String, enabled: Boolean) {
        context.dataStore.edit {
            when (key) {
                "high_hr" -> it[Keys.HIGH_HR_ALERT_ON] = enabled
                "low_hr" -> it[Keys.LOW_HR_ALERT_ON] = enabled
                "morning_brief" -> it[Keys.MORNING_BRIEF_ON] = enabled
                "missed_sync" -> it[Keys.MISSED_SYNC_ALERT_ON] = enabled
                "workout_nudge" -> it[Keys.AUTO_WORKOUT_NUDGE_ON] = enabled
            }
        }
    }

    suspend fun setHrThresholds(highBpm: Int, lowBpm: Int) {
        context.dataStore.edit {
            it[Keys.HIGH_HR_THRESHOLD] = highBpm.coerceIn(95, 190)
            it[Keys.LOW_HR_THRESHOLD] = lowBpm.coerceIn(35, 65)
        }
    }

    suspend fun setLastHrAlertEpoch(epochSec: Long) {
        context.dataStore.edit { it[Keys.LAST_HR_ALERT_EPOCH] = epochSec }
    }

    suspend fun setLastMorningBriefDate(dateIso: String) {
        context.dataStore.edit { it[Keys.LAST_MORNING_BRIEF_DATE] = dateIso }
    }

    suspend fun setConfirmedSleepWindow(dateIso: String, startEpochSec: Long, endEpochSec: Long) {
        context.dataStore.edit {
            it[Keys.CONFIRMED_SLEEP_DATE] = dateIso
            it[Keys.CONFIRMED_SLEEP_START_EPOCH] = startEpochSec
            it[Keys.CONFIRMED_SLEEP_END_EPOCH] = endEpochSec
        }
    }

    suspend fun clearConfirmedSleepWindow() {
        context.dataStore.edit {
            it.remove(Keys.CONFIRMED_SLEEP_DATE)
            it.remove(Keys.CONFIRMED_SLEEP_START_EPOCH)
            it.remove(Keys.CONFIRMED_SLEEP_END_EPOCH)
        }
    }

    suspend fun setLastMissedSyncAlertDate(dateIso: String) {
        context.dataStore.edit { it[Keys.LAST_MISSED_SYNC_DATE] = dateIso }
    }

    suspend fun setLastWorkoutNudgeEpoch(epochSec: Long) {
        context.dataStore.edit { it[Keys.LAST_WORKOUT_NUDGE_EPOCH] = epochSec }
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
            val cutoff = epochSec - 6 * 3600L
            val existing = parseSnapshots(p[Keys.SNAPSHOTS_CSV] ?: "")
                .filter { it.epochSec >= cutoff }
                .toMutableList()
            val last = existing.lastOrNull()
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
                steps = maxOf(point.steps, prev?.steps ?: 0),
                calories = maxOf(point.calories, prev?.calories ?: 0),
                deepMinutes = maxOf(point.deepMinutes, prev?.deepMinutes ?: 0),
                remMinutes = maxOf(point.remMinutes, prev?.remMinutes ?: 0),
                spo2Pct = if (point.spo2Pct > 0) point.spo2Pct else (prev?.spo2Pct ?: 0),
                cardioLoad = maxOf(point.cardioLoad, prev?.cardioLoad ?: 0),
                bedtimeMinOfDay = if (point.bedtimeMinOfDay >= 0) point.bedtimeMinOfDay else (prev?.bedtimeMinOfDay ?: -1)
            )
            val trimmed = map.values.sortedBy { it.dateIso }
            p[Keys.DAILY_TRENDS_CSV] = trimmed.joinToString(";") {
                "${it.dateIso},${it.sleepMinutes},${it.readinessScore},${it.rhrBpm},${it.strainScore},${it.steps},${it.calories},${it.deepMinutes},${it.remMinutes},${it.spo2Pct},${it.cardioLoad},${it.bedtimeMinOfDay}"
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
        calories: Int,
        dateIso: String = ""
    ) {
        context.dataStore.edit {
            if (battery != null) it[Keys.CACHED_BATTERY] = battery
            if (hr != null) it[Keys.CACHED_HR] = hr
            if (rhr != null) it[Keys.CACHED_RHR] = rhr
            if (spo2 != null) it[Keys.CACHED_SPO2] = spo2
            if (steps > 0) it[Keys.CACHED_STEPS] = steps
            if (distMeters > 0) it[Keys.CACHED_DIST] = distMeters
            if (calories > 0) it[Keys.CACHED_CALS] = calories
            if (dateIso.isNotBlank()) it[Keys.CACHED_STATS_DATE] = dateIso
        }
    }

    suspend fun saveCachedSleepBlocks(blocks: List<DecodedPacket.SleepBlock>) {
        if (blocks.isEmpty()) return
        val encoded = blocks.takeLast(128).joinToString(";") { b ->
            val codeStr = b.samples.joinToString("") { s ->
                when (s) {
                    SleepStageSample.DEEP -> "D"
                    SleepStageSample.LIGHT -> "L"
                    SleepStageSample.REM -> "R"
                    SleepStageSample.AWAKE -> "A"
                }
            }
            "${b.ringEpochSec}:$codeStr"
        }
        context.dataStore.edit { it[Keys.CACHED_SLEEP_CSV] = encoded }
    }

    suspend fun saveCachedHrTimed(timed: List<Pair<Long, Int>>) {
        if (timed.isEmpty()) return
        val encoded = timed.takeLast(288).joinToString(";") { (ts, bpm) -> "$ts:$bpm" }
        context.dataStore.edit { it[Keys.CACHED_HR_TIMED_CSV] = encoded }
    }

    suspend fun saveCachedStepBlocks(blocks: List<DecodedPacket.StepBlock>) {
        if (blocks.isEmpty()) return
        val encoded = blocks.takeLast(288).joinToString(";") { b ->
            val mins = if (b.minuteSteps.isNotEmpty()) ":" + b.minuteSteps.joinToString(",") else ""
            "${b.ringEpochSec}:${b.steps}$mins"
        }
        context.dataStore.edit { it[Keys.CACHED_STEP_BLOCKS_CSV] = encoded }
    }

    suspend fun saveLastSyncTime(label: String, epochSec: Long = System.currentTimeMillis() / 1000L) {
        context.dataStore.edit {
            it[Keys.CACHED_LAST_SYNC] = label
            it[Keys.LAST_SYNC_EPOCH] = epochSec
        }
    }

    suspend fun appendSyncHistory(time: String, records: Int, detail: String) {
        val safeDetail = detail.replace("|", "/").replace("\n", " ")
        context.dataStore.edit { p ->
            val cur = parseSyncHistory(p[Keys.SYNC_HISTORY_CSV] ?: "")
            val updated = (listOf(PersistedSyncEntry(time, records, safeDetail)) + cur).take(10)
            p[Keys.SYNC_HISTORY_CSV] = updated.joinToString("\n") { "${it.time}|${it.records}|${it.detail}" }
        }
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

    suspend fun recordHrrResult(dropBpm: Int, peakBpm: Int, timeLabel: String) {
        context.dataStore.edit {
            it[Keys.LAST_HRR_DROP] = dropBpm
            it[Keys.LAST_HRR_PEAK] = peakBpm
            it[Keys.LAST_HRR_TIME] = timeLabel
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
                val cal = parts.getOrNull(6)?.toIntOrNull() ?: 0
                val deep = parts.getOrNull(7)?.toIntOrNull() ?: 0
                val rem = parts.getOrNull(8)?.toIntOrNull() ?: 0
                val spo2 = parts.getOrNull(9)?.toIntOrNull() ?: 0
                val load = parts.getOrNull(10)?.toIntOrNull() ?: 0
                val bed = parts.getOrNull(11)?.toIntOrNull() ?: -1
                DailyTrendPoint(date, sl, rd, rhr, stn, stp, cal, deep, rem, spo2, load, bed)
            }.sortedBy { it.dateIso }
        }

        fun parseCachedSleepBlocks(csv: String): List<DecodedPacket.SleepBlock> {
            if (csv.isBlank()) return emptyList()
            return csv.split(";").mapNotNull { entry ->
                val parts = entry.split(":")
                if (parts.size != 2) return@mapNotNull null
                val ts = parts[0].toLongOrNull() ?: return@mapNotNull null
                val samples = parts[1].map { ch ->
                    when (ch) {
                        'D' -> SleepStageSample.DEEP
                        'L' -> SleepStageSample.LIGHT
                        'R' -> SleepStageSample.REM
                        else -> SleepStageSample.AWAKE
                    }
                }
                if (samples.isEmpty()) null else DecodedPacket.SleepBlock(ts, samples)
            }.sortedBy { it.ringEpochSec }
        }

        fun parseCachedHrTimed(csv: String): List<Pair<Long, Int>> {
            if (csv.isBlank()) return emptyList()
            return csv.split(";").mapNotNull { entry ->
                val parts = entry.split(":")
                if (parts.size != 2) return@mapNotNull null
                val ts = parts[0].toLongOrNull() ?: return@mapNotNull null
                val bpm = parts[1].toIntOrNull()?.takeIf { it in 35..220 } ?: return@mapNotNull null
                ts to bpm
            }.sortedBy { it.first }
        }

        fun parseCachedStepBlocks(csv: String): List<DecodedPacket.StepBlock> {
            if (csv.isBlank()) return emptyList()
            return csv.split(";").mapNotNull { entry ->
                val parts = entry.split(":")
                if (parts.size < 2) return@mapNotNull null
                val ts = parts[0].toLongOrNull() ?: return@mapNotNull null
                val steps = parts[1].toIntOrNull()?.takeIf { it >= 0 } ?: return@mapNotNull null
                val mins = parts.getOrNull(2)
                    ?.split(",")
                    ?.mapNotNull { it.toIntOrNull() }
                    ?: emptyList()
                DecodedPacket.StepBlock(ts, steps, mins)
            }.sortedBy { it.ringEpochSec }
        }

        fun parseSyncHistory(csv: String): List<PersistedSyncEntry> {
            if (csv.isBlank()) return emptyList()
            return csv.split("\n").mapNotNull { line ->
                val parts = line.split("|", limit = 3)
                if (parts.size < 3) return@mapNotNull null
                val recs = parts[1].toIntOrNull() ?: return@mapNotNull null
                PersistedSyncEntry(parts[0], recs, parts[2])
            }
        }
    }
}
