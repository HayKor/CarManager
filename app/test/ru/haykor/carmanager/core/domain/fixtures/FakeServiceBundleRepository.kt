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
import ru.haykor.carmanager.core.domain.model.ServiceBundle
import ru.haykor.carmanager.core.domain.model.ServiceBundleDetails
import ru.haykor.carmanager.core.domain.model.ServiceBundleDraft
import ru.haykor.carmanager.core.domain.model.ServiceCategory
import ru.haykor.carmanager.core.domain.model.ServiceRecord
import ru.haykor.carmanager.core.domain.model.ServiceRecordDetails
import ru.haykor.carmanager.core.domain.repository.ServiceBundleRepository
import ru.haykor.carmanager.core.result.DataResult
import ru.haykor.carmanager.core.result.EmptyResult

internal class FakeServiceBundleRepository(
    initial: List<ServiceBundleDetails> = emptyList(),
    private val categories: Map<ru.haykor.carmanager.core.domain.ServiceCategoryId, ServiceCategory> = emptyMap(),
    private val recordRepository: FakeServiceRecordRepository? = null
) : ServiceBundleRepository {

    private val bundles = MutableStateFlow(initial.associateBy { it.bundle.id })

    val created = mutableListOf<ServiceBundleDraft>()
    val updated = mutableListOf<Pair<ServiceBundleId, ServiceBundleDraft>>()
    val updatedCars = mutableListOf<Pair<CarId, Long?>>()
    val newCarMileageAts = mutableListOf<Long?>()
    val deletedIds = mutableListOf<ServiceBundleId>()
    val deletedBatches = mutableListOf<Set<ServiceBundleId>>()
    val deletedTimelineBatches = mutableListOf<Pair<Set<ServiceRecordId>, Set<ServiceBundleId>>>()

    var saveGate: CompletableDeferred<Unit>? = null
    var deleteGate: CompletableDeferred<Unit>? = null
    var writeError: DataError? = null

    override suspend fun createWithMileage(
        draft: ServiceBundleDraft,
        newCarMileage: Long?,
        newCarMileageAt: Long?
    ): DataResult<ServiceBundleId, DataError> {
        writeError?.let { return DataResult.Failure(it) }
        created.add(draft)
        newCarMileageAts.add(newCarMileageAt)
        saveGate?.await()

        val id = ServiceBundleId.random()
        val details = draft.toDetails(id)
        bundles.update { it + (id to details) }
        newCarMileage?.let { updatedCars.add(draft.carId to it) }
        return DataResult.Success(id)
    }

    override suspend fun updateWithMileage(
        id: ServiceBundleId,
        draft: ServiceBundleDraft,
        newCarMileage: Long?,
        newCarMileageAt: Long?
    ): EmptyResult<DataError> {
        writeError?.let { return DataResult.Failure(it) }
        updated.add(id to draft)
        newCarMileageAts.add(newCarMileageAt)
        saveGate?.await()

        val details = draft.toDetails(id)
        bundles.update { it + (id to details) }
        newCarMileage?.let { updatedCars.add(draft.carId to it) }
        return DataResult.Success(Unit)
    }

    override suspend fun delete(id: ServiceBundleId): DataResult<List<String>, DataError> {
        deletedIds.add(id)
        deleteGate?.await()
        writeError?.let { return DataResult.Failure(it) }

        val paths = bundles.value[id]?.attachments.orEmpty().map { it.relativePath }
        bundles.update { it - id }
        return DataResult.Success(paths)
    }

    override suspend fun deleteAll(ids: Set<ServiceBundleId>): DataResult<List<String>, DataError> {
        deletedBatches.add(ids)
        deleteGate?.await()
        writeError?.let { return DataResult.Failure(it) }

        val paths = ids.flatMap { id -> bundles.value[id]?.attachments.orEmpty().map { it.relativePath } }
        bundles.update { it - ids }
        return DataResult.Success(paths)
    }

    override suspend fun deleteTimelineItems(
        recordIds: Set<ServiceRecordId>,
        bundleIds: Set<ServiceBundleId>
    ): DataResult<List<String>, DataError> {
        deletedTimelineBatches.add(recordIds to bundleIds)
        deleteGate?.await()
        writeError?.let { return DataResult.Failure(it) }

        val bundlePaths = bundleIds.flatMap { id -> bundles.value[id]?.attachments.orEmpty().map { it.relativePath } }
        val recordPaths = recordRepository?.let { repo ->
            val result = repo.deleteAll(recordIds)
            if (result is DataResult.Success) result.data else emptyList()
        }.orEmpty()
        bundles.update { it - bundleIds }
        return DataResult.Success(recordPaths + bundlePaths)
    }

    override fun observeByCar(carId: CarId): Flow<List<ServiceBundleDetails>> = bundles.map { map ->
        map.values.filter { it.bundle.carId == carId }
    }

    override fun observeById(id: ServiceBundleId): Flow<ServiceBundleDetails?> = bundles.map { it[id] }

    private fun ServiceBundleDraft.toDetails(id: ServiceBundleId): ServiceBundleDetails {
        val bundle = ServiceBundle(
            id = id,
            carId = carId,
            title = title,
            date = date,
            atMileage = atMileage,
            note = note,
            totalPriceOverride = totalPriceOverride,
            createdAt = 0L,
            updatedAt = 0L
        )
        val items = items.map { item ->
            val recordId = item.existingRecordId ?: ServiceRecordId.random()
            val cat = categories[item.categoryId] ?: ServiceCategory(item.categoryId, "Category")
            ServiceRecordDetails(
                record = ServiceRecord(
                    id = recordId,
                    carId = carId,
                    atMileage = atMileage,
                    price = item.price,
                    categoryId = item.categoryId,
                    note = item.note,
                    date = date,
                    createdAt = 0L,
                    updatedAt = 0L,
                    nextDueKm = item.nextDueKm,
                    nextDueDate = item.nextDueDate,
                    bundleId = id
                ),
                category = cat
            )
        }
        return ServiceBundleDetails(bundle = bundle, items = items, attachments = attachments)
    }
}
