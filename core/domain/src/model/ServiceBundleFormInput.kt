package ru.haykor.carmanager.core.domain.model

import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.ServiceRecordId

enum class BundleField {
    TITLE,
    AT_MILEAGE,
    TOTAL_PRICE,
    NOTE,
    ITEMS
}

enum class BundleItemField {
    PRICE,
    NOTE,
    NEXT_DUE_KM,
    NEXT_DUE_DATE
}

data class ServiceBundleItemFormInput(
    val key: String,
    val existingRecordId: ServiceRecordId? = null,
    val categoryId: ServiceCategoryId,
    val price: String = "",
    val note: String = "",
    val nextDueKm: String = "",
    val nextDueDate: Long? = null
)

data class ServiceBundleFormInput(
    val carId: CarId,
    val title: String = "",
    val date: Long,
    val atMileage: String = "",
    val note: String = "",
    val useLumpSumTotal: Boolean = false,
    val totalPrice: String = "",
    val items: List<ServiceBundleItemFormInput> = emptyList(),
    val attachments: List<Attachment> = emptyList()
)
