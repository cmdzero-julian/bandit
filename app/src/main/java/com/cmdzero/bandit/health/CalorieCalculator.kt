package com.cmdzero.bandit.health

import kotlin.math.roundToInt

/**
 * Physiological active-calorie estimator combining:
 * 1) Keytel (2005) heart-rate energy expenditure formula minus Mifflin-St Jeor resting BMR
 *    (so we produce net *Active* calories without double-counting BMR in Google Fit / Health Connect).
 * 2) Weight-scaled step-burn refinement for daily activity.
 */
object CalorieCalculator {

    /** Resting Basal Metabolic Rate (kcal / 24h) via Mifflin-St Jeor. */
    fun bmrPerDay(age: Int, weightKg: Int, heightCm: Int, sex: String): Int {
        val base = 10.0 * weightKg + 6.25 * heightCm - 5.0 * age
        val adjusted = if (sex.equals("F", ignoreCase = true)) base - 161.0 else base + 5.0
        return adjusted.roundToInt().coerceIn(900, 3500)
    }

    /**
     * Net *Active* calories burned during a workout using Keytel HR formula when HR samples
     * are available, falling back to ring step calories or conservative sport METs for non-step sports.
     */
    fun estimateWorkoutActiveCalories(
        durationMinutes: Double,
        avgHrBpm: Double?,
        ringDeltaCalories: Int,
        sportKey: String,
        trackSteps: Boolean,
        age: Int,
        weightKg: Int,
        heightCm: Int,
        sex: String
    ): Int {
        if (durationMinutes <= 0.5) return ringDeltaCalories.coerceAtLeast(0)

        val bmrPerMin = bmrPerDay(age, weightKg, heightCm, sex) / 1440.0

        // 1. Keytel HR-based net active burn whenever we have valid workout HR (>= 85 bpm)
        if (avgHrBpm != null && avgHrBpm >= 85.0) {
            val totalKcalPerMin = if (sex.equals("F", ignoreCase = true)) {
                (-20.4022 + 0.4472 * avgHrBpm - 0.1263 * weightKg + 0.074 * age) / 4.184
            } else {
                (-55.0969 + 0.6309 * avgHrBpm + 0.1988 * weightKg + 0.2017 * age) / 4.184
            }
            val netActivePerMin = (totalKcalPerMin - bmrPerMin).coerceAtLeast(0.5)
            val hrActiveKcal = (netActivePerMin * durationMinutes).roundToInt().coerceAtLeast(0)
            // For non-step workouts (Gym, HIIT, Cycling, Yoga, Swim) trust HR directly;
            // for step sports use the higher of HR active burn and ring step calories.
            return if (!trackSteps) hrActiveKcal else maxOf(hrActiveKcal, ringDeltaCalories)
        }

        // 2. Fallback if no HR was captured during a non-step workout and ring reported ~0 kcal
        if (!trackSteps && ringDeltaCalories < 5) {
            val netMet = when (sportKey.uppercase()) {
                "HIIT" -> 7.0
                "SWIMMING" -> 5.8
                "CYCLING" -> 5.5
                "STRENGTH" -> 4.0
                "YOGA" -> 2.0
                else -> 3.5
            }
            return (netMet * weightKg * (durationMinutes / 60.0)).roundToInt().coerceAtLeast(0)
        }

        return ringDeltaCalories.coerceAtLeast(0)
    }

    /**
     * Daily active calorie estimate: refines the ring's default-weight step calories using the
     * user's actual weight, plus net Keytel bonus for any elevated-HR (>= 105 bpm) 10-min chunks.
     */
    fun estimateDailyActiveCalories(
        ringCalories: Int,
        steps: Int,
        storedHrTimed: List<Pair<Long, Int>>,
        age: Int,
        weightKg: Int,
        heightCm: Int,
        sex: String
    ): Int {
        // Weight-scaled walking burn (~0.0005 kcal per step per kg -> ~37.5 kcal / 1k steps at 75kg)
        val weightScaledStepsKcal = (steps * 0.0005 * weightKg).roundToInt()
        val baseActive = maxOf(ringCalories, weightScaledStepsKcal)

        // Add net active bonus only for clearly elevated HR intervals (>= 105 bpm, ~10m each)
        // when they aren't already captured by steps (e.g. stationary gym / cycling).
        val elevatedChunks = storedHrTimed.count { it.second in 105..210 }
        if (elevatedChunks == 0) return baseActive

        val avgElevatedHr = storedHrTimed.filter { it.second in 105..210 }.map { it.second }.average()
        val hrBonusTotal = estimateWorkoutActiveCalories(
            durationMinutes = elevatedChunks * 10.0,
            avgHrBpm = avgElevatedHr,
            ringDeltaCalories = 0,
            sportKey = "ELEVATED",
            trackSteps = false,
            age = age,
            weightKg = weightKg,
            heightCm = heightCm,
            sex = sex
        )
        return maxOf(baseActive, hrBonusTotal)
    }
}
