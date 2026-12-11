package ru.haykor.carmanager.core.domain.model

import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceCategoryId

enum class RecordField {
    AT_MILEAGE,
    NOTE,
    PRICE,
    NEXT_DUE_KM,
    NEXT_DUE_DATE
}

data class ServiceRecordFormInput(
    val carId: CarId,
    val atMileage: String = "",
    val price: String = "",
    val categoryId: ServiceCategoryId,
    val note: String = "",
    val attachments: List<Attachment> = emptyList(),
    val date: Long,
    val nextDueKm: String = "",
    val nextDueDate: Long? = null
)
