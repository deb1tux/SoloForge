package com.kbul.spicycrab.domain.nutrition

import com.kbul.spicycrab.data.db.entities.FoodEntry
import com.kbul.spicycrab.data.db.entities.WorkoutSession
import com.kbul.spicycrab.data.prefs.NutritionGoals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class NutritionTodayTest {

    private val berlin = ZoneId.of("Europe/Berlin")
    private val goals = NutritionGoals(kcal = 2000, proteinG = 150, carbsG = 220, fatG = 65, fiberG = 30)

    private fun at(text: String) = LocalDateTime.parse(text).atZone(berlin).toInstant().toEpochMilli()

    private fun food(kcal: Double, protein: Double, carbs: Double, fat: Double) = FoodEntry(
        timestampEpoch = 0L, lastModifiedEpoch = 0L, itemName = "x", grams = 100.0, kcal = kcal,
        proteinG = protein, carbsG = carbs, fatG = fat, fiberG = 0.0,
        comment = "", modelUsed = "", confidence = "", imagePath = null,
    )

    @Test
    fun sumsEveryMeal() {
        val today = nutritionToday(listOf(food(400.0, 30.0, 40.0, 10.0), food(240.5, 12.0, 8.0, 5.0)), emptyList(), goals, 0L)
        assertEquals(640.5, today.kcal, 0.0)
        assertEquals(42.0, today.proteinG, 0.0)
        assertEquals(48.0, today.carbsG, 0.0)
        assertEquals(15.0, today.fatG, 0.0)
        assertEquals(2000, today.kcalBudget)
    }

    @Test
    fun finishedWorkoutsRaiseTheBudget() {
        val workout = WorkoutSession(
            modeName = "SIMPLE", startEpoch = 0L, endEpoch = 3_600_000L, totalSeconds = 3600L, intervalSeconds = 0,
            exerciseSeconds = 3600L, restSeconds = 0L, notes = "", lastModifiedEpoch = 0L,
        )
        assertEquals(2250, nutritionToday(emptyList(), listOf(workout), goals, 0L).kcalBudget)
    }

    @Test
    fun aDayRunsFromMidnightToMidnight() {
        val expected = at("2026-07-10T00:00") to at("2026-07-11T00:00")
        assertEquals(expected, dayBounds(at("2026-07-10T00:00"), berlin))
        assertEquals(expected, dayBounds(at("2026-07-11T00:00") - 1, berlin))
    }

    @Test
    fun theDayOfAClockChangeHasTwentyFiveHours() {
        val (start, end) = dayBounds(at("2026-10-25T12:00"), berlin)
        assertEquals(25 * 3_600_000L, end - start)
    }
}
