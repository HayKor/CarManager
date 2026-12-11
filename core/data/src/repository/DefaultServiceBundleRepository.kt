package ru.haykor.carmanager.core.data.repository

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import ru.haykor.carmanager.core.data.local.dao.ServiceBundleDao
import ru.haykor.carmanager.core.data.mapper.toBundleEntity
import ru.haykor.carmanager.core.data.mapper.toDetails
import ru.haykor.carmanager.core.data.mapper.toEntity
import ru.haykor.carmanager.core.data.mapper.toNewRecordEntity
import ru.haykor.carmanager.core.data.mapper.toRecordUpdate
import ru.haykor.carmanager.core.data.mapper.toUpdate
import ru.haykor.carmanager.core.data.safeCall
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceBundleId
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.model.ServiceBundleDetails
import ru.haykor.carmanager.core.domain.model.ServiceBundleDraft
import ru.haykor.carmanager.core.domain.repository.ServiceBundleRepository
import ru.haykor.carmanager.core.result.DataResult
import ru.haykor.carmanager.core.result.EmptyResult
import ru.haykor.carmanager.core.result.flatMap
import kotlin.time.Clock

@Inject
@ContributesBinding(AppScope::class)
class DefaultServiceBundleRepository(private val bundleDao: ServiceBundleDao, private val clock: Clock) :
    ServiceBundleRepository {

    override suspend fun createWithMileage(
        draft: ServiceBundleDraft,
        newCarMileage: Long?,
        newCarMileageAt: Long?
    ): DataResult<ServiceBundleId, DataError> = safeCall {
        val bundleId = ServiceBundleId.random()
        val now = clock.now().toEpochMilliseconds()
        bundleDao.insertBundleWithItems(
            bundle = draft.toEntity(id = bundleId, createdAt = now, updatedAt = now),
            items = draft.items.mapIndexed { index, item ->
                item.toNewRecordEntity(
                    bundleId = bundleId,
                    bundle = draft,
                    createdAt = now + index,
                    updatedAt = now + index
                )
            },
            attachments = draft.attachments.mapIndexed { index, attachment ->
                attachment.toBundleEntity(bundleId = bundleId, sortOrder = index)
            },
            newCarMileage = newCarMileage,
            newCarMileageAt = newCarMileageAt
        )
        bundleId
    }

    override suspend fun updateWithMileage(
        id: ServiceBundleId,
        draft: ServiceBundleDraft,
        newCarMileage: Long?,
        newCarMileageAt: Long?
    ): EmptyResult<DataError> = safeCall {
        val now = clock.now().toEpochMilliseconds()
        val existingIds = bundleDao.getRecordIdsByBundleId(id).toSet()
        val itemsToUpdate = draft.items.mapNotNull { item ->
            val recordId = item.existingRecordId ?: return@mapNotNull null
            if (recordId in existingIds) item.toRecordUpdate(recordId, draft, updatedAt = now) else null
        }
        val itemsToInsert = draft.items.mapIndexedNotNull { index, item ->
            val recordId = item.existingRecordId
            if (recordId == null || recordId !in existingIds) {
                item.toNewRecordEntity(
                    bundleId = id,
                    bundle = draft,
                    createdAt = now + index,
                    updatedAt = now + index
                )
            } else {
                null
            }
        }
        bundleDao.updateBundleWithItems(
            bundleUpdate = draft.toUpdate(id = id, updatedAt = now),
            itemsToUpdate = itemsToUpdate,
            itemsToInsert = itemsToInsert,
            attachments = draft.attachments.mapIndexed { index, attachment ->
                attachment.toBundleEntity(bundleId = id, sortOrder = index)
            },
            newCarMileage = newCarMileage,
            newCarMileageAt = newCarMileageAt
        )
    }.flatMap { updated ->
        if (updated) DataResult.Success(Unit) else DataResult.Failure(DataError.Local.Unknown)
    }

    override suspend fun delete(id: ServiceBundleId): DataResult<List<String>, DataError> = safeCall {
        bundleDao.deleteByIds(listOf(id))
    }

    override suspend fun deleteAll(ids: Set<ServiceBundleId>): DataResult<List<String>, DataError> = safeCall {
        bundleDao.deleteByIds(ids)
    }

    override suspend fun deleteTimelineItems(
        recordIds: Set<ServiceRecordId>,
        bundleIds: Set<ServiceBundleId>
    ): DataResult<List<String>, DataError> = safeCall {
        bundleDao.deleteTimelineItems(recordIds = recordIds, bundleIds = bundleIds)
    }

    override fun observeByCar(carId: CarId): Flow<List<ServiceBundleDetails>> =
        bundleDao.observeByCar(carId).map { list -> list.map { it.toDetails() } }

    override fun observeById(id: ServiceBundleId): Flow<ServiceBundleDetails?> =
        bundleDao.observeById(id).map { it?.toDetails() }
}
