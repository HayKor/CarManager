package ru.haykor.carmanager.core.domain

import kotlinx.serialization.Serializable
import kotlin.uuid.Uuid

@Serializable
@JvmInline
value class ServiceBundleId(val value: String) {
    companion object {
        fun random() = ServiceBundleId(Uuid.random().toString())
    }
}
