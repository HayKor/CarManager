package ru.haykor.carmanager.core.domain.error

import ru.haykor.carmanager.core.result.AppError

sealed interface CategoryError : AppError {
    data object NameRequired : CategoryError
    data class NameTooLong(val maxLength: Int) : CategoryError
    data object DuplicateName : CategoryError
    data object InUse : CategoryError
    data object LastCategory : CategoryError
    data class Data(val error: DataError) : CategoryError
}
