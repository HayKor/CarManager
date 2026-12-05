package ru.haykor.carmanager.core.domain.repository

import kotlinx.coroutines.flow.Flow
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.model.ReminderPlan
import ru.haykor.carmanager.core.domain.model.ReminderSnapshot
import ru.haykor.carmanager.core.result.DataResult
import ru.haykor.carmanager.core.result.EmptyResult

interface ReminderRepository {

    suspend fun loadSnapshot(): DataResult<ReminderSnapshot, DataError>

    suspend fun apply(plan: ReminderPlan): EmptyResult<DataError>

    suspend fun snooze(carId: CarId, until: Long): EmptyResult<DataError>

    fun observeSnoozedUntil(carId: CarId): Flow<Long?>
}
