package com.kbul.spicycrab.ui.food

import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kbul.spicycrab.R
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material.icons.outlined.QrCodeScanner
import com.kbul.spicycrab.ui.common.EntryCard
import com.kbul.spicycrab.ui.common.energyUnit
import com.kbul.spicycrab.ui.common.energyInt
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kbul.spicycrab.data.db.entities.FoodEntry
import com.kbul.spicycrab.data.db.entities.MealPreset
import android.text.format.DateFormat
import androidx.compose.material3.Surface
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun FoodScreen(viewModel: FoodViewModel = hiltViewModel()) {
    val mode by viewModel.mode.collectAsStateWithLifecycle()
    val analyze by viewModel.analyze.collectAsStateWithLifecycle()
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val presets by viewModel.presets.collectAsStateWithLifecycle()
    val editing by viewModel.editing.collectAsStateWithLifecycle()
    val manualOpen by viewModel.manualOpen.collectAsStateWithLifecycle()
    val aiEnabled by viewModel.aiEnabled.collectAsStateWithLifecycle()
    val barcodeEnabled by viewModel.barcodeEnabled.collectAsStateWithLifecycle()
    val manualPrefill by viewModel.manualPrefill.collectAsStateWithLifecycle()
    val lookingUp by viewModel.lookingUp.collectAsStateWithLifecycle()
    val analysisConfig by viewModel.analysisConfig.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val importState by viewModel.importState.collectAsStateWithLifecycle()

    when (val m = mode) {
        FoodUiMode.List -> FoodListContent(
            entries = entries,
            searchQuery = searchQuery,
            onSearchQueryChange = viewModel::onSearchQueryChange,
            presets = presets,
            aiEnabled = aiEnabled,
            barcodeEnabled = barcodeEnabled,
            lookingUp = lookingUp,
            onScanClick = { viewModel.goToScan() },
            onAddClick = { viewModel.goToCapture() },
            onDescribeClick = { viewModel.startTextEntry() },
            onManualClick = { viewModel.openManual() },
            onRowClick = viewModel::openEdit,
            onLogPreset = viewModel::logPreset,
            onDeletePreset = viewModel::deletePreset,
            onRepeatEntry = viewModel::repeatEntry,
            onSaveEntryAsPreset = viewModel::saveAsPreset,
            onDeleteEntry = viewModel::deleteEntry,
        )
        FoodUiMode.Capture -> CaptureScreen(
            onCaptured = viewModel::onCaptured,
            onCancel = viewModel::onCaptureCancelled,
            onImagePicked = viewModel::onImagePicked,
            importState = importState,
        )
        FoodUiMode.Scan -> CaptureScreen(
            onCaptured = {},
            onCancel = viewModel::onCaptureCancelled,
            onBarcode = viewModel::onBarcode,
        )
        is FoodUiMode.Analyze -> AnalyzeScreen(
            imageFile = m.imageFile,
            state = analyze,
            onCommentChange = viewModel::onCommentChange,
            onAnalyze = viewModel::analyze,
            escalationModelId = analysisConfig.escalationId,
            onRetryStronger = viewModel::retryWithStrongerModel,
            onSave = viewModel::saveEntry,
            onCancel = viewModel::cancelAnalyze,
            onEstimateUpdate = { updated -> viewModel.updateEstimate { updated } },
        )
    }

    editing?.let { editingState ->
        EditFoodSheet(
            state = editingState,
            aiEnabled = aiEnabled,
            onSave = viewModel::saveEdit,
            onReanalyze = viewModel::reanalyzeEdit,
            onDismiss = viewModel::dismissEdit,
        )
    }

    if (manualOpen) {
        ManualFoodSheet(
            onSave = viewModel::saveManual,
            onSaveAsPreset = viewModel::saveAsPreset,
            onDismiss = viewModel::dismissManual,
            prefill = manualPrefill,
        )
    }
}

@Composable
private fun FoodListContent(
    entries: List<FoodEntry>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    presets: List<MealPreset>,
    aiEnabled: Boolean,
    barcodeEnabled: Boolean,
    lookingUp: Boolean,
    onScanClick: () -> Unit,
    onAddClick: () -> Unit,
    onDescribeClick: () -> Unit,
    onManualClick: () -> Unit,
    onRowClick: (FoodEntry) -> Unit,
    onLogPreset: (MealPreset) -> Unit,
    onDeletePreset: (MealPreset) -> Unit,
    onRepeatEntry: (FoodEntry) -> Unit,
    onSaveEntryAsPreset: (FoodEntry) -> Unit,
    onDeleteEntry: (FoodEntry) -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val presetSavedMessage = stringResource(R.string.preset_saved)
    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            androidx.compose.foundation.layout.Column(
                horizontalAlignment = androidx.compose.ui.Alignment.End,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SmallFloatingActionButton(
                    onClick = onManualClick,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.food_add_manual_cd))
                }
                if (barcodeEnabled) {
                    SmallFloatingActionButton(
                        onClick = onScanClick,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        if (lookingUp) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Outlined.QrCodeScanner, contentDescription = stringResource(R.string.food_scan_barcode_cd))
                        }
                    }
                }
                if (aiEnabled) {
                    SmallFloatingActionButton(
                        onClick = onDescribeClick,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Icon(Icons.Outlined.Keyboard, contentDescription = stringResource(R.string.food_describe_cd))
                    }
                    SmallFloatingActionButton(
                        onClick = onAddClick,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Icon(Icons.Outlined.PhotoCamera, contentDescription = stringResource(R.string.food_analyze_photo))
                    }
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            QuickAddRow(
                presets = presets,
                onLog = onLogPreset,
                onDelete = onDeletePreset,
                modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
            )
            if (entries.isEmpty()) {
                Box(
                    Modifier.fillMaxSize().padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(if (aiEnabled) R.string.food_empty_ai else R.string.food_empty_manual),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                return@Column
            }
            val days = remember(entries, searchQuery) {
                groupByDay(filterFoodEntries(entries, searchQuery), ZoneId.systemDefault())
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 12.dp),
            ) {
                item(key = "search") { FoodSearchField(searchQuery, onSearchQueryChange) }
                if (days.isEmpty()) {
                    item(key = "no-results") {
                        Text(
                            stringResource(
                                R.string.food_search_no_results,
                                stringResource(R.string.common_quoted, searchQuery.trim()),
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 16.dp),
                        )
                    }
                }
                days.forEach { day ->
                    stickyHeader(key = "day-${day.date}") { DayHeader(day.date) }
                    items(day.entries, key = { it.id }) { entry ->
                        FoodRow(
                            entry,
                            onClick = { onRowClick(entry) },
                            onRepeat = { onRepeatEntry(entry) },
                            onSaveAsPreset = {
                                onSaveEntryAsPreset(entry)
                                scope.launch { snackbarHostState.showSnackbar(presetSavedMessage) }
                            },
                            onDelete = { onDeleteEntry(entry) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FoodSearchField(query: String, onQueryChange: (String) -> Unit) {
    val focusManager = LocalFocusManager.current
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        placeholder = { Text(stringResource(R.string.food_search_hint)) },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.food_search_clear_cd))
                }
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
    )
}

@Composable
private fun DayHeader(date: LocalDate) {
    val locale = LocalLocale.current.platformLocale
    val today = LocalDate.now()
    val label = when (date) {
        today -> stringResource(R.string.food_day_today)
        today.minusDays(1) -> stringResource(R.string.food_day_yesterday)
        else -> {
            val skeleton = if (date.year == today.year) "EEEMMMd" else "EEEMMMdy"
            DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale).format(date)
        }
    }
    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        Text(
            label,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp).semantics { heading() },
        )
    }
}

@Composable
private fun FoodRow(
    entry: FoodEntry,
    onClick: () -> Unit,
    onRepeat: () -> Unit,
    onSaveAsPreset: () -> Unit,
    onDelete: () -> Unit,
) {
    val zone = ZoneId.systemDefault()
    val formatter = DateTimeFormatter.ofPattern("HH:mm")
    val ts = formatter.format(Instant.ofEpochMilli(entry.timestampEpoch).atZone(zone))

    EntryCard(
        onClick = onClick,
        deleteTitle = stringResource(R.string.food_delete_title),
        deleteText = stringResource(R.string.food_delete_text, entry.itemName),
        onDelete = onDelete,
        modifier = Modifier.fillMaxWidth(),
        extraMenuItems = { closeMenu ->
            DropdownMenuItem(
                text = { Text(stringResource(R.string.food_repeat)) },
                leadingIcon = { Icon(Icons.Outlined.Replay, contentDescription = null) },
                onClick = { closeMenu(); onRepeat() },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.preset_save)) },
                leadingIcon = { Icon(Icons.Outlined.BookmarkAdd, contentDescription = null) },
                onClick = { closeMenu(); onSaveAsPreset() },
            )
        },
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(entry.itemName, style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.food_macros_line, energyInt(entry.kcal), entry.proteinG.toInt(), entry.carbsG.toInt(), entry.fatG.toInt(), energyUnit()),
                style = MaterialTheme.typography.bodyMedium,
            )
            val edited = entry.lastModifiedEpoch > entry.timestampEpoch
            Text(
                if (edited) stringResource(R.string.common_edited, ts) else ts,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (entry.comment.isNotBlank()) {
                Text(
                    stringResource(R.string.common_quoted, entry.comment),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
