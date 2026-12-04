package ru.haykor.carmanager.feature.reminders.component

import androidx.compose.runtime.Stable
import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import kotlinx.coroutines.flow.Flow
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.error.ReminderRuleError
import ru.haykor.carmanager.core.domain.model.ReminderRule
import ru.haykor.carmanager.core.domain.model.ServiceCategory

@Stable
data class RemindersSettingsState(
    val isLoading: Boolean = true,
    val rows: List<CategoryRuleRow> = emptyList(),
    val editor: ReminderRuleEditorState? = null,
    val isSaving: Boolean = false
)

@Stable
data class CategoryRuleRow(val category: ServiceCategory, val rule: ReminderRule?)

sealed interface RemindersSettingsIntent {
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
    data object SaveStarted : RemindersSettingsMutation
    data object SaveSucceeded : RemindersSettingsMutation
    data class SaveFailed(val error: ReminderRuleError) : RemindersSettingsMutation
}

object RemindersSettingsReducer {

    fun reduce(state: RemindersSettingsState, mutation: RemindersSettingsMutation): RemindersSettingsState =
        when (mutation) {
            is RemindersSettingsMutation.RowsLoaded -> {
                state.copy(isLoading = false, rows = mutation.rows)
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

            RemindersSettingsMutation.SaveStarted -> {
                state.copy(isSaving = true, editor = state.editor?.copy(error = null))
            }

            RemindersSettingsMutation.SaveSucceeded -> {
                state.copy(isSaving = false, editor = null)
            }

            is RemindersSettingsMutation.SaveFailed -> {
                state.copy(isSaving = false, editor = state.editor?.copy(error = mutation.error))
            }
        }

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
        fun create(ctx: ComponentContext): RemindersSettingsComponent
    }
}
