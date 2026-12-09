package ru.haykor.carmanager.feature.car.component.selection

import org.junit.Test
import ru.haykor.carmanager.core.domain.ServiceRecordId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecordSelectionReducerTest {

    private val id1 = ServiceRecordId.random()
    private val id2 = ServiceRecordId.random()

    @Test
    fun `RecordSelected adds id and activates selection mode`() {
        val next = RecordSelectionReducer.reduce(
            RecordSelectionState(),
            RecordSelectionMutation.RecordSelected(id1)
        )

        assertEquals(setOf(id1), next.selectedIds)
        assertTrue(next.isSelectionMode)
    }

    @Test
    fun `RecordDeselected removes id while keeping remaining selection`() {
        val initial = RecordSelectionState(selectedIds = setOf(id1, id2))

        val next = RecordSelectionReducer.reduce(initial, RecordSelectionMutation.RecordDeselected(id1))

        assertEquals(setOf(id2), next.selectedIds)
        assertTrue(next.isSelectionMode)
    }

    @Test
    fun `RecordDeselected on last item exits selection mode and resets deleteState`() {
        val initial = RecordSelectionState(
            selectedIds = setOf(id1),
            deleteState = DeleteRecordsState.Confirming
        )

        val next = RecordSelectionReducer.reduce(initial, RecordSelectionMutation.RecordDeselected(id1))

        assertTrue(next.selectedIds.isEmpty())
        assertFalse(next.isSelectionMode)
        assertEquals(DeleteRecordsState.Idle, next.deleteState)
    }

    @Test
    fun `SelectionCleared resets selectedIds and deleteState`() {
        val initial = RecordSelectionState(
            selectedIds = setOf(id1, id2),
            deleteState = DeleteRecordsState.Confirming
        )

        val next = RecordSelectionReducer.reduce(initial, RecordSelectionMutation.SelectionCleared)

        assertEquals(RecordSelectionState(), next)
    }

    @Test
    fun `PrunedToAvailable keeps only available ids and preserves Confirming when non-empty`() {
        val initial = RecordSelectionState(
            selectedIds = setOf(id1, id2),
            deleteState = DeleteRecordsState.Confirming
        )

        val next = RecordSelectionReducer.reduce(
            initial,
            RecordSelectionMutation.PrunedToAvailable(setOf(id2))
        )

        assertEquals(setOf(id2), next.selectedIds)
        assertEquals(DeleteRecordsState.Confirming, next.deleteState)
    }

    @Test
    fun `PrunedToAvailable closes Confirming dialog when selection becomes empty`() {
        val initial = RecordSelectionState(
            selectedIds = setOf(id1),
            deleteState = DeleteRecordsState.Confirming
        )

        val next = RecordSelectionReducer.reduce(
            initial,
            RecordSelectionMutation.PrunedToAvailable(emptySet())
        )

        assertTrue(next.selectedIds.isEmpty())
        assertEquals(DeleteRecordsState.Idle, next.deleteState)
    }

    @Test
    fun `PrunedToAvailable preserves selectedIds and Deleting state while deleting`() {
        val initial = RecordSelectionState(
            selectedIds = setOf(id1, id2),
            deleteState = DeleteRecordsState.Deleting
        )

        val next = RecordSelectionReducer.reduce(
            initial,
            RecordSelectionMutation.PrunedToAvailable(emptySet())
        )

        assertEquals(setOf(id1, id2), next.selectedIds)
        assertTrue(next.isSelectionMode)
        assertEquals(DeleteRecordsState.Deleting, next.deleteState)
    }

    @Test
    fun `DeleteFailed resets deleteState and prunes selectedIds against availableIds`() {
        val initial = RecordSelectionState(
            selectedIds = setOf(id1, id2),
            deleteState = DeleteRecordsState.Deleting
        )

        val next = RecordSelectionReducer.reduce(
            initial,
            RecordSelectionMutation.DeleteFailed(setOf(id2))
        )

        assertEquals(setOf(id2), next.selectedIds)
        assertTrue(next.isSelectionMode)
        assertEquals(DeleteRecordsState.Idle, next.deleteState)
    }

    @Test
    fun `DeleteFailed exits selection mode when no available ids remain`() {
        val initial = RecordSelectionState(
            selectedIds = setOf(id1),
            deleteState = DeleteRecordsState.Deleting
        )

        val next = RecordSelectionReducer.reduce(
            initial,
            RecordSelectionMutation.DeleteFailed(emptySet())
        )

        assertTrue(next.selectedIds.isEmpty())
        assertFalse(next.isSelectionMode)
        assertEquals(DeleteRecordsState.Idle, next.deleteState)
    }

    @Test
    fun `DeleteFailed preserves selectedIds when availableIds is null`() {
        val initial = RecordSelectionState(
            selectedIds = setOf(id1, id2),
            deleteState = DeleteRecordsState.Deleting
        )

        val next = RecordSelectionReducer.reduce(
            initial,
            RecordSelectionMutation.DeleteFailed(availableIds = null)
        )

        assertEquals(setOf(id1, id2), next.selectedIds)
        assertEquals(DeleteRecordsState.Idle, next.deleteState)
    }

    @Test
    fun `DeleteStateChanged ignores Confirming when selectedIds is empty`() {
        val initial = RecordSelectionState()

        val next = RecordSelectionReducer.reduce(
            initial,
            RecordSelectionMutation.DeleteStateChanged(DeleteRecordsState.Confirming)
        )

        assertEquals(DeleteRecordsState.Idle, next.deleteState)
    }

    @Test
    fun `DeleteSucceeded resets selectedIds and deleteState`() {
        val initial = RecordSelectionState(
            selectedIds = setOf(id1),
            deleteState = DeleteRecordsState.Deleting
        )

        val next = RecordSelectionReducer.reduce(initial, RecordSelectionMutation.DeleteSucceeded)

        assertEquals(RecordSelectionState(), next)
    }
}
