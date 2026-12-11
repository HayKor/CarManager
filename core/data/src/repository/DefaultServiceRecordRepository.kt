package ru.haykor.carmanager.core.data.repository

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import ru.haykor.carmanager.core.data.local.dao.ServiceRecordDao
import ru.haykor.carmanager.core.data.mapper.toDetails
import ru.haykor.carmanager.core.data.mapper.toDomain
import ru.haykor.carmanager.core.data.mapper.toEntity
import ru.haykor.carmanager.core.data.mapper.toRecordEntity
import ru.haykor.carmanager.core.data.mapper.toUpdate
import ru.haykor.carmanager.core.data.safeCall
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceBundleId
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.model.MileageBounds
import ru.haykor.carmanager.core.domain.model.ServiceRecord
import ru.haykor.carmanager.core.domain.model.ServiceRecordDetails
import ru.haykor.carmanager.core.domain.model.ServiceRecordDraft
import ru.haykor.carmanager.core.domain.repository.ServiceRecordRepository
import ru.haykor.carmanager.core.result.DataResult
import ru.haykor.carmanager.core.result.EmptyResult
import kotlin.time.Clock

@Inject
@ContributesBinding(AppScope::class)
class DefaultServiceRecordRepository(private val recordDao: ServiceRecordDao, private val clock: Clock) :
    ServiceRecordRepository {

    override suspend fun create(draft: ServiceRecordDraft): DataResult<ServiceRecordId, DataError> = safeCall {
        val id = ServiceRecordId.random()
        val now = clock.now().toEpochMilliseconds()
        recordDao.insertWithCarMileage(
            record = draft.toEntity(id, createdAt = now, updatedAt = now),
            attachments = draft.attachments.mapIndexed { index, attachment ->
                attachment.toRecordEntity(recordId = id, sortOrder = index)
            },
            newCarMileage = null,
            newCarMileageAt = null
        )
        return@safeCall id
    }

    override suspend fun update(id: ServiceRecordId, draft: ServiceRecordDraft): EmptyResult<DataError> = safeCall {
        val now = clock.now().toEpochMilliseconds()
        recordDao.updateWithCarMileage(
            recordUpdate = draft.toUpdate(id = id, updatedAt = now),
            attachments = draft.attachments.mapIndexed { index, attachment ->
                attachment.toRecordEntity(recordId = id, sortOrder = index)
            },
            newCarMileage = null,
            newCarMileageAt = null
        )
    }

    override suspend fun delete(id: ServiceRecordId): DataResult<List<String>, DataError> = safeCall {
        recordDao.deleteByIdCollectingAttachments(id)
    }

    override suspend fun deleteAll(ids: Set<ServiceRecordId>): DataResult<List<String>, DataError> = safeCall {
        recordDao.deleteByIds(ids)
    }

    override suspend fun createWithMileage(
        draft: ServiceRecordDraft,
        newCarMileage: Long?,
        newCarMileageAt: Long?
    ): EmptyResult<DataError> = safeCall {
        val id = ServiceRecordId.random()
        val now = clock.now().toEpochMilliseconds()
        recordDao.insertWithCarMileage(
            record = draft.toEntity(id, createdAt = now, updatedAt = now),
            attachments = draft.attachments.mapIndexed { index, attachment ->
                attachment.toRecordEntity(recordId = id, sortOrder = index)
            },
            newCarMileage = newCarMileage,
            newCarMileageAt = newCarMileageAt
        )
    }

    override suspend fun updateWithMileage(
        id: ServiceRecordId,
        draft: ServiceRecordDraft,
        newCarMileage: Long?,
        newCarMileageAt: Long?
    ): EmptyResult<DataError> = safeCall {
        val now = clock.now().toEpochMilliseconds()
        recordDao.updateWithCarMileage(
            recordUpdate = draft.toUpdate(id = id, updatedAt = now),
            attachments = draft.attachments.mapIndexed { index, attachment ->
                attachment.toRecordEntity(recordId = id, sortOrder = index)
            },
            newCarMileage = newCarMileage,
            newCarMileageAt = newCarMileageAt
        )
    }

    override suspend fun mileageBounds(
        carId: CarId,
        date: Long,
        excludeId: ServiceRecordId?,
        excludeBundleId: ServiceBundleId?
    ): DataResult<MileageBounds, DataError> = safeCall {
        recordDao.mileageBounds(carId, date, excludeId, excludeBundleId).toDomain()
    }

    override fun observeAll(): Flow<List<ServiceRecord>> =
        recordDao.observeAll().map { records -> records.map { it.toDomain() } }

    override fun observeByCar(carId: CarId): Flow<List<ServiceRecordDetails>> =
        recordDao.observeByCar(carId).map { records ->
            records.map { it.toDetails() }
        }

    override fun observeStandaloneByCar(carId: CarId): Flow<List<ServiceRecordDetails>> =
        recordDao.observeStandaloneByCar(carId).map { records ->
            records.map { it.toDetails() }
        }

    override fun observeById(id: ServiceRecordId): Flow<ServiceRecordDetails?> =
        recordDao.observeWithCategory(id).map { withCategory ->
            withCategory?.toDetails()
        }
}
