package ru.haykor.carmanager.core.domain.repository

import kotlinx.coroutines.flow.Flow
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceBundleId
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.model.MileageBounds
import ru.haykor.carmanager.core.domain.model.ServiceRecord
import ru.haykor.carmanager.core.domain.model.ServiceRecordDetails
import ru.haykor.carmanager.core.domain.model.ServiceRecordDraft
import ru.haykor.carmanager.core.result.DataResult
import ru.haykor.carmanager.core.result.EmptyResult

interface ServiceRecordRepository {

    suspend fun create(draft: ServiceRecordDraft): DataResult<ServiceRecordId, DataError>
    suspend fun update(id: ServiceRecordId, draft: ServiceRecordDraft): EmptyResult<DataError>
    suspend fun delete(id: ServiceRecordId): DataResult<List<String>, DataError>
    suspend fun deleteAll(ids: Set<ServiceRecordId>): DataResult<List<String>, DataError>

    suspend fun createWithMileage(
        draft: ServiceRecordDraft,
        newCarMileage: Long?,
        newCarMileageAt: Long?
    ): EmptyResult<DataError>

    suspend fun updateWithMileage(
        id: ServiceRecordId,
        draft: ServiceRecordDraft,
        newCarMileage: Long?,
        newCarMileageAt: Long?
    ): EmptyResult<DataError>

    suspend fun mileageBounds(
        carId: CarId,
        date: Long,
        excludeId: ServiceRecordId?,
        excludeBundleId: ServiceBundleId? = null
    ): DataResult<MileageBounds, DataError>

    fun observeAll(): Flow<List<ServiceRecord>>
    fun observeByCar(carId: CarId): Flow<List<ServiceRecordDetails>>
    fun observeStandaloneByCar(carId: CarId): Flow<List<ServiceRecordDetails>>
    fun observeById(id: ServiceRecordId): Flow<ServiceRecordDetails?>
}
