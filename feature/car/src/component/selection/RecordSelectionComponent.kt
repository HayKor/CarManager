package ru.haykor.carmanager.feature.car.component.selection

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import kotlinx.coroutines.flow.Flow
import ru.haykor.carmanager.core.domain.ServiceBundleId
import ru.haykor.carmanager.core.domain.ServiceRecordId

interface RecordSelectionComponent {
    val state: Value<RecordSelectionState>
    val events: Flow<RecordSelectionEvent>

    fun accept(intent: RecordSelectionIntent)

    fun interface Factory {
        fun create(
            ctx: ComponentContext,
            availableKeys: Flow<Set<TimelineSelectionKey>>,
            onOpenRecord: (ServiceRecordId) -> Unit,
            onOpenBundle: (ServiceBundleId) -> Unit
        ): RecordSelectionComponent
    }
}
