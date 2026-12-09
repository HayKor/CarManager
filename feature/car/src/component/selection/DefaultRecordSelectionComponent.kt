package ru.haykor.carmanager.feature.car.component.selection

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.update
import com.arkivanov.essenty.backhandler.BackCallback
import com.arkivanov.essenty.lifecycle.doOnDestroy
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.usecase.DeleteServiceRecordsUseCase
import ru.haykor.carmanager.core.presentation.component.createComponentScope
import ru.haykor.carmanager.core.result.DataResult

class DefaultRecordSelectionComponent(
    componentContext: ComponentContext,
    availableRecordIds: Flow<Set<ServiceRecordId>>,
    private val deleteServiceRecords: DeleteServiceRecordsUseCase,
    private val onOpenRecord: (ServiceRecordId) -> Unit
) : RecordSelectionComponent,
    ComponentContext by componentContext {

    private val scope = createComponentScope()

    private val _state = MutableValue(RecordSelectionState())
    override val state: Value<RecordSelectionState> = _state

    private val _events = Channel<RecordSelectionEvent>(Channel.BUFFERED)
    override val events: Flow<RecordSelectionEvent> = _events.receiveAsFlow()

    private var latestAvailableIds: Set<ServiceRecordId>? = null

    private val backCallback = BackCallback(isEnabled = false) {
        if (!state.value.isDeleting) {
            reduce(RecordSelectionMutation.SelectionCleared)
        }
    }

    init {
        backHandler.register(backCallback)
        lifecycle.doOnDestroy { backHandler.unregister(backCallback) }
        scope.launch {
            availableRecordIds.collect { ids ->
                latestAvailableIds = ids
                reduce(RecordSelectionMutation.PrunedToAvailable(ids))
            }
        }
    }

    override fun accept(intent: RecordSelectionIntent) {
        if (state.value.isDeleting) return

        when (intent) {
            is RecordSelectionIntent.RecordLongClicked -> {
                reduce(RecordSelectionMutation.RecordSelected(intent.id))
            }

            is RecordSelectionIntent.RecordClicked -> {
                val current = state.value
                when {
                    !current.isSelectionMode -> onOpenRecord(intent.id)
                    intent.id in current.selectedIds -> reduce(RecordSelectionMutation.RecordDeselected(intent.id))
                    else -> reduce(RecordSelectionMutation.RecordSelected(intent.id))
                }
            }

            RecordSelectionIntent.ClearSelectionClicked -> {
                reduce(RecordSelectionMutation.SelectionCleared)
            }

            RecordSelectionIntent.DeleteClicked -> {
                if (state.value.isSelectionMode) {
                    reduce(RecordSelectionMutation.DeleteStateChanged(DeleteRecordsState.Confirming))
                }
            }

            RecordSelectionIntent.DeleteDismissed -> {
                reduce(RecordSelectionMutation.DeleteStateChanged(DeleteRecordsState.Idle))
            }

            RecordSelectionIntent.DeleteConfirmed -> {
                deleteSelected()
            }
        }
    }

    private fun deleteSelected() {
        val ids = state.value.selectedIds
        if (ids.isEmpty() || state.value.isDeleting) return

        reduce(RecordSelectionMutation.DeleteStateChanged(DeleteRecordsState.Deleting))
        scope.launch {
            when (val result = deleteServiceRecords(ids)) {
                is DataResult.Success -> reduce(RecordSelectionMutation.DeleteSucceeded)

                is DataResult.Failure -> {
                    reduce(RecordSelectionMutation.DeleteFailed(latestAvailableIds))
                    _events.send(RecordSelectionEvent.DeleteFailed(result.error))
                }
            }
        }
    }

    private fun reduce(mutation: RecordSelectionMutation) {
        _state.update { RecordSelectionReducer.reduce(it, mutation) }
        val current = state.value
        backCallback.isEnabled = current.isSelectionMode || current.isDeleting
    }
}

@Inject
@ContributesBinding(AppScope::class)
class DefaultRecordSelectionComponentFactory(private val deleteServiceRecords: DeleteServiceRecordsUseCase) :
    RecordSelectionComponent.Factory {

    override fun create(
        ctx: ComponentContext,
        availableRecordIds: Flow<Set<ServiceRecordId>>,
        onOpenRecord: (ServiceRecordId) -> Unit
    ): RecordSelectionComponent = DefaultRecordSelectionComponent(
        componentContext = ctx,
        availableRecordIds = availableRecordIds,
        deleteServiceRecords = deleteServiceRecords,
        onOpenRecord = onOpenRecord
    )
}
