package ru.haykor.carmanager.core.domain.model

import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceBundleId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.ServiceRecordId

data class ServiceRecord(
    val id: ServiceRecordId,
    val carId: CarId,
    val atMileage: Long,
    val price: Long?,
    val categoryId: ServiceCategoryId,
    val note: String?,
    val date: Long,
    val createdAt: Long,
    val updatedAt: Long,
    val nextDueKm: Long? = null,
    val nextDueDate: Long? = null,
    val bundleId: ServiceBundleId? = null
)
