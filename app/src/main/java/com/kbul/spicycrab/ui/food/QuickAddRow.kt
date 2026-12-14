package com.kbul.spicycrab.ui.food

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kbul.spicycrab.R
import com.kbul.spicycrab.ui.common.EntryCard
import com.kbul.spicycrab.ui.common.energyUnit
import com.kbul.spicycrab.ui.common.energyInt
import com.kbul.spicycrab.data.db.entities.MealPreset

@Composable
fun QuickAddRow(
    presets: List<MealPreset>,
    onLog: (MealPreset) -> Unit,
    onDelete: (MealPreset) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (presets.isEmpty()) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            stringResource(R.string.quick_add),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
        ) {
            items(presets, key = { it.id }) { preset ->
                PresetChip(preset, onLog = { onLog(preset) }, onDelete = { onDelete(preset) })
            }
        }
    }
}

@Composable
private fun PresetChip(preset: MealPreset, onLog: () -> Unit, onDelete: () -> Unit) {
    EntryCard(
        onClick = onLog,
        deleteTitle = stringResource(R.string.preset_delete_title),
        deleteText = stringResource(R.string.preset_delete_text, preset.name),
        onDelete = onDelete,
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(
                preset.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                stringResource(R.string.food_macros_line, energyInt(preset.kcal), preset.proteinG.toInt(), preset.carbsG.toInt(), preset.fatG.toInt(), energyUnit()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
