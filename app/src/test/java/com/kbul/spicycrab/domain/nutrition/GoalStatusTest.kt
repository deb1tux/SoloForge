package com.kbul.spicycrab.domain.nutrition

import org.junit.Assert.assertEquals
import org.junit.Test

class GoalStatusTest {
    @Test
    fun turnsNearAtNinetyPercentAndOverAtTheGoal() {
        assertEquals(GoalStatus.UNDER, goalStatus(1799.0, 2000.0))
        assertEquals(GoalStatus.NEAR, goalStatus(1800.0, 2000.0))
        assertEquals(GoalStatus.NEAR, goalStatus(1999.0, 2000.0))
        assertEquals(GoalStatus.OVER, goalStatus(2000.0, 2000.0))
        assertEquals(GoalStatus.OVER, goalStatus(2600.0, 2000.0))
    }

    @Test
    fun withoutAGoalNothingIsOver() {
        assertEquals(GoalStatus.UNDER, goalStatus(500.0, 0.0))
    }
}
