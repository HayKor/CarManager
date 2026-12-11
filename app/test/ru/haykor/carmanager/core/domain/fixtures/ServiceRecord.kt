package ru.haykor.carmanager.core.domain.fixtures

import ru.haykor.carmanager.core.domain.AttachmentId
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceBundleId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.model.Attachment
import ru.haykor.carmanager.core.domain.model.AttachmentKind
import ru.haykor.carmanager.core.domain.model.ServiceRecord

fun aRecord(
    id: ServiceRecordId = ServiceRecordId.random(),
    carId: CarId = CarId.random(),
    atMileage: Long = 140_000,
    price: Long? = 5_600,
    categoryId: ServiceCategoryId = ServiceCategoryId.random(),
    note: String? = "Some note",
    date: Long = 0L,
    createdAt: Long = 0L,
    updatedAt: Long = 0L,
    nextDueKm: Long? = null,
    nextDueDate: Long? = null,
    bundleId: ServiceBundleId? = null
) = ServiceRecord(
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

fun anAttachment(
    id: AttachmentId = AttachmentId.random(),
    kind: AttachmentKind = AttachmentKind.IMAGE,
    mimeType: String = if (kind == AttachmentKind.PDF) "application/pdf" else "image/jpeg",
    displayName: String = if (kind == AttachmentKind.PDF) "receipt.pdf" else "photo.jpg",
    sizeBytes: Long = 1024L,
    relativePath: String = if (kind == AttachmentKind.PDF) "attachments/doc.pdf" else "attachments/img.jpg",
    sortOrder: Int = 0,
    createdAt: Long = 0L
) = Attachment(
    id = id,
    kind = kind,
    mimeType = mimeType,
    displayName = displayName,
    sizeBytes = sizeBytes,
    relativePath = relativePath,
    sortOrder = sortOrder,
    createdAt = createdAt
)
