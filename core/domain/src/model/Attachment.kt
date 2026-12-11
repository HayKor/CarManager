package ru.haykor.carmanager.core.domain.model

import kotlinx.serialization.Serializable
import ru.haykor.carmanager.core.domain.AttachmentId

@Serializable
enum class AttachmentKind {
    IMAGE,
    PDF
}

data class Attachment(
    val id: AttachmentId,
    val kind: AttachmentKind,
    val mimeType: String,
    val displayName: String,
    val sizeBytes: Long,
    val relativePath: String,
    val sortOrder: Int,
    val createdAt: Long
)
