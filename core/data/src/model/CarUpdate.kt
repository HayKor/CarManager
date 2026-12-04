package ru.haykor.carmanager.core.data.model

import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.PlateCountry

data class CarUpdate(
    val id: CarId,
    val brand: String,
    val model: String,
    val year: Int,
    val note: String?,
    val vin: String?,
    val plateCountry: PlateCountry?,
    val plate: String?,
    val mileage: Long,
    val photoUri: String?,
    val updatedAt: Long,
    val mileageUpdatedAt: Long? = null
)
