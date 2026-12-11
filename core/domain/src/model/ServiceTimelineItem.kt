package ru.haykor.carmanager.core.domain.model

sealed interface ServiceTimelineItem {
    val date: Long
    val createdAt: Long

    data class SingleRecord(val details: ServiceRecordDetails) : ServiceTimelineItem {
        override val date: Long get() = details.record.date
        override val createdAt: Long get() = details.record.createdAt
    }

    data class Bundle(val details: ServiceBundleDetails) : ServiceTimelineItem {
        override val date: Long get() = details.bundle.date
        override val createdAt: Long get() = details.bundle.createdAt
    }
}
