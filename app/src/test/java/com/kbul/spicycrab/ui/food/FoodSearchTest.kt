package com.kbul.spicycrab.ui.food

import com.kbul.spicycrab.data.db.entities.FoodEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class FoodSearchTest {

    private val muesli = entry(1, "Müsli", "with berries")
    private val pasta = entry(2, "Pasta Bolognese", "")
    private val salad = entry(3, "Salad", "leftover pasta sauce")
    private val all = listOf(muesli, pasta, salad)

    @Test
    fun blankQueryKeepsEveryEntry() {
        assertSame(all, filterFoodEntries(all, ""))
        assertSame(all, filterFoodEntries(all, "   "))
    }

    @Test
    fun matchesTheNameIgnoringCase() {
        assertEquals(listOf(pasta), filterFoodEntries(all, "BOLOGNESE"))
    }

    @Test
    fun matchesTheComment() {
        assertEquals(listOf(muesli), filterFoodEntries(all, "berries"))
    }

    @Test
    fun matchesNameAndCommentAndKeepsOrder() {
        assertEquals(listOf(pasta, salad), filterFoodEntries(all, "pasta"))
    }

    @Test
    fun ignoresAccentsOnEitherSide() {
        assertEquals(listOf(muesli), filterFoodEntries(all, "musli"))
        assertEquals(listOf(muesli), filterFoodEntries(all, "MÜSLI"))
        val cafe = entry(4, "Cafe latte", "")
        assertEquals(listOf(cafe), filterFoodEntries(listOf(cafe), "café"))
    }

    @Test
    fun everyWordMustMatchSomewhere() {
        assertEquals(listOf(salad), filterFoodEntries(all, "  salad   sauce "))
        assertTrue(filterFoodEntries(all, "salad berries").isEmpty())
    }

    @Test
    fun noMatchMeansNoEntries() {
        assertTrue(filterFoodEntries(all, "pizza").isEmpty())
    }

    private fun entry(id: Long, name: String, comment: String) = FoodEntry(
        id = id,
        timestampEpoch = id,
        lastModifiedEpoch = id,
        itemName = name,
        grams = 100.0,
        kcal = 200.0,
        proteinG = 10.0,
        carbsG = 20.0,
        fatG = 5.0,
        fiberG = 2.0,
        comment = comment,
        modelUsed = "",
        confidence = "",
        imagePath = null,
    )
}
