package ru.haykor.carmanager.core.domain.model

import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.ServiceRecordId

data class ServiceBundleItemDraft(
    val existingRecordId: ServiceRecordId? = null,
    val categoryId: ServiceCategoryId,
    val price: Long?,
    val note: String?,
    val nextDueKm: Long? = null,
    val nextDueDate: Long? = null
)

data class ServiceBundleDraft(
    val carId: CarId,
    val title: String?,
    val date: Long,
    val atMileage: Long,
    val note: String?,
    val totalPriceOverride: Long?,
    val items: List<ServiceBundleItemDraft>,
    val attachments: List<Attachment> = emptyList()
)
