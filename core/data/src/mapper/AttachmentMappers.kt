package ru.haykor.carmanager.core.data.mapper

import ru.haykor.carmanager.core.data.local.entity.service.AttachmentEntity
import ru.haykor.carmanager.core.domain.ServiceBundleId
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.model.Attachment

fun AttachmentEntity.toDomain() = Attachment(
    id = id,
    kind = kind,
    mimeType = mimeType,
    displayName = displayName,
    sizeBytes = sizeBytes,
    relativePath = relativePath,
    sortOrder = sortOrder,
    createdAt = createdAt
)

fun Attachment.toRecordEntity(recordId: ServiceRecordId, sortOrder: Int) = AttachmentEntity(
    id = id,
    recordId = recordId,
    bundleId = null,
    sortOrder = sortOrder,
    kind = kind,
    mimeType = mimeType,
    displayName = displayName,
    sizeBytes = sizeBytes,
    relativePath = relativePath,
    createdAt = createdAt
)

fun Attachment.toBundleEntity(bundleId: ServiceBundleId, sortOrder: Int) = AttachmentEntity(
    id = id,
    recordId = null,
    bundleId = bundleId,
    sortOrder = sortOrder,
    kind = kind,
    mimeType = mimeType,
    displayName = displayName,
    sizeBytes = sizeBytes,
    relativePath = relativePath,
    createdAt = createdAt
)
