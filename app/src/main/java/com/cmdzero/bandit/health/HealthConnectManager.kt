package com.cmdzero.bandit.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsCadenceRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Length
import androidx.health.connect.client.units.Percentage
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
    val hrIntervalMinutes: Int = 10,
    val profileAge: Int = 30,
    val profileWeightKg: Int = 75,
    val profileHeightCm: Int = 175,
    val profileSex: String = "M"
)

data class HealthSyncResult(
    val success: Boolean,
    val recordsWritten: Int,
    val summary: String
)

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
        HealthPermission.getWritePermission(StepsCadenceRecord::class)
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
        val records = mutableListOf<Record>()
        val parts = mutableListOf<String>()

        if (options.syncHeartRate &&
            (data.storedHrHistory.isNotEmpty() || data.heartRateBpm != null) &&
            granted.contains(HealthPermission.getWritePermission(HeartRateRecord::class))
        ) {
            val hrSamples = mutableListOf<HeartRateRecord.Sample>()
            val earliestAllowed = now.minus(24, ChronoUnit.HOURS)
            if (data.storedHrTimed.isNotEmpty()) {
                data.storedHrTimed.forEach { (ringTs, bpm) ->
                    if (bpm in 35..220) {
                        val t = JRingProtocol.ringLocalEpochToInstant(ringTs, zone)
                        if (!t.isBefore(earliestAllowed) && !t.isAfter(now)) {
                            hrSamples += HeartRateRecord.Sample(time = t, beatsPerMinute = bpm.toLong())
                        }
                    }
                }
            } else {
                val stepSec = options.hrIntervalMinutes.coerceAtLeast(10) * 60L
                val hist = data.storedHrHistory.filter { it in 35..220 }.takeLast(48)
                val baseEnd = now.minusSeconds(5)
                hist.forEachIndexed { idx, bpm ->
                    val stepsBack = (hist.size - 1 - idx).toLong()
                    val t = baseEnd.minusSeconds(stepsBack * stepSec)
                    if (!t.isBefore(earliestAllowed)) {
                        hrSamples += HeartRateRecord.Sample(time = t, beatsPerMinute = bpm.toLong())
                    }
                }
            }
            val latestLive = data.heartRateBpm
            if (latestLive != null && latestLive in 35..220) {
                val lastSample = hrSamples.lastOrNull()
                if (lastSample == null || lastSample.beatsPerMinute != latestLive.toLong() ||
                    lastSample.time.isBefore(now.minusSeconds(60))
                ) {
                    hrSamples += HeartRateRecord.Sample(time = now.minusSeconds(5), beatsPerMinute = latestLive.toLong())
                }
            }
            if (hrSamples.isNotEmpty()) {
                hrSamples.sortBy { it.time }
                val firstTime = hrSamples.first().time
                val lastTime = hrSamples.last().time
                val recordEnd = if (now.isAfter(lastTime)) now else lastTime.plusSeconds(1)
                val recId = if (hrSamples.size > 1) {
                    "bandit-hr-batch-$today-${firstTime.truncatedTo(ChronoUnit.MINUTES).epochSecond}"
                } else {
                    "bandit-hr-${now.truncatedTo(ChronoUnit.MINUTES).epochSecond}"
                }
                records += HeartRateRecord(
                    startTime = firstTime,
                    startZoneOffset = offset,
                    endTime = recordEnd,
                    endZoneOffset = offset,
                    samples = hrSamples,
                    metadata = Metadata(device = Device(type = Device.TYPE_RING), clientRecordId = recId)
                )
                val latestBpm = hrSamples.last().beatsPerMinute
                parts += if (hrSamples.size > 1) {
                    "HR (${hrSamples.size} pts, latest ${latestBpm} bpm)"
                } else {
                    "HR (${latestBpm} bpm)"
                }
            }
        }

        val rhr = data.restingHeartRateBpm
        if (options.syncRestingHeartRate &&
            rhr != null &&
            granted.contains(HealthPermission.getWritePermission(RestingHeartRateRecord::class))
        ) {
            records += RestingHeartRateRecord(
                time = now,
                zoneOffset = offset,
                beatsPerMinute = rhr.toLong(),
                metadata = Metadata(
                    device = Device(type = Device.TYPE_RING),
                    clientRecordId = "bandit-rhr-$today"
                )
            )
            parts += "Resting HR ($rhr bpm)"
        }

        if (options.syncSpo2 &&
            data.spo2Percent != null &&
            granted.contains(HealthPermission.getWritePermission(OxygenSaturationRecord::class))
        ) {
            records += OxygenSaturationRecord(
                time = now,
                zoneOffset = offset,
                percentage = Percentage(data.spo2Percent.toDouble()),
                metadata = Metadata(device = Device(type = Device.TYPE_RING), 
                    clientRecordId = "bandit-spo2-${now.truncatedTo(ChronoUnit.MINUTES).epochSecond}"
                )
            )
            parts += "SpO₂ (${data.spo2Percent}%)"
        }

        if (options.syncSteps &&
            data.steps > 0 &&
            granted.contains(HealthPermission.getWritePermission(StepsRecord::class))
        ) {
            records += StepsRecord(
                startTime = startOfDay,
                startZoneOffset = offset,
                endTime = now,
                endZoneOffset = offset,
                count = data.steps.toLong(),
                metadata = Metadata(device = Device(type = Device.TYPE_RING), clientRecordId = "bandit-steps-$today")
            )
            parts += "Steps (${data.steps})"

            if (data.distanceMeters > 0 &&
                granted.contains(HealthPermission.getWritePermission(DistanceRecord::class))
            ) {
                records += DistanceRecord(
                    startTime = startOfDay,
                    startZoneOffset = offset,
                    endTime = now,
                    endZoneOffset = offset,
                    distance = Length.meters(data.distanceMeters.toDouble()),
                    metadata = Metadata(device = Device(type = Device.TYPE_RING), clientRecordId = "bandit-dist-$today")
                )
            }
        }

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
            granted.contains(HealthPermission.getWritePermission(ActiveCaloriesBurnedRecord::class))
        ) {
            records += ActiveCaloriesBurnedRecord(
                startTime = startOfDay,
                startZoneOffset = offset,
                endTime = now,
                endZoneOffset = offset,
                energy = Energy.kilocalories(effectiveActiveCals.toDouble()),
                metadata = Metadata(device = Device(type = Device.TYPE_RING), clientRecordId = "bandit-kcal-$today")
            )
            parts += "Active kcal ($effectiveActiveCals)"
        }

        if (options.syncSleep &&
            data.sleepBlocks.isNotEmpty() &&
            granted.contains(HealthPermission.getWritePermission(SleepSessionRecord::class))
        ) {
            val sleepRecords = buildSleepSessions(SleepRemEstimator.enrichWithEstimatedRem(data.sleepBlocks, data.storedHrTimed), zone)
            if (sleepRecords.isNotEmpty()) {
                records += sleepRecords
                parts += "Sleep (${sleepRecords.size} night${if (sleepRecords.size > 1) "s" else ""}, ${data.sleepBlocks.size * 15}m)"
            }
        }

        if (records.isEmpty()) {
            return HealthSyncResult(true, 0, "No new ring records ready to push")
        }

        return runCatching {
            client.insertRecords(records)
            HealthSyncResult(
                success = true,
                recordsWritten = records.size,
                summary = parts.joinToString(", ")
            )
        }.getOrElse { err ->
            HealthSyncResult(false, 0, err.message ?: "Health Connect write failed")
        }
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
                metadata = Metadata(device = Device(type = Device.TYPE_RING), clientRecordId = sessionId)
            )
        )

        if (deltaDistanceMeters > 0 && granted.contains(HealthPermission.getWritePermission(DistanceRecord::class))) {
            records += DistanceRecord(
                startTime = startTime,
                startZoneOffset = startOffset,
                endTime = safeEnd,
                endZoneOffset = endOffset,
                distance = Length.meters(deltaDistanceMeters.toDouble()),
                metadata = Metadata(device = Device(type = Device.TYPE_RING), clientRecordId = "$sessionId-dist")
            )
        }

        if (deltaCalories > 0 && granted.contains(HealthPermission.getWritePermission(ActiveCaloriesBurnedRecord::class))) {
            records += ActiveCaloriesBurnedRecord(
                startTime = startTime,
                startZoneOffset = startOffset,
                endTime = safeEnd,
                endZoneOffset = endOffset,
                energy = Energy.kilocalories(deltaCalories.toDouble()),
                metadata = Metadata(device = Device(type = Device.TYPE_RING), clientRecordId = "$sessionId-kcal")
            )
        }

        if (hrSamples.isNotEmpty() && granted.contains(HealthPermission.getWritePermission(HeartRateRecord::class))) {
            records += HeartRateRecord(
                startTime = startTime,
                startZoneOffset = startOffset,
                endTime = safeEnd,
                endZoneOffset = endOffset,
                samples = hrSamples.map { (t, bpm) -> HeartRateRecord.Sample(time = t, beatsPerMinute = bpm.toLong()) },
                metadata = Metadata(device = Device(type = Device.TYPE_RING), clientRecordId = "$sessionId-hr")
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
                metadata = Metadata(device = Device(type = Device.TYPE_RING), clientRecordId = "$sessionId-cadence")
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

        // Split into separate nights whenever there is a gap > 2 hours between consecutive 15-min blocks
        val groups = mutableListOf<MutableList<DecodedPacket.SleepBlock>>()
        for (block in sorted) {
            val prev = groups.lastOrNull()?.lastOrNull()
            if (prev == null || (block.ringEpochSec - prev.ringEpochSec) > 7200L) {
                groups += mutableListOf(block)
            } else {
                groups.last() += block
            }
        }

        return groups.mapNotNull { nightBlocks ->
            val stages = mutableListOf<SleepSessionRecord.Stage>()
            for (block in nightBlocks) {
                val blockStart = JRingProtocol.ringLocalEpochToInstant(block.ringEpochSec, zone)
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
                metadata = Metadata(
                    device = Device(type = Device.TYPE_RING),
                    clientRecordId = "bandit-sleep-$sessionDay-${sessionStart.epochSecond}"
                )
            )
        }
    }
}
