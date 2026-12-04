package ru.haykor.carmanager.core.domain.error

import ru.haykor.carmanager.core.result.AppError

sealed interface ReminderRuleError : AppError {
    data object AtLeastOneIntervalRequired : ReminderRuleError
    data object InvalidInterval : ReminderRuleError
    data class Data(val error: DataError) : ReminderRuleError
}
