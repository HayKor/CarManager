package ru.haykor.carmanager.core.domain.model

import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceBundleId

data class ServiceBundle(
    val id: ServiceBundleId,
    val carId: CarId,
    val title: String?,
    val date: Long,
    val atMileage: Long,
    val note: String?,
    val totalPriceOverride: Long?,
    val createdAt: Long,
    val updatedAt: Long
)
