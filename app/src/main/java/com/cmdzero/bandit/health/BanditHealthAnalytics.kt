package com.cmdzero.bandit.health

import com.cmdzero.bandit.ble.JRingProtocol
import com.cmdzero.bandit.ble.RingLiveData
import com.cmdzero.bandit.ble.SleepStageSample
import com.cmdzero.bandit.data.BanditSettings
import com.cmdzero.bandit.data.DailyTrendPoint
import com.cmdzero.bandit.ui.RecoveryBreakdown
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToInt

data class ZoneCardioSummary(
    val zone1Min: Int,
    val zone2Min: Int,
    val zone3Min: Int,
    val zone4Min: Int,
    val zone5Min: Int,
    val totalZoneMin: Int,
    val cardioLoadToday: Int,
    val acute7dAvg: Int?,
    val chronic28dAvg: Int?,
    val loadStatusLabel: String,
    val estVo2Max: Double?
) {
    val zone1to3Min: Int get() = zone1Min + zone2Min + zone3Min
}

data class ActivityCadenceAnalytics(
    val activeMinutes: Int,
    val peakCadenceSpm: Int,
    val moveHours: Int,
    val targetMoveHours: Int = 12
)

data class SleepDepthAnalytics(
    val sleepEfficiencyPct: Int?,
    val wasoMinutes: Int,
    val bedtimeLabel: String?,
    val wakeTimeLabel: String?,
    val bedtimeMinOfDay: Int?,
    val overnightAvgHr: Int?,
    val overnightLowestHr: Int?,
    val daytimeAvgHr: Int?,
    val hrDipPct: Int?,
    val lowestHrTimeLabel: String?,
    val dipTimingLabel: String?,
    val consistencyLabel: String?
)

data class StationaryStressAnalytics(
    val current: Int?,
    val highest: Int?,
    val lowest: Int?,
    val average: Int?,
    val statusLabel: String,
    val sampleCount: Int,
    val hourlyBuckets: List<Pair<Int, Int>> // hour (0..23) -> avg stress (0..100)
)

enum class BaselineAlertLevel { NORMAL, WATCH, OUT_OF_RANGE }

data class BaselineMonitorSummary(
    val level: BaselineAlertLevel,
    val headline: String,
    val detail: String,
    val flags: List<String>
)

data class FullHealthAnalytics(
    val cardio: ZoneCardioSummary,
    val cadence: ActivityCadenceAnalytics,
    val sleepDepth: SleepDepthAnalytics,
    val stress: StationaryStressAnalytics,
    val baseline: BaselineMonitorSummary
)

object BanditHealthAnalytics {

    private val hmFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    fun compute(
        live: RingLiveData,
        settings: BanditSettings,
        recovery: RecoveryBreakdown,
        trends: List<DailyTrendPoint>,
        zone: ZoneId = ZoneId.systemDefault(),
        todayWorkouts: List<ExternalWorkoutSession> = emptyList()
    ): FullHealthAnalytics {
        val today = LocalDate.now(zone)
        val cardio = computeCardio(live, settings, recovery, trends, today, zone, todayWorkouts)
        val cadence = computeCadence(live, today, zone)
        val sleepDepth = computeSleepDepth(live, trends, today, zone, settings.confirmedSleepWindowFor(today))
        val stress = computeStationaryStress(live, recovery, today, zone)
        val baseline = computeBaselineMonitor(live, recovery, sleepDepth, trends)
        return FullHealthAnalytics(cardio, cadence, sleepDepth, stress, baseline)
    }

    private fun computeCardio(
        live: RingLiveData,
        settings: BanditSettings,
        recovery: RecoveryBreakdown,
        trends: List<DailyTrendPoint>,
        today: LocalDate,
        zone: ZoneId,
        todayWorkouts: List<ExternalWorkoutSession>
    ): ZoneCardioSummary {
        val maxHr = settings.maxHrBpm.coerceIn(130, 220)
        val cadenceMin = settings.autoHrIntervalMinutes.coerceIn(5, 30)

        val workoutsToday = todayWorkouts.filter { w ->
            w.startTime.atZone(zone).toLocalDate() == today || w.endTime.atZone(zone).toLocalDate() == today
        }

        // Start with today's deduplicated workout zone minutes so Cardio Zones always match Synced Workouts
        var z1 = workoutsToday.sumOf { it.zone1Min }
        var z2 = workoutsToday.sumOf { it.zone2Min }
        var z3 = workoutsToday.sumOf { it.zone3Min }
        var z4 = workoutsToday.sumOf { it.zone4Min }
        var z5 = workoutsToday.sumOf { it.zone5Min }

        // Add non-workout ring HR samples from today (excluding ticks inside workout windows to avoid double-counting)
        val todayTimedHrs = live.storedHrTimed.mapNotNull { (ringSec, bpm) ->
            if (bpm !in 35..220) return@mapNotNull null
            val inst = JRingProtocol.ringLocalEpochToInstant(ringSec, zone)
            if (inst.atZone(zone).toLocalDate() != today) return@mapNotNull null
            val sec = inst.epochSecond
            val insideWorkout = workoutsToday.any { w ->
                sec in (w.startTime.epochSecond - 120L)..(w.endTime.epochSecond + 120L)
            }
            if (insideWorkout) null else bpm
        }
        val hrSamples = if (todayTimedHrs.isNotEmpty() || workoutsToday.isNotEmpty()) {
            todayTimedHrs
        } else {
            live.storedHrHistory.filter { it in 35..220 }
        }

        hrSamples.forEach { bpm ->
            val pct = bpm.toFloat() / maxHr.toFloat()
            when {
                pct >= 0.90f -> z5 += cadenceMin
                pct >= 0.80f -> z4 += cadenceMin
                pct >= 0.70f -> z3 += cadenceMin
                pct >= 0.60f -> z2 += cadenceMin
                pct >= 0.50f -> z1 += cadenceMin
            }
        }
        val totalMin = z1 + z2 + z3 + z4 + z5

        // Banister-inspired TRIMP Cardio Load (scaled cleanly for daily tracking)
        val trimpRaw = (z1 * 0.8 + z2 * 1.6 + z3 * 3.0 + z4 * 4.8 + z5 * 6.8) / 2.5
        val cardioLoadToday = trimpRaw.roundToInt().coerceIn(0, 250)

        val pastLoads = trends
            .filter { it.dateIso != today.toString() && it.cardioLoad > 0 }
            .sortedBy { it.dateIso }
        val last7 = (pastLoads.takeLast(6).map { it.cardioLoad } + listOf(cardioLoadToday).filter { it > 0 })
        val last28 = (pastLoads.takeLast(27).map { it.cardioLoad } + listOf(cardioLoadToday).filter { it > 0 })

        val acute7d = if (last7.isNotEmpty()) last7.average().roundToInt() else null
        val chronic28d = if (last28.size >= 3) last28.average().roundToInt() else null

        val loadStatus = when {
            acute7d == null || cardioLoadToday == 0 && pastLoads.isEmpty() -> "Building baseline"
            chronic28d == null || chronic28d <= 0 -> if (cardioLoadToday >= 25) "Active day" else "Baseline building"
            else -> {
                val ratio = acute7d.toDouble() / chronic28d.toDouble()
                when {
                    ratio > 1.45 -> "Overreaching"
                    ratio >= 1.10 -> "Productive"
                    ratio >= 0.85 -> "Maintaining"
                    else -> "Detraining"
                }
            }
        }

        // Uth–Sørensen resting HR VO2 max estimate: 15.3 * (MaxHR / RHR)
        val rhr = recovery.rhrBpm
        val estVo2 = if (rhr != null && rhr in 38..105) {
            ((15.3 * (maxHr.toDouble() / rhr.toDouble())) * 10.0).roundToInt() / 10.0
        } else null

        return ZoneCardioSummary(
            zone1Min = z1,
            zone2Min = z2,
            zone3Min = z3,
            zone4Min = z4,
            zone5Min = z5,
            totalZoneMin = totalMin,
            cardioLoadToday = cardioLoadToday,
            acute7dAvg = acute7d,
            chronic28dAvg = chronic28d,
            loadStatusLabel = loadStatus,
            estVo2Max = estVo2
        )
    }

    private fun computeCadence(
        live: RingLiveData,
        today: LocalDate,
        zone: ZoneId
    ): ActivityCadenceAnalytics {
        val todayBlocks = live.stepBlocks.filter { b ->
            JRingProtocol.ringLocalEpochToInstant(b.ringEpochSec, zone).atZone(zone).toLocalDate() == today
        }
        var activeMin = 0
        var peakSpm = 0
        val hourlyTotals = IntArray(24)

        todayBlocks.forEach { block ->
            val zdt = JRingProtocol.ringLocalEpochToInstant(block.ringEpochSec, zone).atZone(zone)
            val hr = zdt.hour.coerceIn(0, 23)
            hourlyTotals[hr] += block.steps

            if (block.minuteSteps.isNotEmpty()) {
                block.minuteSteps.forEach { spm ->
                    if (spm >= 60) activeMin += 1
                    if (spm > peakSpm) peakSpm = spm
                }
            } else if (block.steps >= 300) {
                // Fallback for cached legacy blocks without per-minute breakdown
                val estAvg = (block.steps / 15f).roundToInt()
                if (estAvg >= 60) activeMin += (block.steps / 75).coerceIn(1, 15)
                if (estAvg > peakSpm) peakSpm = estAvg
            }
        }

        val moveHours = hourlyTotals.count { it >= 250 }
        return ActivityCadenceAnalytics(
            activeMinutes = activeMin,
            peakCadenceSpm = peakSpm,
            moveHours = moveHours
        )
    }

    private fun computeSleepDepth(
        live: RingLiveData,
        trends: List<DailyTrendPoint>,
        today: LocalDate,
        zone: ZoneId,
        confirmedWindow: Pair<Long, Long>? = null
    ): SleepDepthAnalytics {
        val sortedBlocks = BanditSleepEngine.resolveOvernightSleep(live.sleepBlocks, live.stepBlocks, live.storedHrTimed, today, zone, confirmedWindow)
        var efficiency: Int? = null
        var waso = 0
        var bedLabel: String? = null
        var wakeLabel: String? = null
        var bedMinOfDay: Int? = null
        var sleepStartEpoch: Long? = null
        var sleepEndEpoch: Long? = null

        if (sortedBlocks.isNotEmpty()) {
            // Flatten all 1-minute samples with their timestamps, filling inter-block awake gaps
            val flat = mutableListOf<Pair<Long, SleepStageSample>>()
            var prevEndSec: Long? = null
            sortedBlocks.forEach { b ->
                val pEnd = prevEndSec
                if (pEnd != null && b.ringEpochSec > pEnd) {
                    var t = pEnd
                    while (t < b.ringEpochSec) {
                        flat += t to SleepStageSample.AWAKE
                        t += 60L
                    }
                }
                b.samples.forEachIndexed { idx, sample ->
                    flat += (b.ringEpochSec + idx * 60L) to sample
                }
                prevEndSec = b.ringEpochSec + b.samples.size * 60L
            }
            val firstAsleepIdx = flat.indexOfFirst { it.second != SleepStageSample.AWAKE }
            val lastAsleepIdx = flat.indexOfLast { it.second != SleepStageSample.AWAKE }
            if (firstAsleepIdx >= 0 && lastAsleepIdx >= firstAsleepIdx) {
                val window = flat.subList(firstAsleepIdx, lastAsleepIdx + 1)
                val totalInBed = window.size.coerceAtLeast(1)
                val asleepMin = window.count { it.second != SleepStageSample.AWAKE }
                waso = window.count { it.second == SleepStageSample.AWAKE }
                efficiency = ((asleepMin * 100f) / totalInBed).roundToInt().coerceIn(0, 100)

                val startRingSec = window.first().first
                val endRingSec = window.last().first + 60L
                val startZdt = JRingProtocol.ringLocalEpochToInstant(startRingSec, zone).atZone(zone)
                val endZdt = JRingProtocol.ringLocalEpochToInstant(endRingSec, zone).atZone(zone)
                bedLabel = startZdt.format(hmFmt)
                wakeLabel = endZdt.format(hmFmt)
                bedMinOfDay = startZdt.hour * 60 + startZdt.minute
                sleepStartEpoch = startZdt.toEpochSecond()
                sleepEndEpoch = endZdt.toEpochSecond()
            }
        }

        // Split timed HR samples into overnight (inside sleep window or 22:00–07:00) vs daytime
        val overnightHrs = mutableListOf<Pair<Instant, Int>>()
        val daytimeHrs = mutableListOf<Int>()
        live.storedHrTimed.forEach { (ringSec, bpm) ->
            if (bpm !in 35..220) return@forEach
            val inst = JRingProtocol.ringLocalEpochToInstant(ringSec, zone)
            val zdt = inst.atZone(zone)
            val epoch = inst.epochSecond
            val inSleepWindow = if (sleepStartEpoch != null && sleepEndEpoch != null) {
                epoch in (sleepStartEpoch - 1800L)..(sleepEndEpoch + 1800L)
            } else {
                val h = zdt.hour
                h >= 22 || h < 7
            }
            if (inSleepWindow) {
                overnightHrs += inst to bpm
            } else if (zdt.toLocalDate() == today || zdt.toLocalDate() == today.minusDays(1)) {
                daytimeHrs += bpm
            }
        }

        val overnightAvg = if (overnightHrs.isNotEmpty()) overnightHrs.map { it.second }.average().roundToInt() else null
        val daytimeAvg = if (daytimeHrs.isNotEmpty()) daytimeHrs.average().roundToInt() else null
        val lowestPair = overnightHrs.minByOrNull { it.second }
        val overnightLow = lowestPair?.second
        val lowestTimeLabel = lowestPair?.first?.atZone(zone)?.format(hmFmt)

        val hrDipPct = if (overnightAvg != null && daytimeAvg != null && daytimeAvg > 40) {
            (((daytimeAvg - overnightAvg).toDouble() / daytimeAvg.toDouble()) * 100.0).roundToInt()
        } else null

        val dipTiming = if (lowestPair != null && sleepStartEpoch != null && sleepEndEpoch != null && sleepEndEpoch > sleepStartEpoch) {
            val frac = (lowestPair.first.epochSecond - sleepStartEpoch).toDouble() / (sleepEndEpoch - sleepStartEpoch).toDouble()
            when {
                frac <= 0.45 -> "Early dip · strong recovery"
                frac <= 0.72 -> "Mid-night dip · steady"
                else -> "Late dip · elevated evening load"
            }
        } else null

        // Bedtime consistency across recent saved days (using circular minutes around midnight)
        val pastBedMins = trends
            .takeLast(7)
            .mapNotNull { it.bedtimeMinOfDay.takeIf { m -> m >= 0 } }
            .let { list -> if (bedMinOfDay != null) (list + bedMinOfDay).takeLast(7) else list }
        val consistency = if (pastBedMins.size >= 2) {
            // Shift evening hours (e.g. 22:00 = 1320) relative to noon so 23:30 and 00:15 are 45m apart
            val shifted = pastBedMins.map { if (it < 720) it + 1440 else it }
            val spread = (shifted.maxOrNull() ?: 0) - (shifted.minOrNull() ?: 0)
            when {
                spread <= 35 -> "Very steady (±${spread / 2}m)"
                spread <= 75 -> "Fairly steady (±${spread / 2}m)"
                else -> "Variable (±${spread / 2}m)"
            }
        } else if (bedLabel != null) {
            "Bedtime $bedLabel · building 7d baseline"
        } else null

        return SleepDepthAnalytics(
            sleepEfficiencyPct = efficiency,
            wasoMinutes = waso,
            bedtimeLabel = bedLabel,
            wakeTimeLabel = wakeLabel,
            bedtimeMinOfDay = bedMinOfDay,
            overnightAvgHr = overnightAvg,
            overnightLowestHr = overnightLow,
            daytimeAvgHr = daytimeAvg,
            hrDipPct = hrDipPct,
            lowestHrTimeLabel = lowestTimeLabel,
            dipTimingLabel = dipTiming,
            consistencyLabel = consistency
        )
    }

    private fun computeStationaryStress(
        live: RingLiveData,
        recovery: RecoveryBreakdown,
        today: LocalDate,
        zone: ZoneId
    ): StationaryStressAnalytics {
        val baselineRhr = recovery.rhrBpm
            ?: live.restingHeartRateBpm
            ?: live.storedHrHistory.filter { it in 40..100 }.sorted().let { if (it.isNotEmpty()) it[(it.size * 0.15).toInt()] else 60 }

        // Index today's 15-minute step blocks by epoch second
        val stepBuckets = live.stepBlocks
            .map { JRingProtocol.ringLocalEpochToInstant(it.ringEpochSec, zone).epochSecond to it.steps }
            .sortedBy { it.first }

        val stressSamples = mutableListOf<Pair<Int, Int>>() // hour -> score 0..100

        live.storedHrTimed.forEach { (ringSec, bpm) ->
            if (bpm !in 38..210) return@forEach
            val inst = JRingProtocol.ringLocalEpochToInstant(ringSec, zone)
            val zdt = inst.atZone(zone)
            if (zdt.toLocalDate() != today) return@forEach
            // Focus on daytime / waking hours (06:00–23:59)
            if (zdt.hour < 6) return@forEach

            val hrEpoch = inst.epochSecond
            // Check step activity within ±15m of this HR reading
            val nearbySteps = stepBuckets
                .filter { abs(it.first - hrEpoch) <= 900L }
                .sumOf { it.second }

            // Only score stationary or very low movement windows (< 45 steps in the 15m window)
            if (nearbySteps < 45) {
                val delta = (bpm - baselineRhr).coerceAtLeast(0)
                // 0..5 bpm above RHR -> calm (8..20), +15 -> ~48, +30 -> ~86, +38+ -> 100
                val score = (8 + (delta * 2.65)).roundToInt().coerceIn(5, 100)
                stressSamples += zdt.hour to score
            }
        }

        if (stressSamples.isEmpty()) {
            return StationaryStressAnalytics(
                current = null,
                highest = null,
                lowest = null,
                average = null,
                statusLabel = "Collecting",
                sampleCount = 0,
                hourlyBuckets = emptyList()
            )
        }

        val scores = stressSamples.map { it.second }
        val current = scores.last()
        val highest = scores.maxOrNull()
        val lowest = scores.minOrNull()
        val avg = scores.average().roundToInt()

        val label = when {
            current <= 25 -> "Calm"
            current <= 50 -> "Low"
            current <= 75 -> "Moderate"
            else -> "Elevated"
        }

        val hourly = stressSamples
            .groupBy { it.first }
            .mapValues { (_, list) -> list.map { it.second }.average().roundToInt() }
            .toList()
            .sortedBy { it.first }

        return StationaryStressAnalytics(
            current = current,
            highest = highest,
            lowest = lowest,
            average = avg,
            statusLabel = label,
            sampleCount = scores.size,
            hourlyBuckets = hourly
        )
    }

    private fun computeBaselineMonitor(
        live: RingLiveData,
        recovery: RecoveryBreakdown,
        sleepDepth: SleepDepthAnalytics,
        trends: List<DailyTrendPoint>
    ): BaselineMonitorSummary {
        val flags = mutableListOf<String>()
        val recent = trends.takeLast(7)

        // 1. RHR vs 7d baseline
        val rhr = recovery.rhrBpm
        val rhrBase = recovery.rhrBaseline7d ?: recent.map { it.rhrBpm }.filter { it > 0 }.let {
            if (it.size >= 2) it.average().roundToInt() else null
        }
        if (rhr != null && rhrBase != null) {
            val diff = rhr - rhrBase
            if (diff >= 5) flags += "RHR +${diff} bpm above 7d avg"
            else if (diff <= -6) flags += "RHR ${diff} bpm below 7d avg"
        }

        // 2. Overnight HR Dip check
        val dip = sleepDepth.hrDipPct
        if (dip != null && dip < 6) {
            flags += "Low overnight HR dip (${dip}%)"
        }

        // 3. SpO2 check
        val spo2 = live.spo2Percent
        if (spo2 != null && spo2 < 94) {
            flags += "SpO₂ ${spo2}% (below 94%)"
        }

        val level = when {
            flags.size >= 2 || (spo2 != null && spo2 < 92) -> BaselineAlertLevel.OUT_OF_RANGE
            flags.size == 1 -> BaselineAlertLevel.WATCH
            else -> BaselineAlertLevel.NORMAL
        }

        val headline = when (level) {
            BaselineAlertLevel.NORMAL -> "All vitals in range"
            BaselineAlertLevel.WATCH -> "1 metric outside baseline"
            BaselineAlertLevel.OUT_OF_RANGE -> "${flags.size} metrics out of range"
        }

        val detail = if (flags.isNotEmpty()) {
            flags.joinToString(" · ")
        } else if (rhrBase != null) {
            "RHR, overnight HR & SpO₂ match your 7-day normal band."
        } else {
            "Comparing RHR, overnight HR & SpO₂ as your 7-day baseline builds."
        }

        return BaselineMonitorSummary(level, headline, detail, flags)
    }
}
