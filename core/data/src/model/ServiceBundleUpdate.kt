package ru.haykor.carmanager.core.data.model

import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceBundleId

data class ServiceBundleUpdate(
    val id: ServiceBundleId,
    val carId: CarId,
    val title: String?,
    val date: Long,
    val atMileage: Long,
    val note: String?,
    val totalPriceOverride: Long?,
    val updatedAt: Long
)
