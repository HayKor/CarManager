package ru.haykor.carmanager.core.domain.fixtures

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.model.ReminderPlan
import ru.haykor.carmanager.core.domain.model.ReminderSnapshot
import ru.haykor.carmanager.core.domain.model.ReminderSnooze
import ru.haykor.carmanager.core.domain.repository.ReminderRepository
import ru.haykor.carmanager.core.result.DataResult
import ru.haykor.carmanager.core.result.EmptyResult

internal class FakeReminderRepository(
    snapshot: ReminderSnapshot = ReminderSnapshot(
        cars = emptyList(),
        records = emptyList(),
        categories = emptyList(),
        rules = emptyList(),
        logs = emptyList(),
        snoozes = emptyList()
    )
) : ReminderRepository {

    private val snapshots = MutableStateFlow(snapshot)

    val applied = mutableListOf<ReminderPlan>()
    val snoozed = mutableListOf<Pair<CarId, Long>>()

    var loadError: DataError? = null
    var applyError: DataError? = null
    var snoozeError: DataError? = null

    override suspend fun loadSnapshot(): DataResult<ReminderSnapshot, DataError> =
        loadError?.let { DataResult.Failure(it) } ?: DataResult.Success(snapshots.value)

    override suspend fun apply(plan: ReminderPlan): EmptyResult<DataError> {
        applied.add(plan)
        applyError?.let { return DataResult.Failure(it) }
        val snapshot = snapshots.value
        snapshots.value = snapshot.copy(snoozes = snapshot.snoozes.filterNot { it.carId in plan.snoozeClears })
        return DataResult.Success(Unit)
    }

    override suspend fun snooze(carId: CarId, until: Long): EmptyResult<DataError> {
        snoozed.add(carId to until)
        snoozeError?.let { return DataResult.Failure(it) }
        val snapshot = snapshots.value
        snapshots.value = snapshot.copy(
            snoozes = snapshot.snoozes.filterNot { it.carId == carId } + ReminderSnooze(carId, until)
        )
        return DataResult.Success(Unit)
    }

    override fun observeSnoozedUntil(carId: CarId): Flow<Long?> =
        snapshots.map { it.snoozes.firstOrNull { snooze -> snooze.carId == carId }?.until }.distinctUntilChanged()
}
