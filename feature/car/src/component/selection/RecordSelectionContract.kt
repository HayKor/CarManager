package ru.haykor.carmanager.feature.car.component.selection

import androidx.compose.runtime.Immutable
import ru.haykor.carmanager.core.domain.ServiceBundleId
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.error.DataError

sealed interface TimelineSelectionKey {
    data class Record(val id: ServiceRecordId) : TimelineSelectionKey
    data class Bundle(val id: ServiceBundleId) : TimelineSelectionKey
}

@Immutable
data class RecordSelectionState(
    val selectedKeys: Set<TimelineSelectionKey> = emptySet(),
    val deleteState: DeleteRecordsState = DeleteRecordsState.Idle
) {
    val isSelectionMode: Boolean get() = selectedKeys.isNotEmpty()
    val selectedCount: Int get() = selectedKeys.size
    val isConfirmingDelete: Boolean get() = deleteState == DeleteRecordsState.Confirming
    val isDeleting: Boolean get() = deleteState == DeleteRecordsState.Deleting
}

sealed interface DeleteRecordsState {
    data object Idle : DeleteRecordsState
    data object Confirming : DeleteRecordsState
    data object Deleting : DeleteRecordsState
}

sealed interface RecordSelectionIntent {
    data class ItemClicked(val key: TimelineSelectionKey) : RecordSelectionIntent
    data class ItemLongClicked(val key: TimelineSelectionKey) : RecordSelectionIntent
    data object ClearSelectionClicked : RecordSelectionIntent
    data object DeleteClicked : RecordSelectionIntent
    data object DeleteDismissed : RecordSelectionIntent
    data object DeleteConfirmed : RecordSelectionIntent
}

sealed interface RecordSelectionEvent {
    data class DeleteFailed(val error: DataError) : RecordSelectionEvent
}

sealed interface RecordSelectionMutation {
    data class ItemSelected(val key: TimelineSelectionKey) : RecordSelectionMutation
    data class ItemDeselected(val key: TimelineSelectionKey) : RecordSelectionMutation
    data object SelectionCleared : RecordSelectionMutation
    data class PrunedToAvailable(val availableKeys: Set<TimelineSelectionKey>) : RecordSelectionMutation
    data class DeleteStateChanged(val deleteState: DeleteRecordsState) : RecordSelectionMutation
    data object DeleteSucceeded : RecordSelectionMutation
    data class DeleteFailed(val availableKeys: Set<TimelineSelectionKey>?) : RecordSelectionMutation
}

object RecordSelectionReducer {
    fun reduce(state: RecordSelectionState, mutation: RecordSelectionMutation): RecordSelectionState = when (mutation) {
        is RecordSelectionMutation.ItemSelected -> {
            state.copy(selectedKeys = state.selectedKeys + mutation.key)
        }

        is RecordSelectionMutation.ItemDeselected -> {
            val remaining = state.selectedKeys - mutation.key
            if (remaining.isEmpty()) {
                state.copy(selectedKeys = emptySet(), deleteState = DeleteRecordsState.Idle)
            } else {
                state.copy(selectedKeys = remaining)
            }
        }

        RecordSelectionMutation.SelectionCleared, RecordSelectionMutation.DeleteSucceeded -> {
            state.copy(selectedKeys = emptySet(), deleteState = DeleteRecordsState.Idle)
        }

        is RecordSelectionMutation.PrunedToAvailable -> {
            if (state.deleteState == DeleteRecordsState.Deleting) {
                state
            } else {
                val remaining = state.selectedKeys.intersect(mutation.availableKeys)
                val nextDeleteState = if (remaining.isEmpty() && state.deleteState == DeleteRecordsState.Confirming) {
                    DeleteRecordsState.Idle
                } else {
                    state.deleteState
                }
                state.copy(selectedKeys = remaining, deleteState = nextDeleteState)
            }
        }

        is RecordSelectionMutation.DeleteStateChanged -> {
            if (mutation.deleteState == DeleteRecordsState.Confirming && state.selectedKeys.isEmpty()) {
                state
            } else {
                state.copy(deleteState = mutation.deleteState)
            }
        }

        is RecordSelectionMutation.DeleteFailed -> {
            val remaining = mutation.availableKeys?.let { state.selectedKeys.intersect(it) } ?: state.selectedKeys
            state.copy(selectedKeys = remaining, deleteState = DeleteRecordsState.Idle)
        }
    }
}
