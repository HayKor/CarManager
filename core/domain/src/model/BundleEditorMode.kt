package ru.haykor.carmanager.core.domain.model

import kotlinx.serialization.Serializable
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceBundleId

@Serializable
sealed interface BundleEditorMode {
    @Serializable
    data class Create(val carId: CarId) : BundleEditorMode

    @Serializable
    data class Edit(val bundleId: ServiceBundleId) : BundleEditorMode
}
