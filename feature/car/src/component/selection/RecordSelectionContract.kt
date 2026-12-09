package ru.haykor.carmanager.feature.car.component.selection

import androidx.compose.runtime.Immutable
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.error.DataError

@Immutable
data class RecordSelectionState(
    val selectedIds: Set<ServiceRecordId> = emptySet(),
    val deleteState: DeleteRecordsState = DeleteRecordsState.Idle
) {
    val isSelectionMode: Boolean get() = selectedIds.isNotEmpty()
    val selectedCount: Int get() = selectedIds.size
    val isConfirmingDelete: Boolean get() = deleteState == DeleteRecordsState.Confirming
    val isDeleting: Boolean get() = deleteState == DeleteRecordsState.Deleting
}

sealed interface DeleteRecordsState {
    data object Idle : DeleteRecordsState
    data object Confirming : DeleteRecordsState
    data object Deleting : DeleteRecordsState
}

sealed interface RecordSelectionIntent {
    data class RecordClicked(val id: ServiceRecordId) : RecordSelectionIntent
    data class RecordLongClicked(val id: ServiceRecordId) : RecordSelectionIntent
    data object ClearSelectionClicked : RecordSelectionIntent
    data object DeleteClicked : RecordSelectionIntent
    data object DeleteDismissed : RecordSelectionIntent
    data object DeleteConfirmed : RecordSelectionIntent
}

sealed interface RecordSelectionEvent {
    data class DeleteFailed(val error: DataError) : RecordSelectionEvent
}

sealed interface RecordSelectionMutation {
    data class RecordSelected(val id: ServiceRecordId) : RecordSelectionMutation
    data class RecordDeselected(val id: ServiceRecordId) : RecordSelectionMutation
    data object SelectionCleared : RecordSelectionMutation
    data class PrunedToAvailable(val availableIds: Set<ServiceRecordId>) : RecordSelectionMutation
    data class DeleteStateChanged(val deleteState: DeleteRecordsState) : RecordSelectionMutation
    data object DeleteSucceeded : RecordSelectionMutation
    data class DeleteFailed(val availableIds: Set<ServiceRecordId>?) : RecordSelectionMutation
}

object RecordSelectionReducer {
    fun reduce(state: RecordSelectionState, mutation: RecordSelectionMutation): RecordSelectionState = when (mutation) {
        is RecordSelectionMutation.RecordSelected -> {
            state.copy(selectedIds = state.selectedIds + mutation.id)
        }

        is RecordSelectionMutation.RecordDeselected -> {
            val remaining = state.selectedIds - mutation.id
            if (remaining.isEmpty()) {
                state.copy(selectedIds = emptySet(), deleteState = DeleteRecordsState.Idle)
            } else {
                state.copy(selectedIds = remaining)
            }
        }

        RecordSelectionMutation.SelectionCleared, RecordSelectionMutation.DeleteSucceeded -> {
            state.copy(selectedIds = emptySet(), deleteState = DeleteRecordsState.Idle)
        }

        is RecordSelectionMutation.PrunedToAvailable -> {
            if (state.deleteState == DeleteRecordsState.Deleting) {
                state
            } else {
                val remaining = state.selectedIds.intersect(mutation.availableIds)
                val nextDeleteState = if (remaining.isEmpty() && state.deleteState == DeleteRecordsState.Confirming) {
                    DeleteRecordsState.Idle
                } else {
                    state.deleteState
                }
                state.copy(selectedIds = remaining, deleteState = nextDeleteState)
            }
        }

        is RecordSelectionMutation.DeleteStateChanged -> {
            if (mutation.deleteState == DeleteRecordsState.Confirming && state.selectedIds.isEmpty()) {
                state
            } else {
                state.copy(deleteState = mutation.deleteState)
            }
        }

        is RecordSelectionMutation.DeleteFailed -> {
            val remaining = mutation.availableIds?.let { state.selectedIds.intersect(it) } ?: state.selectedIds
            state.copy(selectedIds = remaining, deleteState = DeleteRecordsState.Idle)
        }
    }
}
