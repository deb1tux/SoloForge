package com.kbul.spicycrab.domain.nutrition

import com.kbul.spicycrab.data.db.entities.FoodEntry
import com.kbul.spicycrab.data.db.entities.WorkoutSession
import com.kbul.spicycrab.data.prefs.NutritionGoals
import com.kbul.spicycrab.domain.workout.effectiveTotalSeconds
import com.kbul.spicycrab.domain.workout.workoutBonusKcal
import java.time.Instant
import java.time.ZoneId

/** What was eaten on one day against that day's goals, workout bonus included. */
data class NutritionToday(
    val kcal: Double,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val kcalBudget: Int,
    val goals: NutritionGoals,
)

/** Start (inclusive) and end (exclusive) of the local day containing [now], in epoch millis. */
fun dayBounds(now: Long, zone: ZoneId): Pair<Long, Long> {
    val date = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    return date.atStartOfDay(zone).toInstant().toEpochMilli() to
        date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
}

fun nutritionToday(
    foods: List<FoodEntry>,
    workouts: List<WorkoutSession>,
    goals: NutritionGoals,
    now: Long,
) = NutritionToday(
    kcal = foods.sumOf { it.kcal },
    proteinG = foods.sumOf { it.proteinG },
    carbsG = foods.sumOf { it.carbsG },
    fatG = foods.sumOf { it.fatG },
    kcalBudget = goals.kcal + workoutBonusKcal(workouts.sumOf { it.effectiveTotalSeconds(now) }),
    goals = goals,
)
