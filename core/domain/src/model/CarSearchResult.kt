package ru.haykor.carmanager.core.domain.model

data class CarSearchResult(
    val car: Car,
    val records: List<ServiceRecordDetails> = emptyList(),
    val bundles: List<ServiceBundleDetails> = emptyList()
) {
    val isEmpty: Boolean
        get() = records.isEmpty() && bundles.isEmpty()

    val timelineItems: List<ServiceTimelineItem>
        get() = (
            records.map(ServiceTimelineItem::SingleRecord) +
                bundles.map(ServiceTimelineItem::Bundle)
            ).sortedWith(compareByDescending<ServiceTimelineItem> { it.date }.thenByDescending { it.createdAt })
}
