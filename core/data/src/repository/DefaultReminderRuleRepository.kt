package ru.haykor.carmanager.core.data.repository

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import ru.haykor.carmanager.core.data.local.dao.ReminderRuleDao
import ru.haykor.carmanager.core.data.local.entity.reminder.ReminderCarRuleEntity
import ru.haykor.carmanager.core.data.local.entity.reminder.ReminderCategoryRuleEntity
import ru.haykor.carmanager.core.data.mapper.toDomain
import ru.haykor.carmanager.core.data.safeCall
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.model.ReminderRule
import ru.haykor.carmanager.core.domain.repository.ReminderRuleRepository
import ru.haykor.carmanager.core.result.EmptyResult

@Inject
@ContributesBinding(AppScope::class)
class DefaultReminderRuleRepository(private val ruleDao: ReminderRuleDao) : ReminderRuleRepository {

    override fun observeRules(): Flow<List<ReminderRule>> = combine(
        ruleDao.observeCategoryRules(),
        ruleDao.observeCarRules()
    ) { categoryRules, carRules ->
        categoryRules.map { it.toDomain() } + carRules.map { it.toDomain() }
    }

    override suspend fun setCategoryRule(
        categoryId: ServiceCategoryId,
        intervalKm: Long?,
        intervalMonths: Int?,
        enabled: Boolean
    ): EmptyResult<DataError> = safeCall {
        ruleDao.upsertCategoryRule(
            ReminderCategoryRuleEntity(
                categoryId = categoryId,
                intervalKm = intervalKm,
                intervalMonths = intervalMonths,
                enabled = enabled
            )
        )
    }

    override suspend fun setCarRule(
        carId: CarId,
        categoryId: ServiceCategoryId,
        intervalKm: Long?,
        intervalMonths: Int?,
        enabled: Boolean
    ): EmptyResult<DataError> = safeCall {
        ruleDao.upsertCarRule(
            ReminderCarRuleEntity(
                carId = carId,
                categoryId = categoryId,
                intervalKm = intervalKm,
                intervalMonths = intervalMonths,
                enabled = enabled
            )
        )
    }

    override suspend fun clearCarRule(carId: CarId, categoryId: ServiceCategoryId): EmptyResult<DataError> = safeCall {
        ruleDao.deleteCarRule(carId, categoryId)
    }
}
