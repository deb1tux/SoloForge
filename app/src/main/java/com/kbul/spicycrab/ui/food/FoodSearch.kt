package com.kbul.spicycrab.ui.food

import com.kbul.spicycrab.data.db.entities.FoodEntry
import java.text.Normalizer
import java.util.Locale

internal fun filterFoodEntries(entries: List<FoodEntry>, query: String): List<FoodEntry> {
    val terms = foldForSearch(query).split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (terms.isEmpty()) return entries
    return entries.filter { entry ->
        val haystack = foldForSearch(entry.itemName + "\n" + entry.comment)
        terms.all { it in haystack }
    }
}

// Folding accents lets "musli" find "Müsli" and "cafe" find "Café".
private val combiningMarks = Regex("\\p{Mn}+")

private fun foldForSearch(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD)
        .replace(combiningMarks, "")
        .lowercase(Locale.ROOT)
