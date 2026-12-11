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
import ru.haykor.carmanager.core.domain.ServiceBundleId
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.usecase.DeleteTimelineItemsUseCase
import ru.haykor.carmanager.core.presentation.component.createComponentScope
import ru.haykor.carmanager.core.result.DataResult

class DefaultRecordSelectionComponent(
    componentContext: ComponentContext,
    availableKeys: Flow<Set<TimelineSelectionKey>>,
    private val deleteTimelineItems: DeleteTimelineItemsUseCase,
    private val onOpenRecord: (ServiceRecordId) -> Unit,
    private val onOpenBundle: (ServiceBundleId) -> Unit
) : RecordSelectionComponent,
    ComponentContext by componentContext {

    private val scope = createComponentScope()

    private val _state = MutableValue(RecordSelectionState())
    override val state: Value<RecordSelectionState> = _state

    private val _events = Channel<RecordSelectionEvent>(Channel.BUFFERED)
    override val events: Flow<RecordSelectionEvent> = _events.receiveAsFlow()

    private var latestAvailableKeys: Set<TimelineSelectionKey>? = null

    private val backCallback = BackCallback(isEnabled = false) {
        if (!state.value.isDeleting) {
            reduce(RecordSelectionMutation.SelectionCleared)
        }
    }

    init {
        backHandler.register(backCallback)
        lifecycle.doOnDestroy { backHandler.unregister(backCallback) }
        scope.launch {
            availableKeys.collect { keys ->
                latestAvailableKeys = keys
                reduce(RecordSelectionMutation.PrunedToAvailable(keys))
            }
        }
    }

    override fun accept(intent: RecordSelectionIntent) {
        if (state.value.isDeleting) return

        when (intent) {
            is RecordSelectionIntent.ItemLongClicked -> {
                reduce(RecordSelectionMutation.ItemSelected(intent.key))
            }

            is RecordSelectionIntent.ItemClicked -> {
                val current = state.value
                when {
                    !current.isSelectionMode -> when (val key = intent.key) {
                        is TimelineSelectionKey.Record -> onOpenRecord(key.id)
                        is TimelineSelectionKey.Bundle -> onOpenBundle(key.id)
                    }

                    intent.key in current.selectedKeys -> reduce(RecordSelectionMutation.ItemDeselected(intent.key))

                    else -> reduce(RecordSelectionMutation.ItemSelected(intent.key))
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
        val keys = state.value.selectedKeys
        if (keys.isEmpty() || state.value.isDeleting) return

        val recordIds = keys.filterIsInstance<TimelineSelectionKey.Record>().mapTo(hashSetOf()) { it.id }
        val bundleIds = keys.filterIsInstance<TimelineSelectionKey.Bundle>().mapTo(hashSetOf()) { it.id }

        reduce(RecordSelectionMutation.DeleteStateChanged(DeleteRecordsState.Deleting))
        scope.launch {
            when (val result = deleteTimelineItems(recordIds = recordIds, bundleIds = bundleIds)) {
                is DataResult.Success -> reduce(RecordSelectionMutation.DeleteSucceeded)

                is DataResult.Failure -> {
                    reduce(RecordSelectionMutation.DeleteFailed(latestAvailableKeys))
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
class DefaultRecordSelectionComponentFactory(private val deleteTimelineItems: DeleteTimelineItemsUseCase) :
    RecordSelectionComponent.Factory {

    override fun create(
        ctx: ComponentContext,
        availableKeys: Flow<Set<TimelineSelectionKey>>,
        onOpenRecord: (ServiceRecordId) -> Unit,
        onOpenBundle: (ServiceBundleId) -> Unit
    ): RecordSelectionComponent = DefaultRecordSelectionComponent(
        componentContext = ctx,
        availableKeys = availableKeys,
        deleteTimelineItems = deleteTimelineItems,
        onOpenRecord = onOpenRecord,
        onOpenBundle = onOpenBundle
    )
}
