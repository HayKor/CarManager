package ru.haykor.carmanager.core.domain.fixtures

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.model.ReminderRule
import ru.haykor.carmanager.core.domain.repository.ReminderRuleRepository
import ru.haykor.carmanager.core.result.DataResult
import ru.haykor.carmanager.core.result.EmptyResult

internal data class CategoryRuleCall(
    val categoryId: ServiceCategoryId,
    val intervalKm: Long?,
    val intervalMonths: Int?,
    val enabled: Boolean
)

internal data class CarRuleCall(
    val carId: CarId,
    val categoryId: ServiceCategoryId,
    val intervalKm: Long?,
    val intervalMonths: Int?,
    val enabled: Boolean
)

internal data class ClearCarRuleCall(val carId: CarId, val categoryId: ServiceCategoryId)

internal class FakeReminderRuleRepository(initial: List<ReminderRule> = emptyList()) : ReminderRuleRepository {

    private val rules = MutableStateFlow(initial)

    val categoryCalls = mutableListOf<CategoryRuleCall>()
    val carCalls = mutableListOf<CarRuleCall>()
    val clearCalls = mutableListOf<ClearCarRuleCall>()

    /** Makes every write fail with [DataError] when set. */
    var writeError: DataError? = null

    fun emit(rules: List<ReminderRule>) {
        this.rules.value = rules
    }

    override fun observeRules(): Flow<List<ReminderRule>> = rules

    override suspend fun setCategoryRule(
        categoryId: ServiceCategoryId,
        intervalKm: Long?,
        intervalMonths: Int?,
        enabled: Boolean
    ): EmptyResult<DataError> {
        categoryCalls.add(CategoryRuleCall(categoryId, intervalKm, intervalMonths, enabled))
        writeError?.let { return DataResult.Failure(it) }

        rules.update { current ->
            current.filterNot { it.categoryId == categoryId && it.carId == null } +
                ReminderRule(categoryId, null, intervalKm, intervalMonths, enabled)
        }
        return DataResult.Success(Unit)
    }

    override suspend fun setCarRule(
        carId: CarId,
        categoryId: ServiceCategoryId,
        intervalKm: Long?,
        intervalMonths: Int?,
        enabled: Boolean
    ): EmptyResult<DataError> {
        carCalls.add(CarRuleCall(carId, categoryId, intervalKm, intervalMonths, enabled))
        writeError?.let { return DataResult.Failure(it) }

        rules.update { current ->
            current.filterNot { it.categoryId == categoryId && it.carId == carId } +
                ReminderRule(categoryId, carId, intervalKm, intervalMonths, enabled)
        }
        return DataResult.Success(Unit)
    }

    override suspend fun clearCarRule(carId: CarId, categoryId: ServiceCategoryId): EmptyResult<DataError> {
        clearCalls.add(ClearCarRuleCall(carId, categoryId))
        writeError?.let { return DataResult.Failure(it) }

        rules.update { current -> current.filterNot { it.categoryId == categoryId && it.carId == carId } }
        return DataResult.Success(Unit)
    }
}
