package ru.haykor.carmanager.feature.car.component

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import kotlinx.coroutines.flow.Flow
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceBundleId
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.feature.car.component.selection.RecordSelectionComponent

interface CarComponent {
    val id: CarId
    val state: Value<CarState>
    val events: Flow<CarEvent>
    val recordSelection: RecordSelectionComponent

    fun accept(intent: CarIntent)

    fun interface Factory {
        fun create(
            ctx: ComponentContext,
            carId: CarId,
            onBack: () -> Unit,
            onOpenEdit: () -> Unit,
            onOpenRecord: (ServiceRecordId) -> Unit,
            onOpenBundle: (ServiceBundleId) -> Unit,
            onOpenCreateRecord: () -> Unit,
            onOpenCreateBundle: () -> Unit,
            onOpenReminderRules: () -> Unit
        ): CarComponent
    }
}
