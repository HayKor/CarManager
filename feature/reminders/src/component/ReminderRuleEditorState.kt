package ru.haykor.carmanager.feature.reminders.component

import androidx.compose.runtime.Stable
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.error.ReminderRuleError

@Stable
data class ReminderRuleEditorState(
    val categoryId: ServiceCategoryId,
    val categoryName: String,
    val enabledOnSave: Boolean,
    val intervalKm: String = "",
    val intervalMonths: String = "",
    val isSaving: Boolean = false,
    val error: ReminderRuleError? = null
)

data class ReminderIntervalInputs(
    val km: Long?,
    val months: Int?,
    /** Set when a non-empty field is not a number, so the editor can show a parse error instead of "required". */
    val parseError: ReminderRuleError? = null
)

/** Parses the fields as typed; range validation stays in [ru.haykor.carmanager.core.domain.usecase.SaveReminderRuleUseCase]. */
fun ReminderRuleEditorState.toIntervalInputs(): ReminderIntervalInputs = parseIntervalInputs(intervalKm, intervalMonths)

internal fun parseIntervalInputs(intervalKm: String, intervalMonths: String): ReminderIntervalInputs {
    val kmText = intervalKm.trim()
    val monthsText = intervalMonths.trim()
    val km = kmText.takeIf(String::isNotEmpty)?.toLongOrNull()
    val months = monthsText.takeIf(String::isNotEmpty)?.toIntOrNull()
    val unparseable = (kmText.isNotEmpty() && km == null) || (monthsText.isNotEmpty() && months == null)
    return ReminderIntervalInputs(
        km = km,
        months = months,
        parseError = if (unparseable) ReminderRuleError.InvalidInterval else null
    )
}
