package com.cmdzero.bandit.health

import com.cmdzero.bandit.ble.DecodedPacket
import com.cmdzero.bandit.ble.JRingProtocol
import com.cmdzero.bandit.ble.SleepStageSample
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Signal-fused sleep tracker built on Bandit's side to replace unreliable ring firmware (0x11)
 * sleep cutoffs. Fuses:
 *  1. 10-minute periodic Heart Rate (storedHrTimed) — detects overnight HR dip, sympathetic
 *     wake-up HR surges (even while lying still in bed), and Deep/REM/Light transitions.
 *  2. 1-minute / 15-minute Step Blocks (stepBlocks) — detects getting out of bed, restless
 *     movement, and minute-level micro-awakenings.
 *  3. Ring 0x11 sleep blocks — used as accelerometer corroboration for both DEEP and AWAKE
 *     episodes (never allowed to cut off sleep early after a wake-up/back-to-sleep event).
 *  4. Optional user-confirmed [inBed .. outOfBed] window — locks exact bounds and fills every
 *     15-min slot inside with Deep / Light / REM / Awake stages.
 *
 * Outputs standard 15-minute DecodedPacket.SleepBlock lists (including explicit AWAKE blocks
 * for awake stretches) so Sleep Timeline, Stage Log, WASO/Efficiency, Widgets, and Health
 * Connect / Google Health sync all stay 100% consistent.
 */
object BanditSleepEngine {

    private const val SLOT_SEC = 900L // 15 minutes

    /** Total actual asleep minutes (Deep + REM + Light), excluding AWAKE minutes. */
    fun asleepMinutes(blocks: List<DecodedPacket.SleepBlock>): Int =
        blocks.sumOf { b -> b.samples.count { it != SleepStageSample.AWAKE } }

    /** Total AWAKE minutes recorded inside the sleep window blocks. */
    fun awakeMinutes(blocks: List<DecodedPacket.SleepBlock>): Int =
        blocks.sumOf { b -> b.samples.count { it == SleepStageSample.AWAKE } }

    fun estimatedWindowBounds(
        blocks: List<DecodedPacket.SleepBlock>,
        zone: ZoneId = ZoneId.systemDefault()
    ): Pair<Long, Long>? {
        if (blocks.isEmpty()) return null
        val sorted = blocks.sortedBy { it.ringEpochSec }
        val startSec = JRingProtocol.ringLocalEpochToInstant(sorted.first().ringEpochSec, zone).epochSecond
        val endSec = JRingProtocol.ringLocalEpochToInstant(sorted.last().ringEpochSec, zone).epochSecond + SLOT_SEC
        return startSec to endSec
    }

    fun resolveOvernightSleep(
        ringSleepBlocks: List<DecodedPacket.SleepBlock>,
        stepBlocks: List<DecodedPacket.StepBlock>,
        storedHrTimed: List<Pair<Long, Int>>,
        targetDate: LocalDate = LocalDate.now(),
        zone: ZoneId = ZoneId.systemDefault(),
        confirmedWindow: Pair<Long, Long>? = null
    ): List<DecodedPacket.SleepBlock> {
        val hrPoints = storedHrTimed
            .filter { it.first > 0L && it.second in 35..200 }
            .map { (ringTs, bpm) -> JRingProtocol.ringLocalEpochToInstant(ringTs, zone).epochSecond to bpm }
            .sortedBy { it.first }

        // Index 15-min step blocks by real UTC epoch aligned to 15m slot
        val stepBySlot = mutableMapOf<Long, DecodedPacket.StepBlock>()
        stepBlocks.forEach { b ->
            val realSec = JRingProtocol.ringLocalEpochToInstant(b.ringEpochSec, zone).epochSecond
            val slotKey = (realSec / SLOT_SEC) * SLOT_SEC
            val prev = stepBySlot[slotKey]
            if (prev == null || b.steps > prev.steps) {
                stepBySlot[slotKey] = b
            }
        }

        // Index ring 0x11 blocks by real UTC 15m slot as secondary corroboration
        val ringHintBySlot = mutableMapOf<Long, DecodedPacket.SleepBlock>()
        ringSleepBlocks.forEach { b ->
            val realSec = JRingProtocol.ringLocalEpochToInstant(b.ringEpochSec, zone).epochSecond
            val slotKey = (realSec / SLOT_SEC) * SLOT_SEC
            ringHintBySlot[slotKey] = b
        }

        // Personal daytime awake HR baseline (from 10:00..20:00 outside overnight)
        val daytimeHr = hrPoints
            .filter { (ts, _) ->
                val h = Instant.ofEpochSecond(ts).atZone(zone).hour
                h in 10..20
            }
            .map { it.second }
            .sorted()
        val daytimeMedian = if (daytimeHr.size >= 4) daytimeHr[daytimeHr.size / 2].toDouble() else null

        data class SlotFeature(
            val slotSec: Long,
            val ringLocalSec: Long,
            val hrAvg: Double?,
            val hrMax: Double?,
            val hrDelta: Double,
            val steps: Int,
            val minuteSteps: List<Int>,
            val ringHint: DecodedPacket.SleepBlock?,
            val worn: Boolean
        )

        fun buildSlots(firstSlot: Long, lastSlot: Long, hrPool: List<Pair<Long, Int>>): List<SlotFeature> {
            val out = mutableListOf<SlotFeature>()
            var prevSlotHr: Double? = null
            var s = firstSlot
            while (s <= lastSlot) {
                val mid = s + SLOT_SEC / 2L
                // Tight local HR readings overlapping this 15m slot (±5m margin)
                val exactHr = hrPool.filter { it.first in (s - 300L)..(s + SLOT_SEC + 300L) }
                val localHr = if (exactHr.isNotEmpty()) exactHr else hrPool.filter { it.first in (s - 600L)..(s + SLOT_SEC + 600L) }
                val nearestHr = if (localHr.isNotEmpty()) {
                    localHr.map { it.second }.average()
                } else {
                    hrPool.minByOrNull { abs(it.first - mid) }
                        ?.takeIf { abs(it.first - mid) <= 1500L }
                        ?.second?.toDouble()
                }
                val localMax = if (exactHr.isNotEmpty()) {
                    exactHr.maxOf { it.second }.toDouble()
                } else {
                    nearestHr
                }
                val stepBlock = stepBySlot[s]
                val steps = stepBlock?.steps ?: 0
                val mins = stepBlock?.minuteSteps ?: emptyList()
                val hint = ringHintBySlot[s]
                val worn = nearestHr != null
                val delta = if (nearestHr != null && prevSlotHr != null) abs(nearestHr - prevSlotHr!!) else 0.0
                if (nearestHr != null) prevSlotHr = nearestHr

                val offsetSec = zone.rules.getOffset(Instant.ofEpochSecond(s)).totalSeconds.toLong()
                out += SlotFeature(
                    slotSec = s,
                    ringLocalSec = s + offsetSec,
                    hrAvg = nearestHr,
                    hrMax = localMax,
                    hrDelta = delta,
                    steps = steps,
                    minuteSteps = mins,
                    ringHint = hint,
                    worn = worn
                )
                s += SLOT_SEC
            }
            return out
        }

        // Guided mode: User confirmed [inBed .. outOfBed] — lock those exact bounds and classify
        // every 15-min slot into AWAKE / DEEP / REM / LIGHT using HR arousal, steps, and 0x11 hints.
        if (confirmedWindow != null && confirmedWindow.second > confirmedWindow.first + SLOT_SEC) {
            val firstSlot = (confirmedWindow.first / SLOT_SEC) * SLOT_SEC
            val lastSlot = (((confirmedWindow.second - 1L) / SLOT_SEC) * SLOT_SEC).coerceAtLeast(firstSlot)
            val windowHr = hrPoints.filter { it.first in (firstSlot - 1800L)..(lastSlot + SLOT_SEC + 1800L) }
            val slots = buildSlots(firstSlot, lastSlot, windowHr)
            if (slots.isEmpty()) return emptyList()

            val quietHrs = slots
                .filter { it.steps <= 3 && it.hrAvg != null }
                .mapNotNull { it.hrAvg }
                .sorted()
                .ifEmpty { windowHr.map { it.second.toDouble() }.sorted() }

            val p25Hr = if (quietHrs.isNotEmpty()) {
                quietHrs[((quietHrs.size - 1) * 0.25).toInt().coerceIn(0, quietHrs.lastIndex)]
            } else 58.0
            val medianNightHr = if (quietHrs.isNotEmpty()) {
                quietHrs[quietHrs.size / 2]
            } else 62.0

            // Awake HR ceiling: sensitive enough to catch lying awake in bed / phone checking
            val awakeHrCeiling = if (daytimeMedian != null && daytimeMedian > p25Hr + 6.0) {
                minOf(daytimeMedian - 3.0, p25Hr + 9.0).coerceAtLeast(medianNightHr + 4.5)
            } else {
                (p25Hr + 9.0).coerceAtLeast(medianNightHr + 5.0)
            }

            val deepThreshold = p25Hr + 2.5
            val remFloor = p25Hr + 3.5
            val totalSpanSlots = slots.size.coerceAtLeast(1)
            val maxRemSlots = ((totalSpanSlots * 0.26).roundToInt()).coerceAtLeast(1)
            var remAssigned = 0

            val outBlocks = mutableListOf<DecodedPacket.SleepBlock>()
            slots.forEachIndexed { idx, f ->
                val relPos = idx.toFloat() / totalSpanSlots.toFloat()
                val minutesFromStart = idx * 15
                val hr = f.hrAvg ?: medianNightHr
                val hrPeak = f.hrMax ?: hr
                val activeMinutes = f.minuteSteps.count { it >= 2 }
                val ringAwakeCount = f.ringHint?.samples?.count { it == SleepStageSample.AWAKE } ?: 0
                val ringDeepCount = f.ringHint?.samples?.count { it == SleepStageSample.DEEP } ?: 0

                val isAwakeSlot =
                    // 1. Getting up / walking around or multiple active minutes in this 15m slot
                    f.steps >= 6 || activeMinutes >= 2 ||
                    // 2. Restless movement combined with an HR bump
                    (f.steps >= 2 && f.hrAvg != null && (hr >= medianNightHr + 3.0 || f.hrDelta >= 4.0)) ||
                    // 3. Lying awake in bed (sympathetic HR elevation or sharp arousal spike even with 0 steps)
                    (f.hrAvg != null && (
                        hr >= awakeHrCeiling ||
                            (f.hrDelta >= 6.0 && hr >= medianNightHr + 4.0) ||
                            (hrPeak >= awakeHrCeiling + 2.0 && hr >= medianNightHr + 3.5)
                    )) ||
                    // 4. Ring 0x11 accelerometer flagged majority of this slot AWAKE (and HR isn't deep-sleep low)
                    (ringAwakeCount >= 7 && (f.hrAvg == null || hr >= p25Hr + 2.5))

                if (isAwakeSlot) {
                    outBlocks += DecodedPacket.SleepBlock(f.ringLocalSec, List(15) { SleepStageSample.AWAKE })
                    return@forEachIndexed
                }

                val dominantStage = when {
                    f.steps <= 1 && (
                        (f.hrAvg != null && hr <= deepThreshold && f.hrDelta <= 3.5) ||
                            (ringDeepCount >= 8 && hr <= medianNightHr + 1.5 && relPos <= 0.72f) ||
                            (f.hrAvg == null && relPos in 0.12f..0.48f && (idx % 3 == 1))
                    ) -> SleepStageSample.DEEP
                    f.steps <= 1 && minutesFromStart >= 60 && remAssigned < maxRemSlots && (
                        (f.hrAvg != null && hr >= remFloor && f.hrDelta >= 2.2) ||
                            (relPos >= 0.42f && ((minutesFromStart % 90) in 60..89) && (f.hrAvg == null || hr >= p25Hr + 1.5))
                    ) -> {
                        remAssigned++
                        SleepStageSample.REM
                    }
                    else -> SleepStageSample.LIGHT
                }

                val samples = (0 until 15).map { m ->
                    val mSteps = f.minuteSteps.getOrNull(m) ?: 0
                    val ringSaysAwakeMin = f.ringHint?.samples?.getOrNull(m) == SleepStageSample.AWAKE &&
                        (f.hrAvg == null || hr >= p25Hr + 3.0)
                    if (mSteps >= 2 || ringSaysAwakeMin) SleepStageSample.AWAKE else dominantStage
                }
                outBlocks += DecodedPacket.SleepBlock(f.ringLocalSec, samples)
            }
            return outBlocks.sortedBy { it.ringEpochSec }
        }

        // Auto-detect mode: overnight search window 20:30 on (targetDate - 1) through 14:00 on targetDate (capped at now)
        val winStart = targetDate.minusDays(1).atTime(20, 30).atZone(zone).toEpochSecond()
        val nowSec = Instant.now().epochSecond
        val winEnd = minOf(targetDate.atTime(14, 0).atZone(zone).toEpochSecond(), nowSec)

        val overnightHr = hrPoints.filter { it.first in (winStart - 1800L)..(winEnd + 1800L) }

        // If Auto HR was off / not enough HR signal overnight, gracefully fall back to ring 0x11 blocks
        if (overnightHr.size < 4 || winEnd <= winStart + SLOT_SEC * 2) {
            return JRingProtocol.overnightSleepBlocksForDate(ringSleepBlocks, targetDate, zone)
        }

        // Build 15-minute candidate grid across [winStart, winEnd)
        val firstSlot = (winStart / SLOT_SEC) * SLOT_SEC
        val lastSlot = ((winEnd - SLOT_SEC) / SLOT_SEC) * SLOT_SEC
        if (lastSlot < firstSlot) {
            return JRingProtocol.overnightSleepBlocksForDate(ringSleepBlocks, targetDate, zone)
        }

        val slots = buildSlots(firstSlot, lastSlot, overnightHr)

        // Estimate overnight quiet/nadir HR from still, worn slots between 21:00 and 10:30
        val quietHrs = slots
            .filter { f ->
                val h = Instant.ofEpochSecond(f.slotSec).atZone(zone).hour
                f.worn && f.steps <= 3 && f.hrAvg != null && (h >= 21 || h <= 10)
            }
            .mapNotNull { it.hrAvg }
            .sorted()

        if (quietHrs.size < 3) {
            return JRingProtocol.overnightSleepBlocksForDate(ringSleepBlocks, targetDate, zone)
        }

        val p25Hr = quietHrs[((quietHrs.size - 1) * 0.25).toInt().coerceIn(0, quietHrs.lastIndex)]
        val medianNightHr = quietHrs[quietHrs.size / 2]

        // Sleep HR ceiling: must drop meaningfully below daytime awake median and stay near overnight quiet band
        val sleepHrCeiling = if (daytimeMedian != null && daytimeMedian > p25Hr + 6.0) {
            minOf(daytimeMedian - 5.0, p25Hr + 8.5).coerceAtLeast(medianNightHr + 2.5)
        } else {
            (p25Hr + 8.5).coerceAtLeast(medianNightHr + 3.0)
        }

        // Classify each 15-minute slot as asleep candidate vs awake.
        // Before midnight (20:30–23:59), require stricter zero-movement + deeper HR dip (or ring 0x11 confirmation)
        // so sitting still watching TV or scrolling never pulls bedtime hours too early.
        val isAsleepSlot = BooleanArray(slots.size) { idx ->
            val f = slots[idx]
            if (!f.worn) return@BooleanArray false
            val hr = f.hrAvg ?: return@BooleanArray false
            val localHour = Instant.ofEpochSecond(f.slotSec).atZone(zone).hour
            val isEvening = localHour in 20..23
            val ringSaysAsleep = f.ringHint != null &&
                f.ringHint.samples.count { it != SleepStageSample.AWAKE } >= 8
            if (isEvening) {
                (f.steps == 0 && hr <= p25Hr + 4.5) || (ringSaysAsleep && f.steps <= 4 && hr <= sleepHrCeiling)
            } else {
                val veryStill = f.steps <= 3
                val calmHr = hr <= sleepHrCeiling
                (veryStill && calmHr) || (ringSaysAsleep && f.steps <= 6 && hr <= sleepHrCeiling + 3.0)
            }
        }

        // Group contiguous asleep slots into episodes (require >= 45m before midnight, >= 30m after midnight)
        val episodes = mutableListOf<IntRange>()
        var i = 0
        while (i < slots.size) {
            if (!isAsleepSlot[i]) {
                i++
                continue
            }
            var j = i
            while (j < slots.size && isAsleepSlot[j]) j++
            val startHour = Instant.ofEpochSecond(slots[i].slotSec).atZone(zone).hour
            val minSlots = if (startHour in 20..23) 3 else 2
            if ((j - i) >= minSlots) {
                episodes += i until j
            }
            i = j
        }

        if (episodes.isEmpty()) {
            return JRingProtocol.overnightSleepBlocksForDate(ringSleepBlocks, targetDate, zone)
        }

        // Asymmetric gap merging:
        // - Evening/bedtime side (gap starts before 04:00): only bridge tiny <= 30m gaps (2 slots) so
        //   evening couch-sitting never merges into your actual bedtime hours later.
        // - Morning side (gap starts 04:00–12:59): bridge up to 3.5h (14 slots) so waking up early and
        //   going back to sleep stays stitched into one continuous night.
        val mergedRanges = mutableListOf<IntRange>()
        for (ep in episodes) {
            val prev = mergedRanges.lastOrNull()
            if (prev == null) {
                mergedRanges += ep
            } else {
                val gapSlots = ep.first - prev.last - 1
                val gapStartHour = Instant.ofEpochSecond(slots[prev.last].slotSec).atZone(zone).hour
                val isMorningGap = gapStartHour in 4..12
                val maxAllowedGap = if (isMorningGap) 14 else 2
                if (gapSlots <= maxAllowedGap) {
                    mergedRanges[mergedRanges.lastIndex] = prev.first..ep.last
                } else {
                    mergedRanges += ep
                }
            }
        }

        // Pick the main overnight range (longest total asleep slots)
        val mainRange = mergedRanges.maxByOrNull { r -> (r.first..r.last).count { isAsleepSlot[it] } }
            ?: return JRingProtocol.overnightSleepBlocksForDate(ringSleepBlocks, targetDate, zone)

        val asleepCount = (mainRange.first..mainRange.last).count { isAsleepSlot[it] }
        if (asleepCount < 3) { // less than 45m total sleep -> fallback
            return JRingProtocol.overnightSleepBlocksForDate(ringSleepBlocks, targetDate, zone)
        }

        // Classify sleep stages (DEEP / LIGHT / REM / AWAKE) for every 15-min slot in mainRange
        val totalSpanSlots = (mainRange.last - mainRange.first + 1).coerceAtLeast(1)
        val deepThreshold = p25Hr + 2.5
        val remFloor = p25Hr + 3.5
        val maxRemSlots = ((asleepCount * 0.28).roundToInt()).coerceAtLeast(1)
        var remAssigned = 0

        val outBlocks = mutableListOf<DecodedPacket.SleepBlock>()
        for (idx in mainRange) {
            val f = slots[idx]
            val relPos = (idx - mainRange.first).toFloat() / totalSpanSlots.toFloat()
            val minutesFromStart = (idx - mainRange.first) * 15

            // Explicit AWAKE block for awake gaps inside the merged night
            if (!isAsleepSlot[idx]) {
                outBlocks += DecodedPacket.SleepBlock(f.ringLocalSec, List(15) { SleepStageSample.AWAKE })
                continue
            }

            val hr = f.hrAvg ?: medianNightHr
            val ringDeepCount = f.ringHint?.samples?.count { it == SleepStageSample.DEEP } ?: 0
            val ringAwakeCount = f.ringHint?.samples?.count { it == SleepStageSample.AWAKE } ?: 0

            val dominantStage = when {
                f.steps >= 5 || hr >= sleepHrCeiling + 4.0 || (ringAwakeCount >= 8 && hr >= p25Hr + 2.5) ->
                    SleepStageSample.AWAKE
                // Deep sleep: lowest HR quartile + steady HR (or corroborated by ring DEEP in first 65% of night)
                f.steps == 0 && (
                    (hr <= deepThreshold && f.hrDelta <= 3.5) ||
                        (ringDeepCount >= 8 && hr <= medianNightHr + 1.5 && relPos <= 0.70f)
                ) -> SleepStageSample.DEEP
                // REM sleep: after first 60m, still, HR slightly elevated/variable, peaking in ~90m ultradian cycles
                f.steps <= 1 && minutesFromStart >= 60 && remAssigned < maxRemSlots && (
                    (hr >= remFloor && f.hrDelta >= 2.5) ||
                        (relPos >= 0.45f && ((minutesFromStart % 90) in 60..89) && hr >= p25Hr + 2.0)
                ) -> {
                    remAssigned++
                    SleepStageSample.REM
                }
                else -> SleepStageSample.LIGHT
            }

            // Build 15 1-minute samples, marking individual active or ring-awake minutes as AWAKE
            val samples = (0 until 15).map { m ->
                val mSteps = f.minuteSteps.getOrNull(m) ?: 0
                val ringSaysAwakeMin = f.ringHint?.samples?.getOrNull(m) == SleepStageSample.AWAKE && hr >= p25Hr + 3.0
                if (mSteps >= 2 || ringSaysAwakeMin) SleepStageSample.AWAKE else dominantStage
            }
            outBlocks += DecodedPacket.SleepBlock(f.ringLocalSec, samples)
        }

        return outBlocks.sortedBy { it.ringEpochSec }
    }
}
