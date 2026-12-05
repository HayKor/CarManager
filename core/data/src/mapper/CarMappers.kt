package ru.haykor.carmanager.core.data.mapper

import ru.haykor.carmanager.core.data.local.entity.car.CarEntity
import ru.haykor.carmanager.core.data.model.CarUpdate
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.model.Car
import ru.haykor.carmanager.core.domain.model.CarDraft

fun CarEntity.toDomain() = Car(
    id = id,
    brand = brand,
    model = model,
    year = year,
    note = note,
    vin = vin,
    plateCountry = plateCountry,
    plate = plate,
    mileage = mileage,
    photoUri = photoUri,
    createdAt = createdAt,
    updatedAt = updatedAt,
    mileageUpdatedAt = mileageUpdatedAt
)

fun CarDraft.toEntity(id: CarId, createdAt: Long, updatedAt: Long, mileageUpdatedAt: Long?) = CarEntity(
    id = id,
    brand = brand,
    model = model,
    year = year,
    note = note,
    vin = vin,
    plateCountry = plateCountry,
    plate = plate,
    mileage = mileage,
    photoUri = photoUri,
    createdAt = createdAt,
    updatedAt = updatedAt,
    mileageUpdatedAt = mileageUpdatedAt
)

fun CarDraft.toUpdate(id: CarId, now: Long, mileageUpdatedAt: Long?) = CarUpdate(
    id = id,
    brand = brand,
    model = model,
    year = year,
    note = note,
    vin = vin,
    plateCountry = plateCountry,
    plate = plate,
    mileage = mileage,
    photoUri = photoUri,
    updatedAt = now,
    mileageUpdatedAt = mileageUpdatedAt
)
