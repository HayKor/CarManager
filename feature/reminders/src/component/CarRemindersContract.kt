package ru.haykor.carmanager.feature.reminders.component

import androidx.compose.runtime.Stable
import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import kotlinx.coroutines.flow.Flow
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.error.ReminderRuleError
import ru.haykor.carmanager.core.domain.model.DistanceUnit
import ru.haykor.carmanager.core.domain.model.ReminderRule
import ru.haykor.carmanager.core.domain.model.ServiceCategory

@Stable
data class CarRemindersState(
    val carTitle: String = "",
    val rows: List<CarRuleRow> = emptyList(),
    val editor: CarRuleEditorState? = null,
    val isSaving: Boolean = false,
    val distanceUnit: DistanceUnit = DistanceUnit.DEFAULT
)

@Stable
data class CarRuleRow(val category: ServiceCategory, val mode: RuleMode, val effectiveRule: ReminderRule?)

enum class RuleMode { DEFAULT, CUSTOM, OFF }

@Stable
data class CarRuleEditorState(
    val categoryId: ServiceCategoryId,
    val categoryName: String,
    val mode: RuleMode,
    val intervalKm: String = "",
    val intervalMonths: String = "",
    val carRule: ReminderRule? = null,
    val defaultRule: ReminderRule? = null,
    val error: ReminderRuleError? = null
)

/** Parses the fields as typed; range validation stays in [ru.haykor.carmanager.core.domain.usecase.SaveReminderRuleUseCase]. */
fun CarRuleEditorState.toIntervalInputs(): ReminderIntervalInputs = parseIntervalInputs(intervalKm, intervalMonths)

sealed interface CarRemindersIntent {
    data object BackClicked : CarRemindersIntent
    data class RowClicked(val categoryId: ServiceCategoryId) : CarRemindersIntent
    data class ModeChanged(val mode: RuleMode) : CarRemindersIntent
    data class IntervalKmChanged(val value: String) : CarRemindersIntent
    data class IntervalMonthsChanged(val value: String) : CarRemindersIntent
    data object SaveClicked : CarRemindersIntent
    data object EditorDismissed : CarRemindersIntent

    /** POST_NOTIFICATIONS launcher result; refreshes the immediate reminder check. */
    data object NotificationPermissionResult : CarRemindersIntent
}

sealed interface CarRemindersEvent {
    data class SaveFailed(val error: ReminderRuleError) : CarRemindersEvent
}

sealed interface CarRemindersMutation {
    data class DataLoaded(val carTitle: String, val rows: List<CarRuleRow>) : CarRemindersMutation
    data class EditorOpened(val editor: CarRuleEditorState) : CarRemindersMutation
    data object EditorDismissed : CarRemindersMutation
    data class ModeChanged(val mode: RuleMode) : CarRemindersMutation
    data class IntervalKmChanged(val value: String) : CarRemindersMutation
    data class IntervalMonthsChanged(val value: String) : CarRemindersMutation
    data object SaveStarted : CarRemindersMutation
    data object SaveSucceeded : CarRemindersMutation
    data class SaveFailed(val error: ReminderRuleError) : CarRemindersMutation
    data class DistanceUnitChanged(val unit: DistanceUnit) : CarRemindersMutation
}

sealed interface CarRuleSavePlan {
    data class Clear(val categoryId: ServiceCategoryId) : CarRuleSavePlan

    data class Invalid(val error: ReminderRuleError) : CarRuleSavePlan

    data class Save(
        val categoryId: ServiceCategoryId,
        val intervalKm: Long?,
        val intervalMonths: Int?,
        val enabled: Boolean
    ) : CarRuleSavePlan
}

object CarRemindersReducer {

    fun rows(categories: List<ServiceCategory>, rules: List<ReminderRule>, carId: CarId): List<CarRuleRow> {
        val categoryRules = rules.filter { it.carId == null }.associateBy { it.categoryId }
        val carRules = rules.filter { it.carId == carId }.associateBy { it.categoryId }
        return categories.map { category ->
            val carRule = carRules[category.id]
            val mode = when {
                carRule == null -> RuleMode.DEFAULT
                carRule.enabled -> RuleMode.CUSTOM
                else -> RuleMode.OFF
            }
            CarRuleRow(
                category = category,
                mode = mode,
                effectiveRule = when (mode) {
                    RuleMode.DEFAULT -> categoryRules[category.id]
                    RuleMode.CUSTOM -> carRule
                    RuleMode.OFF -> null
                }
            )
        }
    }

    fun editorFor(row: CarRuleRow, carRule: ReminderRule?, defaultRule: ReminderRule?): CarRuleEditorState {
        val shownRule = when (row.mode) {
            RuleMode.DEFAULT -> defaultRule
            RuleMode.CUSTOM, RuleMode.OFF -> carRule
        }
        return CarRuleEditorState(
            categoryId = row.category.id,
            categoryName = row.category.name,
            mode = row.mode,
            intervalKm = shownRule?.intervalKm?.toString().orEmpty(),
            intervalMonths = shownRule?.intervalMonths?.toString().orEmpty(),
            carRule = carRule,
            defaultRule = defaultRule
        )
    }

    fun reduce(state: CarRemindersState, mutation: CarRemindersMutation): CarRemindersState = when (mutation) {
        is CarRemindersMutation.DataLoaded -> {
            state.copy(carTitle = mutation.carTitle, rows = mutation.rows)
        }

        is CarRemindersMutation.EditorOpened -> {
            state.copy(editor = mutation.editor)
        }

        CarRemindersMutation.EditorDismissed -> {
            state.copy(editor = null)
        }

        is CarRemindersMutation.ModeChanged -> {
            val editor = state.editor
            if (editor == null) {
                state
            } else {
                val prefillFromDefault = mutation.mode == RuleMode.CUSTOM && editor.carRule == null
                state.copy(
                    editor = editor.copy(
                        mode = mutation.mode,
                        intervalKm =
                            if (prefillFromDefault) {
                                editor.defaultRule?.intervalKm?.toString().orEmpty()
                            } else {
                                editor.intervalKm
                            },
                        intervalMonths =
                            if (prefillFromDefault) {
                                editor.defaultRule?.intervalMonths?.toString().orEmpty()
                            } else {
                                editor.intervalMonths
                            },
                        error = null
                    )
                )
            }
        }

        is CarRemindersMutation.IntervalKmChanged -> {
            state.copy(editor = state.editor?.copy(intervalKm = mutation.value))
        }

        is CarRemindersMutation.IntervalMonthsChanged -> {
            state.copy(editor = state.editor?.copy(intervalMonths = mutation.value))
        }

        CarRemindersMutation.SaveStarted -> {
            state.copy(isSaving = true, editor = state.editor?.copy(error = null))
        }

        CarRemindersMutation.SaveSucceeded -> {
            state.copy(isSaving = false, editor = null)
        }

        is CarRemindersMutation.SaveFailed -> {
            state.copy(isSaving = false, editor = state.editor?.copy(error = mutation.error))
        }

        is CarRemindersMutation.DistanceUnitChanged -> {
            state.copy(distanceUnit = mutation.unit)
        }
    }

    fun savePlan(editor: CarRuleEditorState): CarRuleSavePlan = when (editor.mode) {
        RuleMode.DEFAULT -> {
            CarRuleSavePlan.Clear(editor.categoryId)
        }

        RuleMode.OFF -> {
            CarRuleSavePlan.Save(
                categoryId = editor.categoryId,
                intervalKm = editor.carRule?.intervalKm,
                intervalMonths = editor.carRule?.intervalMonths,
                enabled = false
            )
        }

        RuleMode.CUSTOM -> {
            val inputs = editor.toIntervalInputs()
            inputs.parseError?.let { error ->
                return CarRuleSavePlan.Invalid(error)
            }
            CarRuleSavePlan.Save(
                categoryId = editor.categoryId,
                intervalKm = inputs.km,
                intervalMonths = inputs.months,
                enabled = true
            )
        }
    }
}

interface CarRemindersComponent {
    val state: Value<CarRemindersState>
    val events: Flow<CarRemindersEvent>

    fun accept(intent: CarRemindersIntent)

    fun interface Factory {
        fun create(ctx: ComponentContext, carId: CarId, onBack: () -> Unit): CarRemindersComponent
    }
}
