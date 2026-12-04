package ru.haykor.carmanager.feature.reminders.component

import androidx.compose.runtime.Stable
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.error.ReminderRuleError

@Stable
data class ReminderRuleEditorState(
    val categoryId: ServiceCategoryId,
    val categoryName: String,
    val intervalKm: String = "",
    val intervalMonths: String = "",
    val error: ReminderRuleError? = null
)

data class ReminderIntervalInputs(val km: Long?, val months: Int?)

/** Parses the fields as typed; range validation stays in [ru.haykor.carmanager.core.domain.usecase.SaveReminderRuleUseCase]. */
fun ReminderRuleEditorState.toIntervalInputs(): ReminderIntervalInputs = parseIntervalInputs(intervalKm, intervalMonths)

internal fun parseIntervalInputs(intervalKm: String, intervalMonths: String) = ReminderIntervalInputs(
    km = intervalKm.trim().takeIf(String::isNotEmpty)?.toLongOrNull(),
    months = intervalMonths.trim().takeIf(String::isNotEmpty)?.toIntOrNull()
)
