package com.cmdzero.bandit.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.BasalMetabolicRateRecord
import androidx.health.connect.client.records.BloodPressureRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HeightRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsCadenceRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.Vo2MaxRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Length
import androidx.health.connect.client.units.Mass
import androidx.health.connect.client.units.Power
import androidx.health.connect.client.units.Pressure
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Percentage
import kotlin.math.roundToInt
import com.cmdzero.bandit.ble.DecodedPacket
import com.cmdzero.bandit.ble.JRingProtocol
import com.cmdzero.bandit.ble.RingLiveData
import com.cmdzero.bandit.ble.SleepStageSample
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

data class HealthSyncOptions(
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
    val hrIntervalMinutes: Int = 10,
    val maxHrBpm: Int = 190,
    val lastBpSystolic: Int? = null,
    val lastBpDiastolic: Int? = null,
    val profileAge: Int = 30,
    val profileWeightKg: Int = 75,
    val profileHeightCm: Int = 175,
    val profileSex: String = "M",
    val calibratedStrideMeters: Float = 0f,
    val confirmedSleepWindow: Pair<Long, Long>? = null
)

data class HealthSyncResult(
    val success: Boolean,
    val recordsWritten: Int,
    val summary: String
)

data class StrideCalibrationResult(
    val success: Boolean,
    val strideMeters: Float = 0f,
    val sampleCount: Int = 0,
    val totalGpsKm: Double = 0.0,
    val summary: String
)

data class ExternalWorkoutSession(
    val id: String,
    val title: String,
    val exerciseType: Int,
    val sourcePackage: String,
    val sourceLabel: String,
    val startTime: Instant,
    val endTime: Instant,
    val durationMinutes: Int,
    val avgHrBpm: Int?,
    val maxHrBpm: Int?,
    val hrSampleCount: Int,
    val zone1Min: Int,
    val zone2Min: Int,
    val zone3Min: Int,
    val zone4Min: Int,
    val zone5Min: Int,
    val cardioLoad: Int,
    val hrr1MinDrop: Int? = null
) {
    val isFromBandit: Boolean get() = sourcePackage == "com.cmdzero.bandit"
}

class HealthConnectManager(private val context: Context) {

    val requiredPermissions: Set<String> = setOf(
        HealthPermission.getWritePermission(HeartRateRecord::class),
        HealthPermission.getWritePermission(RestingHeartRateRecord::class),
        HealthPermission.getWritePermission(OxygenSaturationRecord::class),
        HealthPermission.getWritePermission(SleepSessionRecord::class),
        HealthPermission.getWritePermission(StepsRecord::class),
        HealthPermission.getWritePermission(DistanceRecord::class),
        HealthPermission.getWritePermission(ActiveCaloriesBurnedRecord::class),
        HealthPermission.getWritePermission(ExerciseSessionRecord::class),
        HealthPermission.getWritePermission(StepsCadenceRecord::class),
        HealthPermission.getWritePermission(Vo2MaxRecord::class),
        HealthPermission.getWritePermission(BloodPressureRecord::class),
        HealthPermission.getWritePermission(WeightRecord::class),
        HealthPermission.getWritePermission(HeightRecord::class),
        HealthPermission.getWritePermission(BasalMetabolicRateRecord::class),
        HealthPermission.getReadPermission(ExerciseSessionRecord::class),
        HealthPermission.getReadPermission(HeartRateRecord::class),
        HealthPermission.getReadPermission(DistanceRecord::class),
        HealthPermission.getReadPermission(StepsRecord::class)
    )

    fun isAvailable(): Boolean {
        return HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE
    }

    private fun clientOrNull(): HealthConnectClient? {
        return if (isAvailable()) HealthConnectClient.getOrCreate(context) else null
    }

    suspend fun hasAllPermissions(): Boolean {
        val client = clientOrNull() ?: return false
        val granted = runCatching { client.permissionController.getGrantedPermissions() }
            .getOrDefault(emptySet())
        return granted.containsAll(requiredPermissions)
    }

    suspend fun hasReadWorkoutPermissions(): Boolean {
        val client = clientOrNull() ?: return false
        val granted = runCatching { client.permissionController.getGrantedPermissions() }
            .getOrDefault(emptySet())
        return granted.contains(HealthPermission.getReadPermission(ExerciseSessionRecord::class))
    }

    /**
     * Read-only import of recent workouts (Google Fit, Bandit, or any Health Connect app)
     * paired with Health Connect + ring HR samples in each workout window to compute
     * Zone 1–5 minutes and Cardio Load. Never writes imported sessions back to Health Connect.
     */
    @Volatile
    var lastWorkoutReadDiagnostic: String = ""
        private set

    suspend fun readRecentWorkouts(
        maxHrBpm: Int,
        ringHrTimed: List<Pair<Long, Int>>,
        lookbackDays: Long = 30
    ): List<ExternalWorkoutSession> {
        val client = clientOrNull() ?: run {
            lastWorkoutReadDiagnostic = "Health Connect unavailable"
            return emptyList()
        }
        val granted = runCatching { client.permissionController.getGrantedPermissions() }
            .getOrDefault(emptySet())
        if (!granted.contains(HealthPermission.getReadPermission(ExerciseSessionRecord::class))) {
            lastWorkoutReadDiagnostic = "Read Exercise permission not granted"
            return emptyList()
        }

        val now = Instant.now()
        // Cap at 29 days to stay strictly inside Health Connect's 30-day non-historical read window
        val safeLookback = lookbackDays.coerceIn(1L, 29L)
        val since = now.minus(safeLookback, ChronoUnit.DAYS)
        val zone = ZoneId.systemDefault()
        val safeMaxHr = maxHrBpm.coerceIn(130, 220)

        // Paginated newest-first read so recent workouts are never cut off by page 1
        val sessions = mutableListOf<ExerciseSessionRecord>()
        var sessionError: String? = null
        runCatching {
            var pageToken: String? = null
            var pages = 0
            do {
                val resp = client.readRecords(
                    ReadRecordsRequest(
                        recordType = ExerciseSessionRecord::class,
                        timeRangeFilter = TimeRangeFilter.between(since, now),
                        ascendingOrder = false,
                        pageSize = 200,
                        pageToken = pageToken
                    )
                )
                sessions += resp.records
                pageToken = resp.pageToken
                pages++
            } while (pageToken != null && pages < 5 && sessions.size < 200)
        }.onFailure { err ->
            sessionError = err.message ?: err.javaClass.simpleName
        }

        if (sessionError != null) {
            lastWorkoutReadDiagnostic = "Health Connect read error: $sessionError"
            return emptyList()
        }
        if (sessions.isEmpty()) {
            lastWorkoutReadDiagnostic = "0 exercise sessions in Health Connect (last ${safeLookback}d) — check that Google Health / Strava has Write Exercise enabled in Health Connect."
            return emptyList()
        }

        // Collect HR samples from Health Connect (paginated newest-first so 10m per-reading records don't truncate recent days!)
        val allHrPoints = mutableListOf<Pair<Long, Int>>() // epochSec -> bpm
        if (granted.contains(HealthPermission.getReadPermission(HeartRateRecord::class))) {
            val oldestWorkoutStart = sessions.minOfOrNull { it.startTime }?.minusSeconds(600L) ?: since
            val hrSince = if (oldestWorkoutStart.isAfter(since)) oldestWorkoutStart else since
            runCatching {
                var hrToken: String? = null
                var hrPages = 0
                do {
                    val resp = client.readRecords(
                        ReadRecordsRequest(
                            recordType = HeartRateRecord::class,
                            timeRangeFilter = TimeRangeFilter.between(hrSince, now),
                            ascendingOrder = false,
                            pageSize = 1000,
                            pageToken = hrToken
                        )
                    )
                    resp.records.forEach { rec ->
                        rec.samples.forEach { s ->
                            val bpm = s.beatsPerMinute.toInt()
                            if (bpm in 35..230) {
                                allHrPoints += s.time.epochSecond to bpm
                            }
                        }
                    }
                    hrToken = resp.pageToken
                    hrPages++
                } while (hrToken != null && hrPages < 6)
            }
        }
        lastWorkoutReadDiagnostic = "Read ${sessions.size} session(s) from Health Connect (${safeLookback}d)"
        ringHrTimed.forEach { (ringTs, bpm) ->
            if (bpm in 35..230) {
                val epoch = JRingProtocol.ringLocalEpochToInstant(ringTs, zone).epochSecond
                if (epoch >= since.epochSecond && epoch <= now.epochSecond) {
                    allHrPoints += epoch to bpm
                }
            }
        }
        // Deduplicate HR points into 60-second buckets so synced ring HR isn't double-counted
        val dedupHr = allHrPoints
            .groupBy { it.first / 60L }
            .map { (minBucket, list) -> (minBucket * 60L) to list.map { it.second }.average().roundToInt() }
            .sortedBy { it.first }

        val rawMapped = sessions
            .sortedByDescending { it.startTime }
            .take(50)
            .map { rec ->
                val startSec = rec.startTime.epochSecond
                val endSec = rec.endTime.epochSecond.coerceAtLeast(startSec + 60L)
                val durMin = ((endSec - startSec) / 60.0).roundToInt().coerceAtLeast(1)

                // Include samples inside workout window (±3m margin for 10m periodic ring HR)
                val windowPairs = dedupHr.filter { it.first in (startSec - 180L)..(endSec + 180L) }
                val windowHr = windowPairs.map { it.second }

                // Auto-extract 1-min HRR drop if dense HR samples exist near the end of the workout
                val tailPairs = dedupHr.filter { it.first in (endSec - 180L)..(endSec + 150L) }
                val peakPair = tailPairs.filter { it.first <= endSec }.maxByOrNull { it.second }
                val cooldownPair = if (peakPair != null) {
                    tailPairs
                        .filter { it.first in (peakPair.first + 45L)..(peakPair.first + 95L) }
                        .minByOrNull { kotlin.math.abs((it.first - peakPair.first) - 60L) }
                } else null
                val autoHrrDrop = if (peakPair != null && cooldownPair != null && peakPair.second >= 90) {
                    (peakPair.second - cooldownPair.second).takeIf { it in 5..95 }
                } else null

                var c1 = 0; var c2 = 0; var c3 = 0; var c4 = 0; var c5 = 0
                windowHr.forEach { bpm ->
                    val pct = bpm.toFloat() / safeMaxHr.toFloat()
                    when {
                        pct >= 0.90f -> c5++
                        pct >= 0.80f -> c4++
                        pct >= 0.70f -> c3++
                        pct >= 0.60f -> c2++
                        else -> c1++
                    }
                }
                val totalHits = (c1 + c2 + c3 + c4 + c5)
                val (z1, z2, z3, z4, z5) = if (totalHits > 0) {
                    val m1 = ((c1.toDouble() / totalHits) * durMin).roundToInt()
                    val m2 = ((c2.toDouble() / totalHits) * durMin).roundToInt()
                    val m3 = ((c3.toDouble() / totalHits) * durMin).roundToInt()
                    val m4 = ((c4.toDouble() / totalHits) * durMin).roundToInt()
                    val m5 = ((c5.toDouble() / totalHits) * durMin).roundToInt()
                    listOf(m1, m2, m3, m4, m5)
                } else {
                    listOf(0, 0, 0, 0, 0)
                }
                val load = ((z1 * 0.8 + z2 * 1.6 + z3 * 3.0 + z4 * 4.8 + z5 * 6.8) / 2.5).roundToInt().coerceIn(0, 250)
                val pkg = rec.metadata.dataOrigin.packageName
                val srcLabel = when {
                    pkg == "com.cmdzero.bandit" -> "Bandit"
                    pkg.contains("fitbit", ignoreCase = true) || pkg.contains("googlehealth", ignoreCase = true) -> "Google Health"
                    pkg.contains("fitness", ignoreCase = true) -> "Google Fit"
                    pkg.contains("shealth", ignoreCase = true) || pkg.contains("samsung", ignoreCase = true) -> "Samsung Health"
                    pkg.contains("strava", ignoreCase = true) -> "Strava"
                    pkg.contains("garmin", ignoreCase = true) -> "Garmin"
                    else -> pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
                }
                val cleanTitle = rec.title?.trim()?.takeIf { it.isNotEmpty() } ?: exerciseTypeLabel(rec.exerciseType)

                ExternalWorkoutSession(
                    id = rec.metadata.id,
                    title = cleanTitle,
                    exerciseType = rec.exerciseType,
                    sourcePackage = pkg,
                    sourceLabel = srcLabel,
                    startTime = rec.startTime,
                    endTime = rec.endTime,
                    durationMinutes = durMin,
                    avgHrBpm = if (windowHr.isNotEmpty()) windowHr.average().roundToInt() else null,
                    maxHrBpm = windowHr.maxOrNull(),
                    hrSampleCount = windowHr.size,
                    zone1Min = z1,
                    zone2Min = z2,
                    zone3Min = z3,
                    zone4Min = z4,
                    zone5Min = z5,
                    cardioLoad = load,
                    hrr1MinDrop = autoHrrDrop
                )
            }

        // Deduplicate mirrored workouts across Google Health / Strava / Bandit / Samsung Health / Fit.
        // Two workouts are treated as the same session if their intervals overlap by >= 50% of the
        // shorter session OR both start times and durations are within 5 minutes.
        val genericTitles = setOf("running", "walking", "cycling", "hiking", "workout", "swimming", "yoga", "hiit", "strength training")
        fun sourcePriority(w: ExternalWorkoutSession): Int = when (w.sourceLabel) {
            "Strava" -> 5
            "Bandit" -> 4
            "Google Health" -> 3
            "Samsung Health" -> 2
            "Google Fit" -> 1
            else -> 0
        }
        fun isBetter(candidate: ExternalWorkoutSession, current: ExternalWorkoutSession): Boolean {
            val candHasHr = candidate.hrSampleCount > 0 || candidate.avgHrBpm != null
            val currHasHr = current.hrSampleCount > 0 || current.avgHrBpm != null
            if (candHasHr != currHasHr) return candHasHr
            val candCustom = candidate.title.lowercase() !in genericTitles && !candidate.title.endsWith("(Bandit)")
            val currCustom = current.title.lowercase() !in genericTitles && !current.title.endsWith("(Bandit)")
            if (candCustom != currCustom) return candCustom
            val pDiff = sourcePriority(candidate) - sourcePriority(current)
            if (pDiff != 0) return pDiff > 0
            return candidate.hrSampleCount > current.hrSampleCount
        }
        fun isSameWorkout(a: ExternalWorkoutSession, b: ExternalWorkoutSession): Boolean {
            val aStart = a.startTime.epochSecond
            val aEnd = a.endTime.epochSecond.coerceAtLeast(aStart + 60L)
            val bStart = b.startTime.epochSecond
            val bEnd = b.endTime.epochSecond.coerceAtLeast(bStart + 60L)
            val overlap = (minOf(aEnd, bEnd) - maxOf(aStart, bStart)).coerceAtLeast(0L)
            val minDur = minOf(aEnd - aStart, bEnd - bStart).coerceAtLeast(60L)
            if (overlap.toDouble() / minDur.toDouble() >= 0.50) return true
            val startDiff = kotlin.math.abs(aStart - bStart)
            val durDiff = kotlin.math.abs((aEnd - aStart) - (bEnd - bStart))
            return startDiff <= 300L && durDiff <= 300L
        }

        val deduped = mutableListOf<ExternalWorkoutSession>()
        for (w in rawMapped) {
            val idx = deduped.indexOfFirst { existing -> isSameWorkout(existing, w) }
            if (idx == -1) {
                deduped += w
            } else if (isBetter(w, deduped[idx])) {
                deduped[idx] = w
            }
        }
        return deduped.sortedByDescending { it.startTime }.take(25)
    }

    private fun exerciseTypeLabel(type: Int): String = when (type) {
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING -> "Running"
        ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> "Walking"
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING -> "Cycling"
        ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> "Hiking"
        ExerciseSessionRecord.EXERCISE_TYPE_SOCCER -> "Futsal / Soccer"
        ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING -> "Strength Training"
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL, ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> "Swimming"
        ExerciseSessionRecord.EXERCISE_TYPE_YOGA -> "Yoga"
        ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING -> "HIIT"
        ExerciseSessionRecord.EXERCISE_TYPE_TENNIS -> "Tennis"
        ExerciseSessionRecord.EXERCISE_TYPE_BASKETBALL -> "Basketball"
        ExerciseSessionRecord.EXERCISE_TYPE_ROWING -> "Rowing"
        else -> "Workout"
    }

    suspend fun syncRingData(
        data: RingLiveData,
        options: HealthSyncOptions
    ): HealthSyncResult {
        val client = clientOrNull()
            ?: return HealthSyncResult(false, 0, "Health Connect not available on this device")

        val granted = runCatching { client.permissionController.getGrantedPermissions() }
            .getOrDefault(emptySet())

        val zone = ZoneId.systemDefault()
        val now = Instant.now()
        val offset = zone.rules.getOffset(now)
        val today = LocalDate.now(zone)
        val startOfDay = today.atStartOfDay(zone).toInstant()
        val parts = mutableListOf<String>()
        val errors = mutableListOf<String>()
        var totalWritten = 0

        val ringDevice = Device(type = Device.TYPE_RING, manufacturer = "Anko", model = "Smart Ring")
        val versionNow = now.epochSecond

        suspend fun writeBatch(label: String, batch: List<Record>, okSummary: String) {
            if (batch.isEmpty()) return
            runCatching {
                client.insertRecords(batch)
            }.onSuccess {
                totalWritten += batch.size
                parts += okSummary
            }.onFailure { err ->
                errors += "$label (${err.message?.take(48) ?: "error"})"
            }
        }

        // 1. Heart Rate: write each deduplicated reading as its own immutable 1-second HeartRateRecord
        // (unique per minute) so Google Health ingests every new reading as a fresh record instead of
        // skipping in-place updates to a mutable 1-hour bucket.
        if (options.syncHeartRate &&
            (data.storedHrTimed.isNotEmpty() || data.storedHrHistory.isNotEmpty() || data.heartRateBpm != null) &&
            granted.contains(HealthPermission.getWritePermission(HeartRateRecord::class))
        ) {
            val rawSamples = mutableListOf<HeartRateRecord.Sample>()
            val earliestAllowed = now.minus(24, ChronoUnit.HOURS)
            if (data.storedHrTimed.isNotEmpty()) {
                data.storedHrTimed.forEach { (ringTs, bpm) ->
                    if (bpm in 35..220) {
                        val t = JRingProtocol.ringLocalEpochToInstant(ringTs, zone)
                        if (!t.isBefore(earliestAllowed) && !t.isAfter(now)) {
                            rawSamples += HeartRateRecord.Sample(time = t, beatsPerMinute = bpm.toLong())
                        }
                    }
                }
            } else if (data.storedHrHistory.isNotEmpty()) {
                val stepSec = options.hrIntervalMinutes.coerceAtLeast(10) * 60L
                val hist = data.storedHrHistory.filter { it in 35..220 }.takeLast(48)
                val baseEnd = now.minusSeconds(5)
                hist.forEachIndexed { idx, bpm ->
                    val stepsBack = (hist.size - 1 - idx).toLong()
                    val t = baseEnd.minusSeconds(stepsBack * stepSec)
                    if (!t.isBefore(earliestAllowed)) {
                        rawSamples += HeartRateRecord.Sample(time = t, beatsPerMinute = bpm.toLong())
                    }
                }
            }
            val latestLive = data.heartRateBpm
            if (latestLive != null && latestLive in 35..220) {
                rawSamples += HeartRateRecord.Sample(time = now.minusSeconds(5), beatsPerMinute = latestLive.toLong())
            }
            val deduped = rawSamples
                .groupBy { it.time.epochSecond / 60L }
                .values
                .map { it.last() }
                .sortedBy { it.time }

            if (deduped.isNotEmpty()) {
                // Best-effort cleanup of legacy 1-hour HR buckets from the last 24h to prevent overlap
                val legacyHourIds = deduped.map { "bandit-hr-h-${it.time.epochSecond / 3600L}" }.distinct()
                runCatching {
                    client.deleteRecords(
                        recordType = HeartRateRecord::class,
                        recordIdsList = emptyList(),
                        clientRecordIdsList = legacyHourIds
                    )
                }

                val hrBatch = deduped.map { sample ->
                    val minBucket = sample.time.epochSecond / 60L
                    val sOffset = zone.rules.getOffset(sample.time)
                    val endT = sample.time.plusSeconds(1)
                    val eOffset = zone.rules.getOffset(endT)
                    HeartRateRecord(
                        startTime = sample.time,
                        startZoneOffset = sOffset,
                        endTime = endT,
                        endZoneOffset = eOffset,
                        samples = listOf(sample),
                        metadata = Metadata.autoRecorded(
                            device = ringDevice,
                            clientRecordId = "bandit-hr-m-$minBucket",
                            clientRecordVersion = versionNow
                        )
                    )
                }
                val latestBpm = deduped.last().beatsPerMinute
                val label = if (deduped.size > 1) "HR (${deduped.size} pts, latest ${latestBpm} bpm)" else "HR (${latestBpm} bpm)"
                writeBatch("HR", hrBatch, label)
            }
        }

        // 2. Resting Heart Rate
        val rhr = data.restingHeartRateBpm
        if (options.syncRestingHeartRate &&
            rhr != null &&
            granted.contains(HealthPermission.getWritePermission(RestingHeartRateRecord::class))
        ) {
            val rhrRec = RestingHeartRateRecord(
                time = now,
                zoneOffset = offset,
                beatsPerMinute = rhr.toLong(),
                metadata = Metadata.autoRecorded(
                    device = ringDevice,
                    clientRecordId = "bandit-rhr-$today",
                    clientRecordVersion = versionNow
                )
            )
            writeBatch("Resting HR", listOf(rhrRec), "Resting HR ($rhr bpm)")
        }

        // 3. SpO2
        if (options.syncSpo2 &&
            data.spo2Percent != null &&
            granted.contains(HealthPermission.getWritePermission(OxygenSaturationRecord::class))
        ) {
            val spo2Rec = OxygenSaturationRecord(
                time = now,
                zoneOffset = offset,
                percentage = Percentage(data.spo2Percent.toDouble()),
                metadata = Metadata.autoRecorded(
                    device = ringDevice,
                    clientRecordId = "bandit-spo2-${now.truncatedTo(ChronoUnit.MINUTES).epochSecond}",
                    clientRecordVersion = versionNow
                )
            )
            writeBatch("SpO2", listOf(spo2Rec), "SpO₂ (${data.spo2Percent}%)")
        }

        // 4. Steps & Distance: prefer discrete immutable 15-minute ring blocks so Google Health ingests
        // every new walking block as a brand-new record rather than ignoring edits to a 00:00..now blob.
        if (options.syncSteps &&
            data.steps > 0 &&
            granted.contains(HealthPermission.getWritePermission(StepsRecord::class))
        ) {
            val todayBlocks = data.stepBlocks
                .filter { b ->
                    b.steps > 0 &&
                        JRingProtocol.ringLocalEpochToInstant(b.ringEpochSec, zone).atZone(zone).toLocalDate() == today
                }
                .sortedBy { it.ringEpochSec }

            val canWriteDist = granted.contains(HealthPermission.getWritePermission(DistanceRecord::class))
            val strideMeters = if (options.calibratedStrideMeters in 0.45f..1.45f) {
                options.calibratedStrideMeters.toDouble()
            } else if (data.steps > 0 && data.distanceMeters > 0) {
                (data.distanceMeters.toDouble() / data.steps.toDouble()).coerceIn(0.45, 1.45)
            } else {
                0.72
            }

            val stepBatch = mutableListOf<Record>()
            if (todayBlocks.isNotEmpty()) {
                // Remove legacy full-day record for today so discrete 15m blocks don't double-count
                runCatching {
                    client.deleteRecords(
                        recordType = StepsRecord::class,
                        recordIdsList = emptyList(),
                        clientRecordIdsList = listOf("bandit-steps-$today")
                    )
                }
                if (canWriteDist) {
                    runCatching {
                        client.deleteRecords(
                            recordType = DistanceRecord::class,
                            recordIdsList = emptyList(),
                            clientRecordIdsList = listOf("bandit-dist-$today")
                        )
                    }
                }
                var sumBlockSteps = 0
                var lastBlockEnd = startOfDay
                todayBlocks.forEach { b ->
                    val bStart = JRingProtocol.ringLocalEpochToInstant(b.ringEpochSec, zone)
                    val bEnd = bStart.plusSeconds(15 * 60L).let { if (it.isAfter(now)) now else it }
                    if (bEnd.isAfter(bStart)) {
                        val sOff = zone.rules.getOffset(bStart)
                        val eOff = zone.rules.getOffset(bEnd)
                        stepBatch += StepsRecord(
                            startTime = bStart,
                            startZoneOffset = sOff,
                            endTime = bEnd,
                            endZoneOffset = eOff,
                            count = b.steps.toLong(),
                            metadata = Metadata.autoRecorded(
                                device = ringDevice,
                                clientRecordId = "bandit-steps-15m-${bStart.epochSecond}",
                                clientRecordVersion = versionNow
                            )
                        )
                        if (canWriteDist) {
                            stepBatch += DistanceRecord(
                                startTime = bStart,
                                startZoneOffset = sOff,
                                endTime = bEnd,
                                endZoneOffset = eOff,
                                distance = Length.meters(b.steps * strideMeters),
                                metadata = Metadata.autoRecorded(
                                    device = ringDevice,
                                    clientRecordId = "bandit-dist-15m-${bStart.epochSecond}",
                                    clientRecordVersion = versionNow
                                )
                            )
                        }
                        sumBlockSteps += b.steps
                        if (bEnd.isAfter(lastBlockEnd)) lastBlockEnd = bEnd
                    }
                }
                val remSteps = (data.steps - sumBlockSteps).coerceAtLeast(0)
                if (remSteps > 0 && now.isAfter(lastBlockEnd.plusSeconds(5))) {
                    val sOff = zone.rules.getOffset(lastBlockEnd)
                    stepBatch += StepsRecord(
                        startTime = lastBlockEnd,
                        startZoneOffset = sOff,
                        endTime = now,
                        endZoneOffset = offset,
                        count = remSteps.toLong(),
                        metadata = Metadata.autoRecorded(
                            device = ringDevice,
                            clientRecordId = "bandit-steps-tail-$today",
                            clientRecordVersion = versionNow
                        )
                    )
                    if (canWriteDist) {
                        stepBatch += DistanceRecord(
                            startTime = lastBlockEnd,
                            startZoneOffset = sOff,
                            endTime = now,
                            endZoneOffset = offset,
                            distance = Length.meters(remSteps * strideMeters),
                            metadata = Metadata.autoRecorded(
                                device = ringDevice,
                                clientRecordId = "bandit-dist-tail-$today",
                                clientRecordVersion = versionNow
                            )
                        )
                    }
                }
            } else if (now.isAfter(startOfDay.plusSeconds(5))) {
                stepBatch += StepsRecord(
                    startTime = startOfDay,
                    startZoneOffset = offset,
                    endTime = now,
                    endZoneOffset = offset,
                    count = data.steps.toLong(),
                    metadata = Metadata.autoRecorded(device = ringDevice, clientRecordId = "bandit-steps-$today", clientRecordVersion = versionNow)
                )
                val syncedDistMeters = (data.steps * strideMeters).roundToInt()
                if (syncedDistMeters > 0 && canWriteDist) {
                    stepBatch += DistanceRecord(
                        startTime = startOfDay,
                        startZoneOffset = offset,
                        endTime = now,
                        endZoneOffset = offset,
                        distance = Length.meters(syncedDistMeters.toDouble()),
                        metadata = Metadata.autoRecorded(device = ringDevice, clientRecordId = "bandit-dist-$today", clientRecordVersion = versionNow)
                    )
                }
            }
            writeBatch("Steps", stepBatch, "Steps (${data.steps})")
        }

        // 5. Active Calories
        val effectiveActiveCals = CalorieCalculator.estimateDailyActiveCalories(
            ringCalories = data.calories,
            steps = data.steps,
            storedHrTimed = data.storedHrTimed,
            age = options.profileAge,
            weightKg = options.profileWeightKg,
            heightCm = options.profileHeightCm,
            sex = options.profileSex
        )
        if (options.syncCalories &&
            effectiveActiveCals > 0 &&
            now.isAfter(startOfDay.plusSeconds(5)) &&
            granted.contains(HealthPermission.getWritePermission(ActiveCaloriesBurnedRecord::class))
        ) {
            val calRec = ActiveCaloriesBurnedRecord(
                startTime = startOfDay,
                startZoneOffset = offset,
                endTime = now,
                endZoneOffset = offset,
                energy = Energy.kilocalories(effectiveActiveCals.toDouble()),
                metadata = Metadata.autoRecorded(device = ringDevice, clientRecordId = "bandit-kcal-$today", clientRecordVersion = versionNow)
            )
            writeBatch("Calories", listOf(calRec), "Active kcal ($effectiveActiveCals)")
        }

        // 6. Sleep (fused HR + 1m step motion + 0x11 ring hints via BanditSleepEngine)
        if (options.syncSleep &&
            (data.sleepBlocks.isNotEmpty() || data.storedHrTimed.size >= 4) &&
            granted.contains(HealthPermission.getWritePermission(SleepSessionRecord::class))
        ) {
            val resolvedSleep = BanditSleepEngine.resolveOvernightSleep(
                ringSleepBlocks = data.sleepBlocks,
                stepBlocks = data.stepBlocks,
                storedHrTimed = data.storedHrTimed,
                targetDate = today,
                zone = zone,
                confirmedWindow = options.confirmedSleepWindow
            ).ifEmpty {
                SleepRemEstimator.enrichWithEstimatedRem(data.sleepBlocks, data.storedHrTimed)
            }
            val sleepRecords = buildSleepSessions(resolvedSleep, zone)
            if (sleepRecords.isNotEmpty()) {
                writeBatch(
                    "Sleep",
                    sleepRecords,
                    "Sleep (${sleepRecords.size} night${if (sleepRecords.size > 1) "s" else ""}, ${BanditSleepEngine.asleepMinutes(resolvedSleep)}m)"
                )
            }
        }

        // 7. Optional metrics (VO2 Max, Est. BP, Body Profile, BMR)
        val optionalBatch = mutableListOf<Record>()
        val optionalLabels = mutableListOf<String>()

        if (options.syncVo2Max &&
            rhr != null && rhr in 38..105 &&
            granted.contains(HealthPermission.getWritePermission(Vo2MaxRecord::class))
        ) {
            val estVo2 = ((15.3 * (options.maxHrBpm.coerceIn(130, 220).toDouble() / rhr.toDouble())) * 10.0).roundToInt() / 10.0
            if (estVo2 in 15.0..90.0) {
                optionalBatch += Vo2MaxRecord(
                    time = now,
                    zoneOffset = offset,
                    vo2MillilitersPerMinuteKilogram = estVo2,
                    measurementMethod = Vo2MaxRecord.MEASUREMENT_METHOD_HEART_RATE_RATIO,
                    metadata = Metadata.autoRecorded(
                        device = ringDevice,
                        clientRecordId = "bandit-vo2max-$today",
                        clientRecordVersion = versionNow
                    )
                )
                optionalLabels += "VO₂ Max ($estVo2)"
            }
        }

        val sysBp = options.lastBpSystolic
        val diaBp = options.lastBpDiastolic
        if (options.syncBloodPressure &&
            sysBp != null && diaBp != null &&
            sysBp in 70..220 && diaBp in 40..140 &&
            granted.contains(HealthPermission.getWritePermission(BloodPressureRecord::class))
        ) {
            optionalBatch += BloodPressureRecord(
                time = now,
                zoneOffset = offset,
                systolic = Pressure.millimetersOfMercury(sysBp.toDouble()),
                diastolic = Pressure.millimetersOfMercury(diaBp.toDouble()),
                bodyPosition = BloodPressureRecord.BODY_POSITION_SITTING_DOWN,
                measurementLocation = BloodPressureRecord.MEASUREMENT_LOCATION_LEFT_WRIST,
                metadata = Metadata.autoRecorded(
                    device = ringDevice,
                    clientRecordId = "bandit-bp-$today",
                    clientRecordVersion = versionNow
                )
            )
            optionalLabels += "Est. BP ($sysBp/$diaBp)"
        }

        if (options.syncBodyProfile) {
            if (options.profileWeightKg in 35..220 &&
                granted.contains(HealthPermission.getWritePermission(WeightRecord::class))
            ) {
                optionalBatch += WeightRecord(
                    time = now,
                    zoneOffset = offset,
                    weight = Mass.kilograms(options.profileWeightKg.toDouble()),
                    metadata = Metadata.manualEntry(clientRecordId = "bandit-weight-$today", clientRecordVersion = versionNow)
                )
                optionalLabels += "Weight (${options.profileWeightKg} kg)"
            }
            if (options.profileHeightCm in 120..230 &&
                granted.contains(HealthPermission.getWritePermission(HeightRecord::class))
            ) {
                optionalBatch += HeightRecord(
                    time = now,
                    zoneOffset = offset,
                    height = Length.meters(options.profileHeightCm / 100.0),
                    metadata = Metadata.manualEntry(clientRecordId = "bandit-height-$today", clientRecordVersion = versionNow)
                )
                optionalLabels += "Height (${options.profileHeightCm} cm)"
            }
        }

        if (options.syncBmr &&
            granted.contains(HealthPermission.getWritePermission(BasalMetabolicRateRecord::class))
        ) {
            val bmr = CalorieCalculator.bmrPerDay(
                options.profileAge,
                options.profileWeightKg,
                options.profileHeightCm,
                options.profileSex
            )
            if (bmr in 800..4500) {
                optionalBatch += BasalMetabolicRateRecord(
                    time = now,
                    zoneOffset = offset,
                    basalMetabolicRate = Power.kilocaloriesPerDay(bmr.toDouble()),
                    metadata = Metadata.manualEntry(clientRecordId = "bandit-bmr-$today", clientRecordVersion = versionNow)
                )
                optionalLabels += "BMR ($bmr kcal/d)"
            }
        }

        if (optionalBatch.isNotEmpty()) {
            writeBatch("Optional", optionalBatch, optionalLabels.joinToString(", "))
        }

        if (totalWritten == 0 && errors.isEmpty()) {
            return HealthSyncResult(true, 0, "No new ring records ready to push")
        }

        val summary = buildString {
            if (parts.isNotEmpty()) append(parts.joinToString(", "))
            if (errors.isNotEmpty()) {
                if (isNotEmpty()) append(" · ")
                append("Failed: ${errors.joinToString("; ")}")
            }
        }
        return HealthSyncResult(
            success = totalWritten > 0 || errors.isEmpty(),
            recordsWritten = totalWritten,
            summary = summary
        )
    }


    /**
     * Calibrates the ring's steps-to-distance stride length (meters/step) using GPS DistanceRecord
     * sessions imported via Health Connect (e.g. Google Fit or Strava synced to Google Fit).
     * Pairs each external foot-based workout's GPS distance with ring 15m step blocks in the same
     * window (falling back to Health Connect StepsRecord when ring blocks don't cover older dates).
     */
    suspend fun calibrateStrideFromWorkouts(
        ringStepBlocks: List<DecodedPacket.StepBlock>,
        lookbackDays: Long = 90
    ): StrideCalibrationResult {
        val client = clientOrNull()
            ?: return StrideCalibrationResult(false, summary = "Health Connect not available")
        val granted = runCatching { client.permissionController.getGrantedPermissions() }
            .getOrDefault(emptySet())
        val hasExercise = granted.contains(HealthPermission.getReadPermission(ExerciseSessionRecord::class))
        val hasDist = granted.contains(HealthPermission.getReadPermission(DistanceRecord::class))
        if (!hasExercise || !hasDist) {
            return StrideCalibrationResult(false, summary = "Grant Health Connect Distance & Exercise read access first")
        }

        val now = Instant.now()
        val since = now.minus(lookbackDays, ChronoUnit.DAYS)
        val zone = ZoneId.systemDefault()

        val footTypes = setOf(
            ExerciseSessionRecord.EXERCISE_TYPE_RUNNING,
            ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL,
            ExerciseSessionRecord.EXERCISE_TYPE_WALKING,
            ExerciseSessionRecord.EXERCISE_TYPE_HIKING,
            ExerciseSessionRecord.EXERCISE_TYPE_SOCCER,
            ExerciseSessionRecord.EXERCISE_TYPE_BASKETBALL,
            ExerciseSessionRecord.EXERCISE_TYPE_TENNIS
        )

        val sessions = runCatching {
            client.readRecords(
                ReadRecordsRequest(
                    recordType = ExerciseSessionRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(since, now)
                )
            ).records
        }.getOrDefault(emptyList()).filter { rec ->
            rec.metadata.dataOrigin.packageName != "com.cmdzero.bandit" &&
                rec.exerciseType in footTypes &&
                rec.endTime.isAfter(rec.startTime.plusSeconds(120))
        }

        if (sessions.isEmpty()) {
            return StrideCalibrationResult(false, summary = "No external GPS runs/walks found in last ${lookbackDays}d")
        }

        val distRecords = runCatching {
            client.readRecords(
                ReadRecordsRequest(
                    recordType = DistanceRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(since, now)
                )
            ).records
        }.getOrDefault(emptyList()).filter { it.metadata.dataOrigin.packageName != "com.cmdzero.bandit" }

        val hcStepRecords = if (granted.contains(HealthPermission.getReadPermission(StepsRecord::class))) {
            runCatching {
                client.readRecords(
                    ReadRecordsRequest(
                        recordType = StepsRecord::class,
                        timeRangeFilter = TimeRangeFilter.between(since, now)
                    )
                ).records
            }.getOrDefault(emptyList())
        } else emptyList()

        // Precompute ring 15m step blocks as (startSec, endSec, steps)
        val ringIntervals = ringStepBlocks.map { b ->
            val st = JRingProtocol.ringLocalEpochToInstant(b.ringEpochSec, zone).epochSecond
            Triple(st, st + 900L, b.steps)
        }

        var weightedMeters = 0.0
        var totalMatchedSteps = 0.0
        var validSessions = 0
        var ringMatchedSessions = 0

        for (sess in sessions) {
            val sStart = sess.startTime.epochSecond
            val sEnd = sess.endTime.epochSecond
            val gpsMeters = distRecords
                .filter { r -> r.endTime.epochSecond > sStart && r.startTime.epochSecond < sEnd }
                .sumOf { r ->
                    val rStart = r.startTime.epochSecond
                    val rEnd = r.endTime.epochSecond.coerceAtLeast(rStart + 1L)
                    val overlap = (minOf(rEnd, sEnd) - maxOf(rStart, sStart)).coerceAtLeast(0L)
                    val frac = overlap.toDouble() / (rEnd - rStart).toDouble()
                    r.distance.inMeters * frac
                }
            if (gpsMeters < 400.0) continue

            // Prefer Bandit ring's own 15m step blocks overlapping the workout for direct ring-to-GPS calibration
            val ringSteps = ringIntervals.sumOf { (bStart, bEnd, stp) ->
                val overlap = (minOf(bEnd, sEnd) - maxOf(bStart, sStart)).coerceAtLeast(0L)
                if (overlap > 0L) (stp * (overlap.toDouble() / 900.0)) else 0.0
            }

            val usedRing = ringSteps >= 300.0
            val matchedSteps = if (usedRing) {
                ringSteps
            } else {
                hcStepRecords
                    .filter { r -> r.endTime.epochSecond > sStart && r.startTime.epochSecond < sEnd }
                    .sumOf { r ->
                        val rStart = r.startTime.epochSecond
                        val rEnd = r.endTime.epochSecond.coerceAtLeast(rStart + 1L)
                        val overlap = (minOf(rEnd, sEnd) - maxOf(rStart, sStart)).coerceAtLeast(0L)
                        val frac = overlap.toDouble() / (rEnd - rStart).toDouble()
                        r.count.toDouble() * frac
                    }
            }

            if (matchedSteps < 300.0) continue
            val impliedStride = gpsMeters / matchedSteps
            if (impliedStride in 0.45..1.45) {
                weightedMeters += gpsMeters
                totalMatchedSteps += matchedSteps
                validSessions++
                if (usedRing) ringMatchedSessions++
            }
        }

        if (validSessions == 0 || totalMatchedSteps <= 0.0) {
            return StrideCalibrationResult(false, summary = "No GPS runs with matching step data found yet")
        }

        val calStride = (weightedMeters / totalMatchedSteps).toFloat().coerceIn(0.45f, 1.45f)
        val totalKm = weightedMeters / 1000.0
        val srcNote = if (ringMatchedSessions > 0) "ring+GPS" else "Health/Strava GPS"
        val summary = String.format(
            "%.2f m/step · %d %s workout%s (%.1f km)",
            calStride,
            validSessions,
            srcNote,
            if (validSessions == 1) "" else "s",
            totalKm
        )
        return StrideCalibrationResult(
            success = true,
            strideMeters = calStride,
            sampleCount = validSessions,
            totalGpsKm = totalKm,
            summary = summary
        )
    }

    suspend fun writeWorkoutSession(
        sportTitle: String,
        exerciseType: Int,
        startTime: Instant,
        endTime: Instant,
        deltaSteps: Int,
        deltaDistanceMeters: Int,
        deltaCalories: Int,
        hrSamples: List<Pair<Instant, Int>>
    ): HealthSyncResult {
        val client = clientOrNull()
            ?: return HealthSyncResult(false, 0, "Health Connect not available")
        val granted = runCatching { client.permissionController.getGrantedPermissions() }
            .getOrDefault(emptySet())
        if (!granted.contains(HealthPermission.getWritePermission(ExerciseSessionRecord::class))) {
            return HealthSyncResult(false, 0, "Grant Exercise permission in Google Sync first")
        }

        val zone = ZoneId.systemDefault()
        val startOffset = zone.rules.getOffset(startTime)
        val endOffset = zone.rules.getOffset(endTime)
        val safeEnd = if (endTime.isAfter(startTime.plusSeconds(5))) endTime else startTime.plusSeconds(10)
        val sessionId = "bandit-workout-${startTime.epochSecond}"

        val records = mutableListOf<Record>(
            ExerciseSessionRecord(
                startTime = startTime,
                startZoneOffset = startOffset,
                endTime = safeEnd,
                endZoneOffset = endOffset,
                exerciseType = exerciseType,
                title = "$sportTitle (Bandit)",
                metadata = Metadata.activelyRecorded(device = Device(type = Device.TYPE_RING, manufacturer = "Anko", model = "Smart Ring"), clientRecordId = sessionId)
            )
        )

        if (deltaDistanceMeters > 0 && granted.contains(HealthPermission.getWritePermission(DistanceRecord::class))) {
            records += DistanceRecord(
                startTime = startTime,
                startZoneOffset = startOffset,
                endTime = safeEnd,
                endZoneOffset = endOffset,
                distance = Length.meters(deltaDistanceMeters.toDouble()),
                metadata = Metadata.activelyRecorded(device = Device(type = Device.TYPE_RING, manufacturer = "Anko", model = "Smart Ring"), clientRecordId = "$sessionId-dist")
            )
        }

        if (deltaCalories > 0 && granted.contains(HealthPermission.getWritePermission(ActiveCaloriesBurnedRecord::class))) {
            records += ActiveCaloriesBurnedRecord(
                startTime = startTime,
                startZoneOffset = startOffset,
                endTime = safeEnd,
                endZoneOffset = endOffset,
                energy = Energy.kilocalories(deltaCalories.toDouble()),
                metadata = Metadata.activelyRecorded(device = Device(type = Device.TYPE_RING, manufacturer = "Anko", model = "Smart Ring"), clientRecordId = "$sessionId-kcal")
            )
        }

        if (hrSamples.isNotEmpty() && granted.contains(HealthPermission.getWritePermission(HeartRateRecord::class))) {
            records += HeartRateRecord(
                startTime = startTime,
                startZoneOffset = startOffset,
                endTime = safeEnd,
                endZoneOffset = endOffset,
                samples = hrSamples.map { (t, bpm) -> HeartRateRecord.Sample(time = t, beatsPerMinute = bpm.toLong()) },
                metadata = Metadata.activelyRecorded(device = Device(type = Device.TYPE_RING, manufacturer = "Anko", model = "Smart Ring"), clientRecordId = "$sessionId-hr")
            )
        }

        val durationMin = ((safeEnd.epochSecond - startTime.epochSecond).coerceAtLeast(60L)) / 60.0
        val avgCadenceSpm = if (deltaSteps > 0) (deltaSteps / durationMin).coerceIn(30.0, 240.0) else 0.0
        if (avgCadenceSpm > 0.0 && granted.contains(HealthPermission.getWritePermission(StepsCadenceRecord::class))) {
            val midTime = startTime.plusSeconds(((safeEnd.epochSecond - startTime.epochSecond) / 2L).coerceAtLeast(1L))
            records += StepsCadenceRecord(
                startTime = startTime,
                startZoneOffset = startOffset,
                endTime = safeEnd,
                endZoneOffset = endOffset,
                samples = listOf(StepsCadenceRecord.Sample(time = midTime, rate = avgCadenceSpm)),
                metadata = Metadata.activelyRecorded(device = Device(type = Device.TYPE_RING, manufacturer = "Anko", model = "Smart Ring"), clientRecordId = "$sessionId-cadence")
            )
        }

        return runCatching {
            client.insertRecords(records)
            val summaryParts = mutableListOf(sportTitle)
            if (deltaSteps > 0) summaryParts += "$deltaSteps steps (${avgCadenceSpm.toInt()} spm)"
            if (deltaDistanceMeters > 0) summaryParts += String.format("%.2f km", deltaDistanceMeters / 1000f)
            if (deltaCalories > 0) summaryParts += "$deltaCalories kcal"
            HealthSyncResult(
                success = true,
                recordsWritten = records.size,
                summary = summaryParts.joinToString(" · ")
            )
        }.getOrElse { err ->
            HealthSyncResult(false, 0, err.message ?: "Workout sync failed")
        }
    }

    private fun buildSleepSessions(
        blocks: List<DecodedPacket.SleepBlock>,
        zone: ZoneId
    ): List<SleepSessionRecord> {
        val sorted = blocks.sortedBy { it.ringEpochSec }
        if (sorted.isEmpty()) return emptyList()

        // Split into separate nights only on gaps > 4 hours so early wakeup + back-to-sleep stays one session
        val groups = mutableListOf<MutableList<DecodedPacket.SleepBlock>>()
        for (block in sorted) {
            val prev = groups.lastOrNull()?.lastOrNull()
            if (prev == null || (block.ringEpochSec - prev.ringEpochSec) > 14_400L) {
                groups += mutableListOf(block)
            } else {
                groups.last() += block
            }
        }

        return groups.mapNotNull { nightBlocks ->
            val stages = mutableListOf<SleepSessionRecord.Stage>()
            var prevBlockEnd: Instant? = null
            for (block in nightBlocks) {
                val blockStart = JRingProtocol.ringLocalEpochToInstant(block.ringEpochSec, zone)
                val prevEnd = prevBlockEnd
                if (prevEnd != null && blockStart.isAfter(prevEnd)) {
                    stages += SleepSessionRecord.Stage(
                        startTime = prevEnd,
                        endTime = blockStart,
                        stage = SleepSessionRecord.STAGE_TYPE_AWAKE
                    )
                }
                var idx = 0
                while (idx < block.samples.size) {
                    val sampleType = block.samples[idx]
                    var endIdx = idx + 1
                    while (endIdx < block.samples.size && block.samples[endIdx] == sampleType) {
                        endIdx++
                    }
                    val stageStart = blockStart.plusSeconds(idx * 60L)
                    val stageEnd = blockStart.plusSeconds(endIdx * 60L)
                    val hcStage = when (sampleType) {
                        SleepStageSample.DEEP -> SleepSessionRecord.STAGE_TYPE_DEEP
                        SleepStageSample.LIGHT -> SleepSessionRecord.STAGE_TYPE_LIGHT
                        SleepStageSample.REM -> SleepSessionRecord.STAGE_TYPE_REM
                        SleepStageSample.AWAKE -> SleepSessionRecord.STAGE_TYPE_AWAKE
                    }
                    stages += SleepSessionRecord.Stage(
                        startTime = stageStart,
                        endTime = stageEnd,
                        stage = hcStage
                    )
                    idx = endIdx
                }
                prevBlockEnd = blockStart.plusSeconds(block.samples.size * 60L)
            }
            if (stages.isEmpty()) return@mapNotNull null

            val sessionStart = stages.first().startTime
            val sessionEnd = stages.last().endTime
            val startOffset = zone.rules.getOffset(sessionStart)
            val endOffset = zone.rules.getOffset(sessionEnd)
            val sessionDay = sessionEnd.atZone(zone).toLocalDate()

            SleepSessionRecord(
                startTime = sessionStart,
                startZoneOffset = startOffset,
                endTime = sessionEnd,
                endZoneOffset = endOffset,
                title = "Anko Ring Sleep",
                stages = stages,
                metadata = Metadata.autoRecorded(
                    device = Device(type = Device.TYPE_RING, manufacturer = "Anko", model = "Smart Ring"),
                    clientRecordId = "bandit-sleep-$sessionDay-${sessionStart.epochSecond}",
                    clientRecordVersion = sessionEnd.epochSecond
                )
            )
        }
    }
}
