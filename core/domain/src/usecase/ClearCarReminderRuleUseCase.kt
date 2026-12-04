package ru.haykor.carmanager.core.domain.usecase

import dev.zacsweers.metro.Inject
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.error.ReminderRuleError
import ru.haykor.carmanager.core.domain.repository.ReminderRuleRepository
import ru.haykor.carmanager.core.result.EmptyResult
import ru.haykor.carmanager.core.result.mapError

@Inject
class ClearCarReminderRuleUseCase(private val repo: ReminderRuleRepository) {

    suspend operator fun invoke(carId: CarId, categoryId: ServiceCategoryId): EmptyResult<ReminderRuleError> =
        repo.clearCarRule(carId, categoryId).mapError { ReminderRuleError.Data(it) }
}
