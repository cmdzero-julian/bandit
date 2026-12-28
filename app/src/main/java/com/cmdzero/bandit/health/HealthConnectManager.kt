package com.cmdzero.bandit.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SleepSessionRecord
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
    val syncSpo2: Boolean = true,
    val syncSleep: Boolean = true,
    val syncSteps: Boolean = true,
    val syncCalories: Boolean = false
)

data class HealthSyncResult(
    val success: Boolean,
    val recordsWritten: Int,
    val summary: String
)

class HealthConnectManager(private val context: Context) {

    val requiredPermissions: Set<String> = setOf(
        HealthPermission.getWritePermission(HeartRateRecord::class),
        HealthPermission.getWritePermission(OxygenSaturationRecord::class),
        HealthPermission.getWritePermission(SleepSessionRecord::class),
        HealthPermission.getWritePermission(StepsRecord::class),
        HealthPermission.getWritePermission(DistanceRecord::class),
        HealthPermission.getWritePermission(ActiveCaloriesBurnedRecord::class)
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
            data.heartRateBpm != null &&
            granted.contains(HealthPermission.getWritePermission(HeartRateRecord::class))
        ) {
            val sampleTime = now.minusSeconds(5)
            records += HeartRateRecord(
                startTime = sampleTime,
                startZoneOffset = offset,
                endTime = now,
                endZoneOffset = offset,
                samples = listOf(HeartRateRecord.Sample(time = sampleTime, beatsPerMinute = data.heartRateBpm.toLong())),
                metadata = Metadata.autoRecorded(device = Device(type = Device.TYPE_RING), 
                    clientRecordId = "bandit-hr-${now.truncatedTo(ChronoUnit.MINUTES).epochSecond}"
                )
            )
            parts += "HR (${data.heartRateBpm} bpm)"
        }

        if (options.syncSpo2 &&
            data.spo2Percent != null &&
            granted.contains(HealthPermission.getWritePermission(OxygenSaturationRecord::class))
        ) {
            records += OxygenSaturationRecord(
                time = now,
                zoneOffset = offset,
                percentage = Percentage(data.spo2Percent.toDouble()),
                metadata = Metadata.autoRecorded(device = Device(type = Device.TYPE_RING), 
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
                metadata = Metadata.autoRecorded(device = Device(type = Device.TYPE_RING), clientRecordId = "bandit-steps-$today")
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
                    metadata = Metadata.autoRecorded(device = Device(type = Device.TYPE_RING), clientRecordId = "bandit-dist-$today")
                )
            }
        }

        if (options.syncCalories &&
            data.calories > 0 &&
            granted.contains(HealthPermission.getWritePermission(ActiveCaloriesBurnedRecord::class))
        ) {
            records += ActiveCaloriesBurnedRecord(
                startTime = startOfDay,
                startZoneOffset = offset,
                endTime = now,
                endZoneOffset = offset,
                energy = Energy.kilocalories(data.calories.toDouble()),
                metadata = Metadata.autoRecorded(device = Device(type = Device.TYPE_RING), clientRecordId = "bandit-kcal-$today")
            )
            parts += "Calories (${data.calories})"
        }

        if (options.syncSleep &&
            data.sleepBlocks.isNotEmpty() &&
            granted.contains(HealthPermission.getWritePermission(SleepSessionRecord::class))
        ) {
            val sleepRecord = buildSleepSession(data.sleepBlocks, zone)
            if (sleepRecord != null) {
                records += sleepRecord
                parts += "Sleep (${data.sleepBlocks.size * 15}m)"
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

    private fun buildSleepSession(
        blocks: List<DecodedPacket.SleepBlock>,
        zone: ZoneId
    ): SleepSessionRecord? {
        val sorted = blocks.sortedBy { it.ringEpochSec }
        if (sorted.isEmpty()) return null

        val stages = mutableListOf<SleepSessionRecord.Stage>()
        for (block in sorted) {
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
        if (stages.isEmpty()) return null

        val sessionStart = stages.first().startTime
        val sessionEnd = stages.last().endTime
        val startOffset = zone.rules.getOffset(sessionStart)
        val endOffset = zone.rules.getOffset(sessionEnd)
        val sessionDay = sessionEnd.atZone(zone).toLocalDate()

        return SleepSessionRecord(
            startTime = sessionStart,
            startZoneOffset = startOffset,
            endTime = sessionEnd,
            endZoneOffset = endOffset,
            title = "Anko Ring Sleep",
            stages = stages,
            metadata = Metadata.autoRecorded(device = Device(type = Device.TYPE_RING), clientRecordId = "bandit-sleep-$sessionDay")
        )
    }
}
