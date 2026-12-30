package com.cmdzero.bandit.health

import com.cmdzero.bandit.ble.DecodedPacket
import com.cmdzero.bandit.ble.SleepStageSample
import kotlin.math.abs

/**
 * Heuristic REM sleep estimator built strictly from the data the Anko ring actually provides:
 * 1) 15-minute 0x11 sleep blocks (DEEP / LIGHT / AWAKE from accelerometer + firmware)
 * 2) Exact-timestamped 0x16 A0 heart rate history (10-minute auto-HR intervals)
 *
 * Physiological basis:
 * - True REM requires EEG/EOG, so this is an estimate clearly labeled as ~REM in the UI.
 * - Ring firmware lumps REM into LIGHT (stillness without deep slow-wave HR floor).
 * - We only reclassify LIGHT minutes (never DEEP or AWAKE) when:
 *   a) At least 65 minutes have elapsed since sleep onset (past the first NREM cycle),
 *   b) Overnight HR rises moderately above the night's resting floor (+2..+22 bpm) and/or
 *      fluctuates between consecutive 10-min chunks,
 *   c) Weighted toward the second half of the night and post-Deep cycle transitions,
 *   d) Capped at 30% of total sleep duration to prevent noisy HR from over-calling REM.
 */
object SleepRemEstimator {

    fun enrichWithEstimatedRem(
        blocks: List<DecodedPacket.SleepBlock>,
        storedHrTimed: List<Pair<Long, Int>>
    ): List<DecodedPacket.SleepBlock> {
        if (blocks.isEmpty()) return emptyList()
        if (storedHrTimed.size < 2) return blocks

        val sortedBlocks = blocks.sortedBy { it.ringEpochSec }
        val sortedHr = storedHrTimed
            .filter { it.first > 0L && it.second in 35..160 }
            .sortedBy { it.first }
        if (sortedHr.size < 2) return blocks

        // Split into separate nights on gaps > 2 hours
        val nights = mutableListOf<MutableList<DecodedPacket.SleepBlock>>()
        for (block in sortedBlocks) {
            val prev = nights.lastOrNull()?.lastOrNull()
            if (prev == null || (block.ringEpochSec - prev.ringEpochSec) > 14_400L) {
                nights += mutableListOf(block)
            } else {
                nights.last() += block
            }
        }

        val enriched = mutableListOf<DecodedPacket.SleepBlock>()
        for (night in nights) {
            enriched += enrichSingleNight(night, sortedHr)
        }
        return enriched.sortedBy { it.ringEpochSec }
    }

    private fun enrichSingleNight(
        nightBlocks: List<DecodedPacket.SleepBlock>,
        sortedHr: List<Pair<Long, Int>>
    ): List<DecodedPacket.SleepBlock> {
        val nightStart = nightBlocks.first().ringEpochSec
        val nightEnd = nightBlocks.last().ringEpochSec + 900L

        val nightHr = sortedHr.filter { (ts, _) ->
            ts in (nightStart - 900L)..(nightEnd + 900L)
        }
        // Without overlapping overnight HR samples, preserve blocks as-is (no fabricated REM)
        if (nightHr.size < 2) return nightBlocks

        val hrValues = nightHr.map { it.second }.sorted()
        val floorIdx = ((hrValues.size - 1) * 0.20).toInt().coerceIn(0, hrValues.lastIndex)
        val nightFloorHr = hrValues[floorIdx]

        val totalNightMin = nightBlocks.size * 15
        val maxRemMinutes = (totalNightMin * 0.30f).toInt().coerceAtLeast(15)
        var assignedRemMin = 0

        // Normalize any prior REM back to LIGHT so repeated runs are idempotent
        val normalized = nightBlocks.map { block ->
            block.copy(samples = block.samples.map { if (it == SleepStageSample.REM) SleepStageSample.LIGHT else it })
        }

        return normalized.mapIndexed { idx, block ->
            val lightCount = block.samples.count { it == SleepStageSample.LIGHT }
            if (lightCount == 0 || assignedRemMin >= maxRemMinutes) {
                return@mapIndexed block
            }

            val elapsedMin = ((block.ringEpochSec - nightStart) / 60L).toInt()
            if (elapsedMin < 65) {
                return@mapIndexed block
            }

            val midpoint = block.ringEpochSec + 450L
            val nearestIdx = nightHr.indices.minByOrNull { abs(nightHr[it].first - midpoint) }
                ?: return@mapIndexed block
            val (hrTs, hrBpm) = nightHr[nearestIdx]
            if (abs(hrTs - midpoint) > 1200L) {
                return@mapIndexed block
            }

            val hrAboveFloor = hrBpm - nightFloorHr
            val prevHrBpm = if (nearestIdx > 0) nightHr[nearestIdx - 1].second else hrBpm
            val hrSwing = abs(hrBpm - prevHrBpm)

            // Reject awake-level HR spikes or rock-bottom steady Deep-like HR
            if (hrAboveFloor > 22 || (hrAboveFloor < 2 && hrSwing < 3)) {
                return@mapIndexed block
            }

            val afterDeep = (idx >= 1 && normalized[idx - 1].samples.any { it == SleepStageSample.DEEP }) ||
                (idx >= 2 && normalized[idx - 2].samples.any { it == SleepStageSample.DEEP })

            var score = 0
            score += when {
                hrAboveFloor in 4..18 -> 35
                hrAboveFloor in 2..3 -> 20
                else -> 10
            }
            score += when {
                hrSwing >= 4 -> 25
                hrSwing in 2..3 -> 15
                else -> 0
            }
            score += when {
                elapsedMin >= (totalNightMin * 0.45f).toInt() -> 25
                elapsedMin >= 90 -> 10
                else -> 0
            }
            if (afterDeep) score += 15

            if (score >= 60) {
                val budget = maxRemMinutes - assignedRemMin
                var converted = 0
                val updatedSamples = block.samples.map { sample ->
                    if (sample == SleepStageSample.LIGHT && converted < budget) {
                        converted++
                        SleepStageSample.REM
                    } else {
                        sample
                    }
                }
                assignedRemMin += converted
                block.copy(samples = updatedSamples)
            } else {
                block
            }
        }
    }
}
