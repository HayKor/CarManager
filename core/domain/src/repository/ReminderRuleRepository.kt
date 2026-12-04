package ru.haykor.carmanager.core.domain.repository

import kotlinx.coroutines.flow.Flow
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.model.ReminderRule
import ru.haykor.carmanager.core.result.EmptyResult

interface ReminderRuleRepository {

    fun observeRules(): Flow<List<ReminderRule>>

    suspend fun setCategoryRule(
        categoryId: ServiceCategoryId,
        intervalKm: Long?,
        intervalMonths: Int?,
        enabled: Boolean
    ): EmptyResult<DataError>

    suspend fun setCarRule(
        carId: CarId,
        categoryId: ServiceCategoryId,
        intervalKm: Long?,
        intervalMonths: Int?,
        enabled: Boolean
    ): EmptyResult<DataError>

    suspend fun clearCarRule(carId: CarId, categoryId: ServiceCategoryId): EmptyResult<DataError>
}
