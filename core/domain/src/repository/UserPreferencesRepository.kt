package ru.haykor.carmanager.core.domain.repository

import kotlinx.coroutines.flow.Flow
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.model.Currency
import ru.haykor.carmanager.core.domain.model.DistanceUnit
import ru.haykor.carmanager.core.result.EmptyResult

interface UserPreferencesRepository {
    fun observeCurrency(): Flow<Currency>
    suspend fun setCurrency(currency: Currency): EmptyResult<DataError>
    fun observeDistanceUnit(): Flow<DistanceUnit>
    suspend fun setDistanceUnit(unit: DistanceUnit): EmptyResult<DataError>
}
