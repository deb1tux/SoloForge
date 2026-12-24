package com.kbul.spicycrab.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.kbul.spicycrab.MainActivity
import com.kbul.spicycrab.R
import com.kbul.spicycrab.data.db.AppDatabase
import com.kbul.spicycrab.data.db.dao.FoodEntryDao
import com.kbul.spicycrab.data.db.dao.WorkoutSessionDao
import com.kbul.spicycrab.data.prefs.SettingsRepo
import com.kbul.spicycrab.domain.nutrition.GoalStatus
import com.kbul.spicycrab.domain.nutrition.NutritionToday
import com.kbul.spicycrab.domain.nutrition.dayBounds
import com.kbul.spicycrab.domain.nutrition.goalStatus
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

/** Calories eaten today next to a ring. */
@AndroidEntryPoint
class CaloriesRingWidget : NutritionWidget()

/** What is left of today's calories, large. */
@AndroidEntryPoint
class CaloriesLeftWidget : NutritionWidget()

/** Calories eaten today on a card that fills up. */
@AndroidEntryPoint
class CaloriesFillWidget : NutritionWidget()

/** Today's calories and macros as bars. */
@AndroidEntryPoint
class MacrosWidget : NutritionWidget()

/**
 * Data changes repaint through [NutritionWidgets.start]; the provider's 30-minute update is only
 * there to start a new day at zero while the app is not running.
 */
abstract class NutritionWidget : AppWidgetProvider() {

    @Inject lateinit var widgets: NutritionWidgets

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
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
        val placed = RENDERERS.mapKeys { (widget, _) -> manager.getAppWidgetIds(ComponentName(context, widget)) }
            .filterKeys { it.isNotEmpty() }
        if (placed.isEmpty()) return@withLock

        val now = System.currentTimeMillis()
        val (start, end) = dayBounds(now, ZoneId.systemDefault())
        val current = settings.current()
        val today = nutritionToday(
            foodDao.getBetween(start, end), workoutDao.getBetween(start, end), current.goals, now,
        )

        placed.forEach { (ids, render) -> manager.updateAppWidget(ids, render(context, today, current.energyUnitKj)) }
    }

    private companion object {
        val RENDERERS = mapOf(
            CaloriesRingWidget::class.java to ::ringViews,
            CaloriesLeftWidget::class.java to ::leftViews,
            CaloriesFillWidget::class.java to ::fillViews,
            MacrosWidget::class.java to ::macrosViews,
        )
    }
}

internal fun ringViews(context: Context, today: NutritionToday, kj: Boolean): RemoteViews =
    RemoteViews(context.packageName, R.layout.widget_calories_ring).apply {
        bindCommon(context, today, kj)
        setTextViewText(R.id.widget_energy, formatNumber(context, energyInt(today.kcal, kj)))
        setTextViewText(R.id.widget_unit, energyUnit(context, kj))
        val ring = when (goalStatus(today.kcal, today.kcalBudget.toDouble())) {
            GoalStatus.UNDER -> R.drawable.widget_ring
            GoalStatus.NEAR -> R.drawable.widget_ring_near
            GoalStatus.OVER -> R.drawable.widget_ring_over
        }
        setImageViewResource(R.id.widget_ring, ring)
        // Never 0: a cached ring can carry the last fill in its layers, and setting an unchanged 0 would not clear it.
        val level = progress(today.kcal, today.kcalBudget) * MAX_IMAGE_LEVEL / PROGRESS_MAX
        setInt(R.id.widget_ring, "setImageLevel", level.coerceAtLeast(1))
        val percent = NumberFormat.getPercentInstance(context.resources.configuration.locales[0])
        setTextViewText(R.id.widget_percent, if (today.kcalBudget > 0) percent.format(today.kcal / today.kcalBudget) else "")
    }

internal fun leftViews(context: Context, today: NutritionToday, kj: Boolean): RemoteViews =
    RemoteViews(context.packageName, R.layout.widget_calories_left).apply {
        bindCommon(context, today, kj)
        bindEnergyBar(today)
        val eaten = formatNumber(context, energyInt(today.kcal, kj))
        val goal = formatNumber(context, energyInt(today.kcalBudget, kj))
        setTextViewText(R.id.widget_energy, "$eaten / $goal ${energyUnit(context, kj)}")
    }

internal fun fillViews(context: Context, today: NutritionToday, kj: Boolean): RemoteViews =
    RemoteViews(context.packageName, R.layout.widget_calories_fill).apply {
        bindCommon(context, today, kj)
        bindEnergyBar(today)
        setTextViewText(R.id.widget_energy, energyWithUnit(context, today, kj))
    }

internal fun macrosViews(context: Context, today: NutritionToday, kj: Boolean): RemoteViews =
    RemoteViews(context.packageName, R.layout.widget_macros).apply {
        bindCommon(context, today, kj)
        bindEnergyBar(today)
        setTextViewText(R.id.widget_energy, energyWithUnit(context, today, kj))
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

/** A RemoteViews bar can't be recoloured below Android 12, so each colour is its own bar. */
private fun RemoteViews.bindEnergyBar(today: NutritionToday) {
    val status = goalStatus(today.kcal, today.kcalBudget.toDouble())
    ENERGY_BARS.forEach { (barStatus, id) ->
        setViewVisibility(id, if (barStatus == status) View.VISIBLE else View.GONE)
    }
    setProgressBar(ENERGY_BARS.getValue(status), PROGRESS_MAX, progress(today.kcal, today.kcalBudget), false)
}

/** The amount left and the tap target, which every nutrition widget has. */
private fun RemoteViews.bindCommon(context: Context, today: NutritionToday, kj: Boolean) {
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

private fun progress(current: Double, goal: Int): Int =
    if (goal <= 0) 0 else (current / goal * PROGRESS_MAX).toInt().coerceIn(0, PROGRESS_MAX)

private fun formatNumber(context: Context, value: Int): String =
    NumberFormat.getIntegerInstance(context.resources.configuration.locales[0]).format(value)

private fun energyWithUnit(context: Context, today: NutritionToday, kj: Boolean): String =
    "${formatNumber(context, energyInt(today.kcal, kj))} ${energyUnit(context, kj)}"

private fun energyUnit(context: Context, kj: Boolean): String =
    context.getString(if (kj) R.string.unit_kj else R.string.unit_kcal)

private val ENERGY_BARS = mapOf(
    GoalStatus.UNDER to R.id.widget_energy_bar,
    GoalStatus.NEAR to R.id.widget_energy_bar_near,
    GoalStatus.OVER to R.id.widget_energy_bar_over,
)
private const val PROGRESS_MAX = 1000
private const val MAX_IMAGE_LEVEL = 10_000
