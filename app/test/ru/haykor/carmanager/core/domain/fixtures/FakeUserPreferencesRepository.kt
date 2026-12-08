package ru.haykor.carmanager.core.domain.fixtures

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.model.Currency
import ru.haykor.carmanager.core.domain.model.DistanceUnit
import ru.haykor.carmanager.core.domain.model.FormatSettings
import ru.haykor.carmanager.core.domain.model.UserPreferences
import ru.haykor.carmanager.core.domain.repository.UserPreferencesRepository
import ru.haykor.carmanager.core.result.DataResult
import ru.haykor.carmanager.core.result.EmptyResult

internal class FakeUserPreferencesRepository(
    initialCurrency: Currency = Currency.DEFAULT,
    initialDistanceUnit: DistanceUnit = DistanceUnit.DEFAULT,
    var writeError: DataError? = null
) : UserPreferencesRepository {

    private val preferencesFlow = MutableStateFlow(
        UserPreferences(
            formatSettings = FormatSettings(
                distanceUnit = initialDistanceUnit,
                currency = initialCurrency
            )
        )
    )
    val savedCurrencies = mutableListOf<Currency>()
    val savedDistanceUnits = mutableListOf<DistanceUnit>()

    override val preferences: Flow<UserPreferences> = preferencesFlow

    fun emit(userPreferences: UserPreferences) {
        preferencesFlow.value = userPreferences
    }

    fun emit(currency: Currency) {
        val current = preferencesFlow.value
        preferencesFlow.value = current.copy(formatSettings = current.formatSettings.copy(currency = currency))
    }

    fun emitDistanceUnit(unit: DistanceUnit) {
        val current = preferencesFlow.value
        preferencesFlow.value = current.copy(formatSettings = current.formatSettings.copy(distanceUnit = unit))
    }

    override suspend fun setCurrency(currency: Currency): EmptyResult<DataError> {
        writeError?.let { return DataResult.Failure(it) }
        savedCurrencies += currency
        emit(currency)
        return DataResult.Success(Unit)
    }

    override suspend fun setDistanceUnit(unit: DistanceUnit): EmptyResult<DataError> {
        writeError?.let { return DataResult.Failure(it) }
        savedDistanceUnits += unit
        emitDistanceUnit(unit)
        return DataResult.Success(Unit)
    }
}
