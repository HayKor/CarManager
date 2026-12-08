package ru.haykor.carmanager.core.domain.repository

import kotlinx.coroutines.flow.Flow
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.model.Currency
import ru.haykor.carmanager.core.domain.model.DistanceUnit
import ru.haykor.carmanager.core.domain.model.UserPreferences
import ru.haykor.carmanager.core.result.EmptyResult

interface UserPreferencesRepository {
    val preferences: Flow<UserPreferences>
    suspend fun setCurrency(currency: Currency): EmptyResult<DataError>
    suspend fun setDistanceUnit(unit: DistanceUnit): EmptyResult<DataError>
}
