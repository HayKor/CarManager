package ru.haykor.carmanager.core.domain.fixtures

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceBundleId
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.model.Attachment
import ru.haykor.carmanager.core.domain.model.MileageBounds
import ru.haykor.carmanager.core.domain.model.ServiceCategory
import ru.haykor.carmanager.core.domain.model.ServiceRecord
import ru.haykor.carmanager.core.domain.model.ServiceRecordDetails
import ru.haykor.carmanager.core.domain.model.ServiceRecordDraft
import ru.haykor.carmanager.core.domain.repository.ServiceRecordRepository
import ru.haykor.carmanager.core.result.DataResult
import ru.haykor.carmanager.core.result.EmptyResult

internal class FakeServiceRecordRepository(
    initial: List<ServiceRecord>,
    val category: ServiceCategory,
    initialAttachments: Map<ServiceRecordId, List<Attachment>> = emptyMap()
) : ServiceRecordRepository {

    private val records = MutableStateFlow(initial.associateBy { it.id })
    private val attachments = MutableStateFlow(initialAttachments)

    val created = mutableListOf<ServiceRecordDraft>()
    val updatedCars = mutableListOf<Pair<CarId, Long?>>()
    val newCarMileageAts = mutableListOf<Long?>()
    val updated = mutableListOf<Pair<ServiceRecordId, ServiceRecordDraft>>()
    val deletedIds = mutableListOf<ServiceRecordId>()
    val deletedBatches = mutableListOf<Set<ServiceRecordId>>()

    var saveGate: CompletableDeferred<Unit>? = null
    var deleteGate: CompletableDeferred<Unit>? = null
    var writeError: DataError? = null

    fun currentRecords(): Map<ServiceRecordId, ServiceRecord> = records.value

    fun setAttachments(id: ServiceRecordId, list: List<Attachment>) {
        attachments.update { it + (id to list) }
    }

    override suspend fun create(draft: ServiceRecordDraft): DataResult<ServiceRecordId, DataError> {
        writeError?.let { return DataResult.Failure(it) }
        created.add(draft)

        val record = draft.toDomain()
        records.update { it + (record.id to record) }
        attachments.update { it + (record.id to draft.attachments) }
        return DataResult.Success(record.id)
    }

    override suspend fun update(id: ServiceRecordId, draft: ServiceRecordDraft): EmptyResult<DataError> {
        writeError?.let { return DataResult.Failure(it) }
        updated.add(id to draft)

        val record = draft.toDomain(id)
        records.update { it + (record.id to record) }
        attachments.update { it + (record.id to draft.attachments) }
        return DataResult.Success(Unit)
    }

    override suspend fun delete(id: ServiceRecordId): DataResult<List<String>, DataError> {
        deletedIds.add(id)
        deleteGate?.await()
        writeError?.let { return DataResult.Failure(it) }

        val paths = attachments.value[id].orEmpty().map { it.relativePath }
        records.update { it - id }
        attachments.update { it - id }
        return DataResult.Success(paths)
    }

    override suspend fun deleteAll(ids: Set<ServiceRecordId>): DataResult<List<String>, DataError> {
        deletedBatches.add(ids)
        deleteGate?.await()
        writeError?.let { return DataResult.Failure(it) }

        val paths = ids.flatMap { id -> attachments.value[id].orEmpty().map { it.relativePath } }
        records.update { it - ids }
        attachments.update { it - ids }
        return DataResult.Success(paths)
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
        attachments.update { it + (record.id to draft.attachments) }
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
        attachments.update { it + (record.id to draft.attachments) }
        newCarMileage?.let { updatedCars.add(record.carId to it) }
        return DataResult.Success(Unit)
    }

    override suspend fun mileageBounds(
        carId: CarId,
        date: Long,
        excludeId: ServiceRecordId?,
        excludeBundleId: ServiceBundleId?
    ): DataResult<MileageBounds, DataError> {
        val others = records.value.values.filter { record ->
            record.carId == carId &&
                (excludeId == null || record.id != excludeId) &&
                (excludeBundleId == null || record.bundleId != excludeBundleId)
        }

        return DataResult.Success(
            MileageBounds(
                lower = others.filter { it.date < date }.maxOfOrNull { it.atMileage },
                upper = others.filter { it.date > date }.minOfOrNull { it.atMileage }
            )
        )
    }

    override fun observeAll(): Flow<List<ServiceRecord>> = records.map { it.values.toList() }

    override fun observeByCar(carId: CarId): Flow<List<ServiceRecordDetails>> = records.map { map ->
        map.values.filter { record -> record.carId == carId }
            .map { record ->
                ServiceRecordDetails(
                    record = record,
                    category = category,
                    attachments = attachments.value[record.id].orEmpty()
                )
            }
    }

    override fun observeStandaloneByCar(carId: CarId): Flow<List<ServiceRecordDetails>> = records.map { map ->
        map.values.filter { record -> record.carId == carId && record.bundleId == null }
            .map { record ->
                ServiceRecordDetails(
                    record = record,
                    category = category,
                    attachments = attachments.value[record.id].orEmpty()
                )
            }
    }

    override fun observeById(id: ServiceRecordId): Flow<ServiceRecordDetails?> = records.map { map ->
        map[id]?.let { record ->
            ServiceRecordDetails(
                record = record,
                category = category,
                attachments = attachments.value[record.id].orEmpty()
            )
        }
    }

    private fun ServiceRecordDraft.toDomain(id: ServiceRecordId = ServiceRecordId.random()) = ServiceRecord(
        id = id,
        carId = carId,
        atMileage = atMileage,
        price = price,
        categoryId = categoryId,
        note = note,
        date = date,
        createdAt = 0L,
        updatedAt = 0L,
        nextDueKm = nextDueKm,
        nextDueDate = nextDueDate
    )
}
