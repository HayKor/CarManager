package ru.haykor.carmanager.core.domain.fixtures

import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.model.ReminderPlan
import ru.haykor.carmanager.core.domain.model.ReminderSnapshot
import ru.haykor.carmanager.core.domain.repository.ReminderRepository
import ru.haykor.carmanager.core.result.DataResult
import ru.haykor.carmanager.core.result.EmptyResult

internal class FakeReminderRepository(
    var snapshot: ReminderSnapshot = ReminderSnapshot(
        cars = emptyList(),
        records = emptyList(),
        categories = emptyList(),
        rules = emptyList(),
        logs = emptyList(),
        snoozes = emptyList()
    )
) : ReminderRepository {

    val applied = mutableListOf<ReminderPlan>()
    val snoozed = mutableListOf<Pair<CarId, Long>>()

    var loadError: DataError? = null
    var applyError: DataError? = null
    var snoozeError: DataError? = null

    override suspend fun loadSnapshot(): DataResult<ReminderSnapshot, DataError> =
        loadError?.let { DataResult.Failure(it) } ?: DataResult.Success(snapshot)

    override suspend fun apply(plan: ReminderPlan): EmptyResult<DataError> {
        applied.add(plan)
        return applyError?.let { DataResult.Failure(it) } ?: DataResult.Success(Unit)
    }

    override suspend fun snooze(carId: CarId, until: Long): EmptyResult<DataError> {
        snoozed.add(carId to until)
        return snoozeError?.let { DataResult.Failure(it) } ?: DataResult.Success(Unit)
    }
}
