package ru.haykor.carmanager.core.domain

import kotlinx.serialization.Serializable
import kotlin.uuid.Uuid

@Serializable
@JvmInline
value class AttachmentId(val value: String) {
    companion object {
        fun random() = AttachmentId(Uuid.random().toString())
    }
}
