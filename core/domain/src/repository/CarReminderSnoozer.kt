package ru.haykor.carmanager.core.domain.repository

import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.result.DataResult

fun interface CarReminderSnoozer {
    suspend fun snooze(carId: CarId): DataResult<Long, DataError>
}
