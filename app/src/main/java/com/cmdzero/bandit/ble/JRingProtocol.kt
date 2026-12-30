package com.cmdzero.bandit.ble

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID

/**
 * 20-byte BLE GATT protocol encoder & decoder for JRing-compatible smart rings
 * (including Kmart Anko Smart Ring).
 */
object JRingProtocol {
    val SERVICE_UUID: UUID = UUID.fromString("000056ff-0000-1000-8000-00805f9b34fb")
    val WRITE_CHAR_UUID: UUID = UUID.fromString("000033f3-0000-1000-8000-00805f9b34fb")
    val NOTIFY_CHAR_UUID: UUID = UUID.fromString("000033f4-0000-1000-8000-00805f9b34fb")
    val BATTERY_SERVICE_UUID: UUID = UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb")
    val BATTERY_LEVEL_CHAR_UUID: UUID = UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb")
    val ADV_SERVICE_UUID: UUID = UUID.fromString("0000fef5-0000-1000-8000-00805f9b34fb")
    val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    const val MANUFACTURER_ID = 0x594A

    fun emptyPacket(cmd: Int): ByteArray = ByteArray(20).apply { this[0] = cmd.toByte() }

    /**
     * 0x01: Sync ring wall-clock to local-like Unix seconds.
     * Confirmed from live Anko/JRing packet captures: the ring stores and rolls over daily steps
     * and overnight sleep windows using bytes 1-4 directly as local wall-clock epoch seconds.
     */
    fun timeSyncPacket(now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): ByteArray {
        val pkt = emptyPacket(0x01)
        val offsetSec = zone.rules.getOffset(now).totalSeconds
        val localEpochSec = (now.epochSecond + offsetSec).toInt()
        ByteBuffer.wrap(pkt, 1, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(localEpochSec)
        pkt[5] = 0
        return pkt
    }

    /** 0x21: Set locale ("en-US") */
    fun localePacket(locale: String = "en-US"): ByteArray {
        val pkt = emptyPacket(0x21)
        val bytes = locale.toByteArray(Charsets.US_ASCII)
        bytes.copyInto(pkt, destinationOffset = 1, endIndex = minOf(bytes.size, 19))
        return pkt
    }

    /** 0x0c: Query ring status / embedded address */
    fun statusPacket(): ByteArray = emptyPacket(0x0c)

    /** 0x02: Query current daily activity (triggers 0x03 and 0x13 notifications) */
    fun activityQueryPacket(): ByteArray = emptyPacket(0x02).apply {
        this[1] = 0x99.toByte()
        this[2] = 0xb8.toByte()
        this[3] = 0x5a.toByte()
    }

    /** 0x1a: Set daily step goal (u32 LE) */
    fun stepGoalPacket(goal: Int): ByteArray = emptyPacket(0x1a).apply {
        ByteBuffer.wrap(this, 1, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(goal)
    }

    /** 0x14 b4: Start live heart rate measurement */
    fun liveHrStartPacket(): ByteArray = emptyPacket(0x14).apply { this[1] = 0xb4.toByte() }

    /** 0x15: Stop live heart rate measurement */
    fun liveHrStopPacket(): ByteArray = emptyPacket(0x15)

    /** 0x23 01 / 0x23 00: Start or stop on-demand SpO2 measurement */
    fun spo2Packet(start: Boolean): ByteArray = emptyPacket(0x23).apply {
        this[1] = if (start) 0x01 else 0x00
    }

    /**
     * 0x10: Query sleep timeline / history (triggers 0x10 step blocks & 0x11 sleep blocks).
     * Passing dayOffset = 1 requests yesterday's ring buffer so pre-midnight sleep (e.g. 22:00–23:59)
     * is pulled and bridged into today's overnight sleep session.
     */
    fun sleepHistoryQueryPacket(dayOffset: Int = 0): ByteArray = emptyPacket(0x10).apply {
        this[1] = dayOffset.coerceIn(0, 7).toByte()
    }

    /**
     * Groups 15-minute 0x11 sleep blocks into continuous overnight sessions (splitting on >2h gaps)
     * and returns the overnight session belonging to [targetDate] — including pre-midnight blocks
     * from the evening before (18:00–23:59) bridged cleanly into [targetDate].
     * Prevents multi-night stacking while keeping full pre-midnight + post-midnight sleep intact.
     */
    fun overnightSleepBlocksForDate(
        blocks: List<DecodedPacket.SleepBlock>,
        targetDate: LocalDate = LocalDate.now(),
        zone: ZoneId = ZoneId.systemDefault()
    ): List<DecodedPacket.SleepBlock> {
        if (blocks.isEmpty()) return emptyList()
        val sorted = blocks.distinctBy { it.ringEpochSec }.sortedBy { it.ringEpochSec }
        val sessions = mutableListOf<MutableList<DecodedPacket.SleepBlock>>()
        // Allow up to a 4-hour gap between sleep blocks so waking up early and going back to sleep
        // stays part of the same overnight sleep instead of cutting off at the first wakeup.
        for (block in sorted) {
            val prev = sessions.lastOrNull()?.lastOrNull()
            if (prev == null || (block.ringEpochSec - prev.ringEpochSec) > 14_400L) {
                sessions += mutableListOf(block)
            } else {
                sessions.last() += block
            }
        }
        // Collect all overnight / morning sleep sessions belonging to targetDate (excluding late-afternoon naps >= 14:00)
        val matchingToday = sessions.filter { sess ->
            val endInst = ringLocalEpochToInstant(sess.last().ringEpochSec + 900L, zone)
            val endZdt = endInst.atZone(zone)
            val endDate = endZdt.toLocalDate()
            val startInst = ringLocalEpochToInstant(sess.first().ringEpochSec, zone)
            val startZdt = startInst.atZone(zone)
            val isOvernightOrMorning = endDate == targetDate && (startZdt.toLocalDate() == targetDate.minusDays(1) || startZdt.hour < 14)
            val isPreMidnightTonight = startZdt.toLocalDate() == targetDate.minusDays(1) &&
                startZdt.hour >= 18 && endDate == targetDate.minusDays(1) && targetDate == LocalDate.now(zone)
            isOvernightOrMorning || isPreMidnightTonight
        }
        if (matchingToday.isNotEmpty()) {
            // Merge all overnight/morning chunks (e.g. early wakeup + back to sleep) in chronological order
            return matchingToday.flatten().distinctBy { it.ringEpochSec }.sortedBy { it.ringEpochSec }
        }
        // Fallback: if only an afternoon nap exists on targetDate, return the longest one
        val anyEndingToday = sessions.filter { sess ->
            ringLocalEpochToInstant(sess.last().ringEpochSec + 900L, zone).atZone(zone).toLocalDate() == targetDate
        }
        return anyEndingToday.maxByOrNull { it.size } ?: emptyList()
    }

    /** 0x16: Query stored periodic HR history */
    fun hrHistoryQueryPacket(): ByteArray = emptyPacket(0x16)

    /** 0x07 01 / 00: Enable or disable wave-to-shutter selfie mode */
    fun selfieModePacket(enabled: Boolean): ByteArray = emptyPacket(0x07).apply {
        this[1] = if (enabled) 0x01 else 0x00
    }

    /** 0x04: Find My Ring blink LED */
    fun findRingPacket(duration: Int = 0x0a): ByteArray = emptyPacket(0x04).apply {
        this[1] = duration.toByte()
    }

    /**
     * 0x19: Automatic Heart Rate schedule
     * bytes 1-2: start HH MM (00 00)
     * bytes 3-4: end HH MM (17 3b = 23:59)
     * byte 5: enable (00 off, 01 on)
     * byte 6: cadence minutes (e.g. 10, 15, 30, 60)
     * byte 7: mode (0x02)
     */
    fun autoHrSchedulePacket(
        enabled: Boolean,
        intervalMinutes: Int,
        startHour: Int = 0,
        startMin: Int = 0,
        endHour: Int = 23,
        endMin: Int = 59
    ): ByteArray = emptyPacket(0x19).apply {
        this[1] = startHour.toByte()
        this[2] = startMin.toByte()
        this[3] = endHour.toByte()
        this[4] = endMin.toByte()
        this[5] = if (enabled && intervalMinutes > 0) 0x01 else 0x00
        this[6] = intervalMinutes.coerceIn(10, 60).toByte()
        this[7] = 0x02
    }

    fun toHex(bytes: ByteArray): String =
        bytes.joinToString(" ") { "%02X".format(it) }

    fun decode(bytes: ByteArray): DecodedPacket {
        if (bytes.isEmpty()) return DecodedPacket.Unknown("Empty packet")
        val cmd = bytes[0].toInt() and 0xFF
        val buf = if (bytes.size >= 17) ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN) else null

        return when (cmd) {
            0x0b -> {
                val pct = (bytes.getOrNull(1)?.toInt() ?: 0) and 0xFF
                if (pct in 1..100) DecodedPacket.Battery(pct)
                else DecodedPacket.Unknown("0x0b status (${toHex(bytes.take(4).toByteArray())})")
            }
            0x03 -> {
                if (buf == null) return DecodedPacket.Unknown("Short 0x03 packet")
                val ringTs = buf.getInt(1).toLong() and 0xFFFFFFFFL
                val steps = buf.getInt(5)
                val distMeters = buf.getInt(9)
                val calories = buf.getInt(13)
                DecodedPacket.Activity(ringTs, steps, distMeters, calories)
            }
            0x14 -> {
                if (bytes.size >= 6 && (bytes[1].toInt() and 0xFF) == 0xb4 && bytes[5].toInt() == 0) {
                    DecodedPacket.Ack("Live HR started")
                } else {
                    val bpm = (bytes.getOrNull(5)?.toInt() ?: 0) and 0xFF
                    if (bpm in 30..230) DecodedPacket.LiveHeartRate(bpm)
                    else DecodedPacket.Unknown("0x14 status (${toHex(bytes.take(6).toByteArray())})")
                }
            }
            0x27 -> DecodedPacket.LiveHrComplete
            0x24 -> {
                val spo2 = (bytes.getOrNull(4)?.toInt() ?: 0) and 0xFF
                if (spo2 in 70..100) DecodedPacket.Spo2Result(spo2)
                else DecodedPacket.Spo2Progress
            }
            0x28 -> DecodedPacket.Spo2Complete
            0x11 -> {
                if (bytes.size < 20 || buf == null) return DecodedPacket.Unknown("Short 0x11 sleep packet")
                val ringTs = buf.getInt(1).toLong() and 0xFFFFFFFFL
                val samples = (5 until 20).map { idx ->
                    when (bytes[idx].toInt() and 0xFF) {
                        0x63 -> SleepStageSample.DEEP
                        0x28 -> SleepStageSample.LIGHT
                        else -> SleepStageSample.AWAKE
                    }
                }
                DecodedPacket.SleepBlock(ringTs, samples)
            }
            0x10 -> {
                if (bytes.size >= 20 && buf != null) {
                    val ringTs = buf.getInt(1).toLong() and 0xFFFFFFFFL
                    val minuteSteps = (5 until 20).map { bytes[it].toInt() and 0xFF }
                    val stepSum = minuteSteps.sum()
                    if (ringTs > 1_577_836_800L && stepSum in 0..3000) {
                        DecodedPacket.StepBlock(ringTs, stepSum, minuteSteps)
                    } else {
                        DecodedPacket.Ack("Activity history 0x10 ($stepSum steps)")
                    }
                } else {
                    DecodedPacket.Ack("Activity history 0x10")
                }
            }
            0x16 -> {
                val sub = (bytes.getOrNull(1)?.toInt() ?: 0) and 0xFF
                if (sub == 0xa0 && bytes.size >= 20 && buf != null) {
                    val ringTs = buf.getInt(2).toLong() and 0xFFFFFFFFL
                    val bpms = (8 until 20)
                        .map { bytes[it].toInt() and 0xFF }
                        .filter { it in 35..220 }
                        .sorted()
                    if (bpms.isNotEmpty()) {
                        val medianBpm = bpms[bpms.size / 2]
                        DecodedPacket.HrHistoryChunk(listOf(medianBpm), ringTs)
                    } else {
                        DecodedPacket.Ack("Empty 0x16 A0 chunk")
                    }
                } else {
                    DecodedPacket.Ack("HR history frame 0x16 0x%02X".format(sub))
                }
            }
            0x06 -> {
                val sub = (bytes.getOrNull(1)?.toInt() ?: 0) and 0xFF
                if (sub == 0x02) DecodedPacket.SelfieTrigger
                else DecodedPacket.Unknown("0x06 event ($sub)")
            }
            0x01 -> DecodedPacket.Ack("Time synced")
            0x04 -> DecodedPacket.Ack("Find My Ring blink ACK")
            0x07 -> DecodedPacket.Ack("Selfie mode ACK")
            0x15 -> DecodedPacket.Ack("Live HR stopped")
            0x19 -> DecodedPacket.Ack("Auto HR interval updated")
            0x1a -> DecodedPacket.Ack("Step goal updated")
            0x21 -> DecodedPacket.Ack("Locale ACK")
            0x23 -> DecodedPacket.Ack("SpO2 command ACK")
            0x0c -> DecodedPacket.Ack("Status ACK")
            else -> DecodedPacket.Unknown("Opcode 0x%02X".format(cmd))
        }
    }

    /**
     * JRing encodes sleep and step-block timestamps as local-like Unix seconds.
     * Convert ring local epoch seconds into an Android Instant in the user's local timezone.
     */
    fun ringLocalEpochToInstant(ringEpochSec: Long, zone: ZoneId = ZoneId.systemDefault()): Instant {
        val localDt = LocalDateTime.ofEpochSecond(ringEpochSec, 0, ZoneOffset.UTC)
        return localDt.atZone(zone).toInstant()
    }
}

enum class SleepStageSample { DEEP, LIGHT, REM, AWAKE }

sealed interface DecodedPacket {
    data class Battery(val percent: Int) : DecodedPacket
    data class Activity(
        val ringEpochSec: Long,
        val steps: Int,
        val distanceMeters: Int,
        val calories: Int
    ) : DecodedPacket
    data class LiveHeartRate(val bpm: Int) : DecodedPacket
    data class HrHistoryChunk(val bpmSamples: List<Int>, val ringEpochSec: Long = 0L) : DecodedPacket
    data object LiveHrComplete : DecodedPacket
    data object Spo2Progress : DecodedPacket
    data class Spo2Result(val percent: Int) : DecodedPacket
    data object Spo2Complete : DecodedPacket
    data class SleepBlock(val ringEpochSec: Long, val samples: List<SleepStageSample>) : DecodedPacket
    data class StepBlock(val ringEpochSec: Long, val steps: Int, val minuteSteps: List<Int> = emptyList()) : DecodedPacket
    data object SelfieTrigger : DecodedPacket
    data class Ack(val note: String) : DecodedPacket
    data class Unknown(val note: String) : DecodedPacket
}
