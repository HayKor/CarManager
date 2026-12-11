package ru.haykor.carmanager.core.data.local.entity.service

import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import ru.haykor.carmanager.core.domain.AttachmentId
import ru.haykor.carmanager.core.domain.ServiceBundleId
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.model.AttachmentKind

@Entity(
    tableName = "attachments",
    foreignKeys = [
        ForeignKey(
            entity = ServiceRecordEntity::class,
            parentColumns = ["id"],
            childColumns = ["recordId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ServiceBundleEntity::class,
            parentColumns = ["id"],
            childColumns = ["bundleId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("recordId"), Index("bundleId")]
)
data class AttachmentEntity(
    @PrimaryKey val id: AttachmentId,
    val recordId: ServiceRecordId? = null,
    val bundleId: ServiceBundleId? = null,
    val sortOrder: Int,
    val kind: AttachmentKind,
    val mimeType: String,
    val displayName: String,
    val sizeBytes: Long,
    val relativePath: String,
    val createdAt: Long
) {
    init {
        require((recordId != null) xor (bundleId != null)) {
            "Attachment must belong to exactly one parent (recordId or bundleId)"
        }
    }
}
