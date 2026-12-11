package ru.haykor.carmanager.core.data.mapper

import ru.haykor.carmanager.core.data.local.entity.service.ServiceRecordEntity
import ru.haykor.carmanager.core.data.local.entity.service.ServiceRecordWithCategory
import ru.haykor.carmanager.core.data.model.MileageBoundsRow
import ru.haykor.carmanager.core.data.model.ServiceRecordUpdate
import ru.haykor.carmanager.core.domain.ServiceBundleId
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.model.MileageBounds
import ru.haykor.carmanager.core.domain.model.ServiceRecord
import ru.haykor.carmanager.core.domain.model.ServiceRecordDetails
import ru.haykor.carmanager.core.domain.model.ServiceRecordDraft

fun ServiceRecordDraft.toEntity(
    id: ServiceRecordId,
    createdAt: Long,
    updatedAt: Long,
    bundleId: ServiceBundleId? = null
) = ServiceRecordEntity(
    id = id,
    carId = carId,
    atMileage = atMileage,
    price = price,
    categoryId = categoryId,
    note = note,
    date = date,
    createdAt = createdAt,
    updatedAt = updatedAt,
    nextDueKm = nextDueKm,
    nextDueDate = nextDueDate,
    bundleId = bundleId
)

fun ServiceRecordDraft.toUpdate(id: ServiceRecordId, updatedAt: Long) = ServiceRecordUpdate(
    id = id,
    carId = carId,
    atMileage = atMileage,
    price = price,
    categoryId = categoryId,
    note = note,
    date = date,
    updatedAt = updatedAt,
    nextDueKm = nextDueKm,
    nextDueDate = nextDueDate
)

fun ServiceRecordEntity.toDomain() = ServiceRecord(
    id = id,
    carId = carId,
    atMileage = atMileage,
    price = price,
    categoryId = categoryId,
    note = note,
    date = date,
    createdAt = createdAt,
    updatedAt = updatedAt,
    nextDueKm = nextDueKm,
    nextDueDate = nextDueDate,
    bundleId = bundleId
)

fun ServiceRecordWithCategory.toDetails() = ServiceRecordDetails(
    record = record.toDomain(),
    category = category.toDomain(),
    attachments = attachments.sortedBy { it.sortOrder }.map { it.toDomain() }
)

fun MileageBoundsRow.toDomain() = MileageBounds(
    lower = lower,
    upper = upper
)
