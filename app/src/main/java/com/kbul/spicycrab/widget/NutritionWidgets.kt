package com.kbul.spicycrab.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import com.kbul.spicycrab.MainActivity
import com.kbul.spicycrab.R
import com.kbul.spicycrab.data.db.AppDatabase
import com.kbul.spicycrab.data.db.dao.FoodEntryDao
import com.kbul.spicycrab.data.db.dao.WorkoutSessionDao
import com.kbul.spicycrab.data.prefs.SettingsRepo
import com.kbul.spicycrab.domain.nutrition.NutritionToday
import com.kbul.spicycrab.domain.nutrition.dayBounds
import com.kbul.spicycrab.domain.nutrition.nutritionToday
import com.kbul.spicycrab.ui.common.energyInt
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.NumberFormat
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** Today's calories as a ring. */
@AndroidEntryPoint
class CaloriesWidget : NutritionWidget()

/** Today's calories and macros as bars. */
@AndroidEntryPoint
class MacrosWidget : NutritionWidget()

/**
 * Data changes repaint through [NutritionWidgets.start]; the provider's 30-minute update is only
 * there to start a new day at zero while the app is not running.
 */
abstract class NutritionWidget : AppWidgetProvider() {

    @Inject lateinit var widgets: NutritionWidgets

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refresh()

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        refresh()

    private fun refresh() {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                widgets.refresh()
            } finally {
                pending.finish()
            }
        }
    }
}

@Singleton
class NutritionWidgets @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val db: AppDatabase,
    private val foodDao: FoodEntryDao,
    private val workoutDao: WorkoutSessionDao,
    private val settings: SettingsRepo,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    fun start() {
        scope.launch {
            merge(db.invalidationTracker.createFlow("food_entries", "workout_sessions"), settings.settings)
                .conflate()
                .collect { refresh() }
        }
    }

    /** Reads and paints under one lock, so a slower older read can't overwrite a newer one. */
    suspend fun refresh() = mutex.withLock {
        // Null on devices without home-screen widgets.
        val manager: AppWidgetManager = AppWidgetManager.getInstance(context) ?: return@withLock
        val calorieIds = manager.getAppWidgetIds(ComponentName(context, CaloriesWidget::class.java))
        val macroIds = manager.getAppWidgetIds(ComponentName(context, MacrosWidget::class.java))
        if (calorieIds.isEmpty() && macroIds.isEmpty()) return@withLock

        val now = System.currentTimeMillis()
        val (start, end) = dayBounds(now, ZoneId.systemDefault())
        val current = settings.current()
        val today = nutritionToday(
            foodDao.getBetween(start, end), workoutDao.getBetween(start, end), current.goals, now,
        )

        calorieIds.forEach { id ->
            manager.updateAppWidget(id, caloriesViews(context, today, current.energyUnitKj, manager.getAppWidgetOptions(id)))
        }
        if (macroIds.isNotEmpty()) {
            manager.updateAppWidget(macroIds, macrosViews(context, today, current.energyUnitKj))
        }
    }
}

/** The launcher picks between the two orientations; each gets the ring that fits its cell. */
internal fun caloriesViews(context: Context, today: NutritionToday, kj: Boolean, options: Bundle): RemoteViews {
    fun views(widthKey: String, heightKey: String): RemoteViews {
        val fits = options.getInt(widthKey) >= LARGE_RING_MIN_WIDTH_DP && options.getInt(heightKey) >= LARGE_RING_MIN_HEIGHT_DP
        return RemoteViews(context.packageName, if (fits) R.layout.widget_calories else R.layout.widget_calories_small).apply {
            bindEnergy(context, today, kj)
            setTextViewText(R.id.widget_energy, formatNumber(context, energyInt(today.kcal, kj)))
            setTextViewText(R.id.widget_unit, energyUnit(context, kj))
        }
    }
    return RemoteViews(
        views(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT),
        views(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT),
    )
}

internal fun macrosViews(context: Context, today: NutritionToday, kj: Boolean): RemoteViews =
    RemoteViews(context.packageName, R.layout.widget_macros).apply {
        bindEnergy(context, today, kj)
        setTextViewText(R.id.widget_energy, "${formatNumber(context, energyInt(today.kcal, kj))} ${energyUnit(context, kj)}")
        // The launcher resolves the layout's own strings in the system language, not the app's.
        fun macro(labelId: Int, label: Int, textId: Int, barId: Int, grams: Double, goal: Int) {
            setTextViewText(labelId, context.getString(label))
            setTextViewText(textId, context.getString(R.string.widget_grams_of, grams.toInt(), goal))
            setProgressBar(barId, PROGRESS_MAX, progress(grams, goal), false)
        }
        macro(
            R.id.widget_protein_label, R.string.widget_protein, R.id.widget_protein, R.id.widget_protein_bar,
            today.proteinG, today.goals.proteinG,
        )
        macro(
            R.id.widget_carbs_label, R.string.widget_carbs, R.id.widget_carbs, R.id.widget_carbs_bar,
            today.carbsG, today.goals.carbsG,
        )
        macro(
            R.id.widget_fat_label, R.string.widget_fat, R.id.widget_fat, R.id.widget_fat_bar,
            today.fatG, today.goals.fatG,
        )
    }

private fun RemoteViews.bindEnergy(context: Context, today: NutritionToday, kj: Boolean) {
    setProgressBar(R.id.widget_energy_bar, PROGRESS_MAX, progress(today.kcal, today.kcalBudget), false)
    // From the rounded numbers, so eaten and left always add up to the goal the app shows.
    val left = energyInt(today.kcalBudget, kj) - energyInt(today.kcal, kj)
    setTextViewText(
        R.id.widget_left,
        if (left >= 0) context.getString(R.string.widget_left, formatNumber(context, left))
        else context.getString(R.string.widget_over, formatNumber(context, -left)),
    )
    setViewVisibility(R.id.widget_left, if (today.kcalBudget > 0) View.VISIBLE else View.INVISIBLE)
    setOnClickPendingIntent(
        R.id.widget_root,
        PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        ),
    )
}

internal fun progress(current: Double, goal: Int): Int =
    if (goal <= 0) 0 else (current / goal * PROGRESS_MAX).toInt().coerceIn(0, PROGRESS_MAX)

private fun formatNumber(context: Context, value: Int): String =
    NumberFormat.getIntegerInstance(context.resources.configuration.locales[0]).format(value)

private fun energyUnit(context: Context, kj: Boolean): String =
    context.getString(if (kj) R.string.unit_kj else R.string.unit_kcal)

internal const val PROGRESS_MAX = 1000
private const val LARGE_RING_MIN_WIDTH_DP = 124
private const val LARGE_RING_MIN_HEIGHT_DP = 148
