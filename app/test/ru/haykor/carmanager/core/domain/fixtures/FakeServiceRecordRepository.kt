package ru.haykor.carmanager.core.domain.fixtures

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.model.MileageBounds
import ru.haykor.carmanager.core.domain.model.ServiceCategory
import ru.haykor.carmanager.core.domain.model.ServiceRecord
import ru.haykor.carmanager.core.domain.model.ServiceRecordDetails
import ru.haykor.carmanager.core.domain.model.ServiceRecordDraft
import ru.haykor.carmanager.core.domain.repository.ServiceRecordRepository
import ru.haykor.carmanager.core.result.DataResult
import ru.haykor.carmanager.core.result.EmptyResult

internal class FakeServiceRecordRepository(initial: List<ServiceRecord>, val category: ServiceCategory) :
    ServiceRecordRepository {

    private val records = MutableStateFlow(initial.associateBy { it.id })

    val created = mutableListOf<ServiceRecordDraft>()

    // updated cars with their new mileage if present
    val updatedCars = mutableListOf<Pair<CarId, Long?>>()

    // car mileage date passed with every create/update call, null when the car is left alone
    val newCarMileageAts = mutableListOf<Long?>()

    val updated = mutableListOf<Pair<ServiceRecordId, ServiceRecordDraft>>()

    val deletedBatches = mutableListOf<Set<ServiceRecordId>>()

    var saveGate: CompletableDeferred<Unit>? = null
    var deleteGate: CompletableDeferred<Unit>? = null

    /** Makes every write fail with [DataError] when set. */
    var writeError: DataError? = null

    override suspend fun create(draft: ServiceRecordDraft): DataResult<ServiceRecordId, DataError> {
        writeError?.let { return DataResult.Failure(it) }
        created.add(draft)

        val record = draft.toDomain()
        records.update { it + (record.id to record) }
        return DataResult.Success(record.id)
    }

    override suspend fun update(id: ServiceRecordId, draft: ServiceRecordDraft): EmptyResult<DataError> {
        writeError?.let { return DataResult.Failure(it) }
        updated.add(id to draft)

        val record = draft.toDomain(id)
        records.update { it + (record.id to record) }
        return DataResult.Success(Unit)
    }

    override suspend fun delete(id: ServiceRecordId): EmptyResult<DataError> {
        writeError?.let { return DataResult.Failure(it) }
        records.update { it - id }
        return DataResult.Success(Unit)
    }

    override suspend fun deleteAll(ids: Set<ServiceRecordId>): DataResult<List<String>, DataError> {
        deletedBatches.add(ids)
        deleteGate?.await()
        writeError?.let { return DataResult.Failure(it) }

        val photoUris = ids.mapNotNull { id -> records.value[id]?.photoUri }
        records.update { it - ids }
        return DataResult.Success(photoUris)
    }

    override suspend fun createWithMileage(
        draft: ServiceRecordDraft,
        newCarMileage: Long?,
        newCarMileageAt: Long?
    ): EmptyResult<DataError> {
        writeError?.let { return DataResult.Failure(it) }
        created.add(draft)
        newCarMileageAts.add(newCarMileageAt)
        saveGate?.await()

        val record = draft.toDomain()
        records.update { it + (record.id to record) }
        newCarMileage?.let { updatedCars.add(record.carId to it) }
        return DataResult.Success(Unit)
    }

    override suspend fun updateWithMileage(
        id: ServiceRecordId,
        draft: ServiceRecordDraft,
        newCarMileage: Long?,
        newCarMileageAt: Long?
    ): EmptyResult<DataError> {
        writeError?.let { return DataResult.Failure(it) }
        updated.add(id to draft)
        newCarMileageAts.add(newCarMileageAt)
        saveGate?.await()

        val record = draft.toDomain(id)
        records.update { it + (record.id to record) }
        newCarMileage?.let { updatedCars.add(record.carId to it) }
        return DataResult.Success(Unit)
    }

    override suspend fun mileageBounds(
        carId: CarId,
        date: Long,
        excludeId: ServiceRecordId?
    ): DataResult<MileageBounds, DataError> {
        val others = records.value.values.filter { it.carId == carId && it.id != excludeId }

        return DataResult.Success(
            MileageBounds(
                lower = others.filter { it.date < date }.maxOfOrNull { it.atMileage },
                upper = others.filter { it.date > date }.minOfOrNull { it.atMileage }
            )
        )
    }

    override fun observeAll(): Flow<List<ServiceRecord>> = records.map { it.values.toList() }

    override fun observeByCar(carId: CarId): Flow<List<ServiceRecordDetails>> = records.map { records ->
        records.values.filter { record -> record.carId == carId }
            .map { record -> ServiceRecordDetails(record, category) }
    }

    override fun observeById(id: ServiceRecordId): Flow<ServiceRecordDetails?> = records.map { records ->
        records[id]?.let { record -> ServiceRecordDetails(record, category) }
    }

    private fun ServiceRecordDraft.toDomain(id: ServiceRecordId = ServiceRecordId.random()) = ServiceRecord(
        id = id,
        carId = carId,
        atMileage = atMileage,
        price = price,
        categoryId = categoryId,
        note = note,
        photoUri = photoUri,
        date = date,
        createdAt = 0L,
        updatedAt = 0L,
        nextDueKm = nextDueKm,
        nextDueDate = nextDueDate
    )
}
