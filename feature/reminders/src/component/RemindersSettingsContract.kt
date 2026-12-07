package ru.haykor.carmanager.feature.reminders.component

import androidx.compose.runtime.Stable
import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import kotlinx.coroutines.flow.Flow
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.error.ReminderRuleError
import ru.haykor.carmanager.core.domain.model.DistanceUnit
import ru.haykor.carmanager.core.domain.model.ReminderRule
import ru.haykor.carmanager.core.domain.model.ServiceCategory

@Stable
data class RemindersSettingsState(
    val isLoading: Boolean = true,
    val rows: List<CategoryRuleRow> = emptyList(),
    val editor: ReminderRuleEditorState? = null,
    val distanceUnit: DistanceUnit = DistanceUnit.DEFAULT
)

@Stable
data class CategoryRuleRow(
    val category: ServiceCategory,
    val observedRule: ReminderRule?,
    val pendingSave: PendingCategoryRuleSave? = null
) {
    val rule: ReminderRule?
        get() = pendingSave?.rule ?: observedRule
}

@Stable
data class PendingCategoryRuleSave(val rule: ReminderRule, val isPersisted: Boolean = false)

sealed interface RemindersSettingsIntent {
    data object BackClicked : RemindersSettingsIntent
    data class Toggled(val categoryId: ServiceCategoryId, val enabled: Boolean) : RemindersSettingsIntent
    data class EditClicked(val categoryId: ServiceCategoryId) : RemindersSettingsIntent
    data class IntervalKmChanged(val value: String) : RemindersSettingsIntent
    data class IntervalMonthsChanged(val value: String) : RemindersSettingsIntent
    data object SaveClicked : RemindersSettingsIntent
    data object EditorDismissed : RemindersSettingsIntent

    /** POST_NOTIFICATIONS launcher result; refreshes the immediate reminder check. */
    data object NotificationPermissionResult : RemindersSettingsIntent
}

sealed interface RemindersSettingsEvent {
    data object RuleEnabled : RemindersSettingsEvent
    data class SaveFailed(val error: ReminderRuleError) : RemindersSettingsEvent
}

/** Result of planning a switch toggle: either persist it or ask for intervals first. */
sealed interface ReminderTogglePlan {
    data class Save(
        val categoryId: ServiceCategoryId,
        val intervalKm: Long?,
        val intervalMonths: Int?,
        val enabled: Boolean
    ) : ReminderTogglePlan

    data class Edit(val categoryId: ServiceCategoryId) : ReminderTogglePlan
}

sealed interface RemindersSettingsMutation {
    data class RowsLoaded(val rows: List<CategoryRuleRow>) : RemindersSettingsMutation
    data class EditorOpened(val editor: ReminderRuleEditorState) : RemindersSettingsMutation
    data object EditorDismissed : RemindersSettingsMutation
    data class IntervalKmChanged(val value: String) : RemindersSettingsMutation
    data class IntervalMonthsChanged(val value: String) : RemindersSettingsMutation
    data class SaveStarted(val rule: ReminderRule) : RemindersSettingsMutation
    data class SaveSucceeded(val categoryId: ServiceCategoryId) : RemindersSettingsMutation
    data class SaveFailed(val categoryId: ServiceCategoryId, val error: ReminderRuleError) : RemindersSettingsMutation
    data class DistanceUnitChanged(val unit: DistanceUnit) : RemindersSettingsMutation
}

object RemindersSettingsReducer {

    fun reduce(state: RemindersSettingsState, mutation: RemindersSettingsMutation): RemindersSettingsState =
        when (mutation) {
            is RemindersSettingsMutation.RowsLoaded -> {
                // Room may emit before or after the write returns. Only drop the optimistic rule once both agree.
                val rows = mutation.rows.map { loaded ->
                    val pending = state.rows.firstOrNull { it.category.id == loaded.category.id }?.pendingSave
                    if (pending == null || (pending.isPersisted && pending.rule == loaded.observedRule)) {
                        loaded
                    } else {
                        loaded.copy(pendingSave = pending)
                    }
                }
                state.copy(isLoading = false, rows = rows)
            }

            is RemindersSettingsMutation.EditorOpened -> {
                state.copy(editor = mutation.editor)
            }

            RemindersSettingsMutation.EditorDismissed -> {
                state.copy(editor = null)
            }

            is RemindersSettingsMutation.IntervalKmChanged -> {
                state.copy(editor = state.editor?.copy(intervalKm = mutation.value))
            }

            is RemindersSettingsMutation.IntervalMonthsChanged -> {
                state.copy(editor = state.editor?.copy(intervalMonths = mutation.value))
            }

            is RemindersSettingsMutation.SaveStarted -> {
                val categoryId = mutation.rule.categoryId
                state.updateRow(categoryId) { row ->
                    row.copy(pendingSave = PendingCategoryRuleSave(mutation.rule))
                }.copy(editor = state.editorFor(categoryId) { it.copy(isSaving = true, error = null) })
            }

            is RemindersSettingsMutation.SaveSucceeded -> {
                state.updateRow(mutation.categoryId) { row ->
                    val pending = row.pendingSave
                    row.copy(
                        pendingSave = if (pending?.rule == row.observedRule) null else pending?.copy(isPersisted = true)
                    )
                }.copy(editor = state.editorFor(mutation.categoryId) { null })
            }

            is RemindersSettingsMutation.SaveFailed -> {
                state.updateRow(mutation.categoryId) { row ->
                    row.copy(pendingSave = null)
                }.copy(
                    editor = state.editorFor(mutation.categoryId) {
                        it.copy(isSaving = false, error = mutation.error)
                    }
                )
            }

            is RemindersSettingsMutation.DistanceUnitChanged -> {
                state.copy(distanceUnit = mutation.unit)
            }
        }

    private inline fun RemindersSettingsState.updateRow(
        categoryId: ServiceCategoryId,
        update: (CategoryRuleRow) -> CategoryRuleRow
    ) = copy(rows = rows.map { row -> if (row.category.id == categoryId) update(row) else row })

    private inline fun RemindersSettingsState.editorFor(
        categoryId: ServiceCategoryId,
        update: (ReminderRuleEditorState) -> ReminderRuleEditorState?
    ) = if (editor?.categoryId == categoryId) update(editor) else editor

    fun togglePlan(row: CategoryRuleRow, enabled: Boolean): ReminderTogglePlan {
        val rule = row.rule
        val hasIntervals = rule?.intervalKm != null || rule?.intervalMonths != null
        return if (enabled && !hasIntervals) {
            ReminderTogglePlan.Edit(row.category.id)
        } else {
            ReminderTogglePlan.Save(
                categoryId = row.category.id,
                intervalKm = rule?.intervalKm,
                intervalMonths = rule?.intervalMonths,
                enabled = enabled
            )
        }
    }
}

interface RemindersSettingsComponent {
    val state: Value<RemindersSettingsState>
    val events: Flow<RemindersSettingsEvent>

    fun accept(intent: RemindersSettingsIntent)

    fun interface Factory {
        fun create(ctx: ComponentContext, onBack: () -> Unit): RemindersSettingsComponent
    }
}
