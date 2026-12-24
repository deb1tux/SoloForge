package com.kbul.spicycrab.domain.nutrition

/** How close an amount is to its goal; the dashboard and the calorie widgets colour by this. */
enum class GoalStatus { UNDER, NEAR, OVER }

fun goalStatus(current: Double, goal: Double): GoalStatus {
    val ratio = if (goal <= 0) 0.0 else current / goal
    return when {
        ratio >= 1.0 -> GoalStatus.OVER
        ratio >= 0.9 -> GoalStatus.NEAR
        else -> GoalStatus.UNDER
    }
}
