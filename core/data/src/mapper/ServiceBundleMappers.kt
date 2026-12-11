package ru.haykor.carmanager.core.data.mapper

import ru.haykor.carmanager.core.data.local.entity.service.ServiceBundleEntity
import ru.haykor.carmanager.core.data.local.entity.service.ServiceBundleWithDetails
import ru.haykor.carmanager.core.data.local.entity.service.ServiceRecordEntity
import ru.haykor.carmanager.core.data.model.ServiceBundleUpdate
import ru.haykor.carmanager.core.data.model.ServiceRecordUpdate
import ru.haykor.carmanager.core.domain.ServiceBundleId
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.model.ServiceBundle
import ru.haykor.carmanager.core.domain.model.ServiceBundleDetails
import ru.haykor.carmanager.core.domain.model.ServiceBundleDraft
import ru.haykor.carmanager.core.domain.model.ServiceBundleItemDraft

fun ServiceBundleDraft.toEntity(id: ServiceBundleId, createdAt: Long, updatedAt: Long) = ServiceBundleEntity(
    id = id,
    carId = carId,
    title = title,
    date = date,
    atMileage = atMileage,
    note = note,
    totalPriceOverride = totalPriceOverride,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun ServiceBundleDraft.toUpdate(id: ServiceBundleId, updatedAt: Long) = ServiceBundleUpdate(
    id = id,
    carId = carId,
    title = title,
    date = date,
    atMileage = atMileage,
    note = note,
    totalPriceOverride = totalPriceOverride,
    updatedAt = updatedAt
)

fun ServiceBundleItemDraft.toNewRecordEntity(
    bundleId: ServiceBundleId,
    bundle: ServiceBundleDraft,
    createdAt: Long,
    updatedAt: Long
) = ServiceRecordEntity(
    id = ServiceRecordId.random(),
    carId = bundle.carId,
    atMileage = bundle.atMileage,
    price = price,
    categoryId = categoryId,
    note = note,
    date = bundle.date,
    createdAt = createdAt,
    updatedAt = updatedAt,
    nextDueKm = nextDueKm,
    nextDueDate = nextDueDate,
    bundleId = bundleId
)

fun ServiceBundleItemDraft.toRecordUpdate(recordId: ServiceRecordId, bundle: ServiceBundleDraft, updatedAt: Long) =
    ServiceRecordUpdate(
        id = recordId,
        carId = bundle.carId,
        atMileage = bundle.atMileage,
        price = price,
        categoryId = categoryId,
        note = note,
        date = bundle.date,
        updatedAt = updatedAt,
        nextDueKm = nextDueKm,
        nextDueDate = nextDueDate
    )

fun ServiceBundleEntity.toDomain() = ServiceBundle(
    id = id,
    carId = carId,
    title = title,
    date = date,
    atMileage = atMileage,
    note = note,
    totalPriceOverride = totalPriceOverride,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun ServiceBundleWithDetails.toDetails() = ServiceBundleDetails(
    bundle = bundle.toDomain(),
    items = items.sortedBy { it.record.createdAt }.map { it.toDetails() },
    attachments = attachments.sortedBy { it.sortOrder }.map { it.toDomain() }
)
