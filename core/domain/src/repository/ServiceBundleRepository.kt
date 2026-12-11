package ru.haykor.carmanager.core.domain.repository

import kotlinx.coroutines.flow.Flow
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceBundleId
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.model.ServiceBundleDetails
import ru.haykor.carmanager.core.domain.model.ServiceBundleDraft
import ru.haykor.carmanager.core.result.DataResult
import ru.haykor.carmanager.core.result.EmptyResult

interface ServiceBundleRepository {
    suspend fun createWithMileage(
        draft: ServiceBundleDraft,
        newCarMileage: Long?,
        newCarMileageAt: Long?
    ): DataResult<ServiceBundleId, DataError>

    suspend fun updateWithMileage(
        id: ServiceBundleId,
        draft: ServiceBundleDraft,
        newCarMileage: Long?,
        newCarMileageAt: Long?
    ): EmptyResult<DataError>

    suspend fun delete(id: ServiceBundleId): DataResult<List<String>, DataError>
    suspend fun deleteAll(ids: Set<ServiceBundleId>): DataResult<List<String>, DataError>

    suspend fun deleteTimelineItems(
        recordIds: Set<ServiceRecordId>,
        bundleIds: Set<ServiceBundleId>
    ): DataResult<List<String>, DataError>

    fun observeByCar(carId: CarId): Flow<List<ServiceBundleDetails>>
    fun observeById(id: ServiceBundleId): Flow<ServiceBundleDetails?>
}
