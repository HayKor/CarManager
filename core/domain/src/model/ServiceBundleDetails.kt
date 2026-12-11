package ru.haykor.carmanager.core.domain.model

data class ServiceBundleDetails(
    val bundle: ServiceBundle,
    val items: List<ServiceRecordDetails>,
    val attachments: List<Attachment> = emptyList()
) {
    val totalPrice: Long?
        get() = bundle.totalPriceOverride ?: items.mapNotNull { it.record.price }.takeIf { it.isNotEmpty() }?.sum()
}
