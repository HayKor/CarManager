package ru.haykor.carmanager.core.domain.model

data class ServiceRecordDetails(
    val record: ServiceRecord,
    val category: ServiceCategory,
    val attachments: List<Attachment> = emptyList()
)
