package ru.haykor.carmanager.core.domain.fixtures

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.model.Currency
import ru.haykor.carmanager.core.domain.model.DistanceUnit
import ru.haykor.carmanager.core.domain.repository.UserPreferencesRepository
import ru.haykor.carmanager.core.result.DataResult
import ru.haykor.carmanager.core.result.EmptyResult

internal class FakeUserPreferencesRepository(
    initialCurrency: Currency = Currency.DEFAULT,
    initialDistanceUnit: DistanceUnit = DistanceUnit.DEFAULT,
    var writeError: DataError? = null
) : UserPreferencesRepository {

    private val currencyFlow = MutableStateFlow(initialCurrency)
    private val distanceUnitFlow = MutableStateFlow(initialDistanceUnit)
    val savedCurrencies = mutableListOf<Currency>()
    val savedDistanceUnits = mutableListOf<DistanceUnit>()

    fun emit(currency: Currency) {
        currencyFlow.value = currency
    }

    fun emitDistanceUnit(unit: DistanceUnit) {
        distanceUnitFlow.value = unit
    }

    override fun observeCurrency(): Flow<Currency> = currencyFlow

    override suspend fun setCurrency(currency: Currency): EmptyResult<DataError> {
        writeError?.let { return DataResult.Failure(it) }
        savedCurrencies += currency
        currencyFlow.value = currency
        return DataResult.Success(Unit)
    }

    override fun observeDistanceUnit(): Flow<DistanceUnit> = distanceUnitFlow

    override suspend fun setDistanceUnit(unit: DistanceUnit): EmptyResult<DataError> {
        writeError?.let { return DataResult.Failure(it) }
        savedDistanceUnits += unit
        distanceUnitFlow.value = unit
        return DataResult.Success(Unit)
    }
}
