package ru.haykor.carmanager.core.data.local.entity.service

import androidx.room3.Embedded
import androidx.room3.Relation

data class ServiceBundleWithDetails(
    @Embedded val bundle: ServiceBundleEntity,
    @Relation(
        entity = ServiceRecordEntity::class,
        parentColumns = ["id"],
        entityColumns = ["bundleId"]
    )
    val items: List<ServiceRecordWithCategory>,
    @Relation(parentColumns = ["id"], entityColumns = ["bundleId"])
    val attachments: List<AttachmentEntity> = emptyList()
)
