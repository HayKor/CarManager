package ru.haykor.carmanager.core.domain.fixtures

import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceBundleId
import ru.haykor.carmanager.core.domain.model.Attachment
import ru.haykor.carmanager.core.domain.model.ServiceBundle
import ru.haykor.carmanager.core.domain.model.ServiceBundleDetails
import ru.haykor.carmanager.core.domain.model.ServiceCategory
import ru.haykor.carmanager.core.domain.model.ServiceRecordDetails

fun aBundle(
    id: ServiceBundleId = ServiceBundleId.random(),
    carId: CarId = CarId.random(),
    title: String? = "Major Service",
    date: Long = 0L,
    atMileage: Long = 140_000,
    note: String? = "Full visit",
    totalPriceOverride: Long? = null,
    createdAt: Long = 0L,
    updatedAt: Long = 0L
) = ServiceBundle(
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

fun aBundleDetails(
    bundle: ServiceBundle = aBundle(),
    items: List<ServiceRecordDetails> = listOf(
        ServiceRecordDetails(
            record = aRecord(
                carId = bundle.carId,
                atMileage = bundle.atMileage,
                date = bundle.date,
                bundleId = bundle.id
            ),
            category = ServiceCategory(id = aCategory().id, name = "Oil Change")
        )
    ),
    attachments: List<Attachment> = emptyList()
) = ServiceBundleDetails(
    bundle = bundle,
    items = items,
    attachments = attachments
)
