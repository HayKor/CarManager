package ru.haykor.carmanager.core.domain.usecase

import dev.zacsweers.metro.Inject
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.error.ReminderRuleError
import ru.haykor.carmanager.core.domain.repository.ReminderRuleRepository
import ru.haykor.carmanager.core.result.DataResult
import ru.haykor.carmanager.core.result.EmptyResult
import ru.haykor.carmanager.core.result.mapError

sealed interface ReminderRuleTarget {
    data class Category(val categoryId: ServiceCategoryId) : ReminderRuleTarget

    data class Car(val carId: CarId, val categoryId: ServiceCategoryId) : ReminderRuleTarget
}

@Inject
class SaveReminderRuleUseCase(private val repo: ReminderRuleRepository) {

    suspend operator fun invoke(
        target: ReminderRuleTarget,
        intervalKm: Long?,
        intervalMonths: Int?,
        enabled: Boolean
    ): EmptyResult<ReminderRuleError> {
        if (enabled && intervalKm == null && intervalMonths == null) {
            return DataResult.Failure(ReminderRuleError.AtLeastOneIntervalRequired)
        }
        if (intervalKm != null && intervalKm !in 1..MAX_INTERVAL_KM) {
            return DataResult.Failure(ReminderRuleError.InvalidInterval)
        }
        if (intervalMonths != null && intervalMonths !in 1..MAX_INTERVAL_MONTHS) {
            return DataResult.Failure(ReminderRuleError.InvalidInterval)
        }

        val saved: EmptyResult<DataError> = when (target) {
            is ReminderRuleTarget.Category -> repo.setCategoryRule(
                categoryId = target.categoryId,
                intervalKm = intervalKm,
                intervalMonths = intervalMonths,
                enabled = enabled
            )

            is ReminderRuleTarget.Car -> repo.setCarRule(
                carId = target.carId,
                categoryId = target.categoryId,
                intervalKm = intervalKm,
                intervalMonths = intervalMonths,
                enabled = enabled
            )
        }
        return saved.mapError { ReminderRuleError.Data(it) }
    }

    private companion object {
        const val MAX_INTERVAL_KM = 9_999_999L
        const val MAX_INTERVAL_MONTHS = 120
    }
}
