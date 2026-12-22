package com.kbul.spicycrab.ui.food

import com.kbul.spicycrab.data.db.entities.FoodEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RepeatDraftTest {

    private val original = FoodEntry(
        id = 42,
        timestampEpoch = 1_000L,
        lastModifiedEpoch = 2_000L,
        itemName = "Pasta",
        grams = 350.0,
        kcal = 520.0,
        proteinG = 18.0,
        carbsG = 80.0,
        fatG = 12.0,
        fiberG = 6.0,
        comment = "with pesto",
        modelUsed = "google/gemini-3.1-flash-lite",
        confidence = "high",
        imagePath = "/data/photos/pasta.jpg",
        healthConnectId = "hc-123",
    )

    @Test
    fun copyIsANewEntryLoggedNow() {
        val draft = repeatDraft(original, now = 9_000L)

        assertEquals(0L, draft.id)
        assertEquals(9_000L, draft.timestampEpoch)
        assertEquals(0L, draft.lastModifiedEpoch)
    }

    @Test
    fun copyDoesNotShareThePhotoOrTheHealthConnectRecord() {
        val draft = repeatDraft(original, now = 9_000L)

        assertNull(draft.imagePath)
        assertNull(draft.healthConnectId)
    }

    @Test
    fun copyKeepsNameNoteAmountAndNutrition() {
        val draft = repeatDraft(original, now = 9_000L)

        assertEquals(original.itemName, draft.itemName)
        assertEquals(original.comment, draft.comment)
        assertEquals(original.grams, draft.grams, 0.0)
        assertEquals(original.kcal, draft.kcal, 0.0)
        assertEquals(original.proteinG, draft.proteinG, 0.0)
        assertEquals(original.carbsG, draft.carbsG, 0.0)
        assertEquals(original.fatG, draft.fatG, 0.0)
        assertEquals(original.fiberG, draft.fiberG, 0.0)
    }
}
