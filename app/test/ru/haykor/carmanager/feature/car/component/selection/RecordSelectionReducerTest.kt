package ru.haykor.carmanager.feature.car.component.selection

import org.junit.Test
import ru.haykor.carmanager.core.domain.ServiceBundleId
import ru.haykor.carmanager.core.domain.ServiceRecordId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecordSelectionReducerTest {

    private val id1 = TimelineSelectionKey.Record(ServiceRecordId.random())
    private val id2 = TimelineSelectionKey.Bundle(ServiceBundleId.random())

    @Test
    fun `ItemSelected adds key and activates selection mode`() {
        val next = RecordSelectionReducer.reduce(
            RecordSelectionState(),
            RecordSelectionMutation.ItemSelected(id1)
        )

        assertEquals(setOf(id1), next.selectedKeys)
        assertTrue(next.isSelectionMode)
    }

    @Test
    fun `ItemDeselected removes key while keeping remaining selection`() {
        val initial = RecordSelectionState(selectedKeys = setOf(id1, id2))

        val next = RecordSelectionReducer.reduce(initial, RecordSelectionMutation.ItemDeselected(id1))

        assertEquals(setOf(id2), next.selectedKeys)
        assertTrue(next.isSelectionMode)
    }

    @Test
    fun `ItemDeselected on last item exits selection mode and resets deleteState`() {
        val initial = RecordSelectionState(
            selectedKeys = setOf(id1),
            deleteState = DeleteRecordsState.Confirming
        )

        val next = RecordSelectionReducer.reduce(initial, RecordSelectionMutation.ItemDeselected(id1))

        assertTrue(next.selectedKeys.isEmpty())
        assertFalse(next.isSelectionMode)
        assertEquals(DeleteRecordsState.Idle, next.deleteState)
    }

    @Test
    fun `SelectionCleared resets selectedKeys and deleteState`() {
        val initial = RecordSelectionState(
            selectedKeys = setOf(id1, id2),
            deleteState = DeleteRecordsState.Confirming
        )

        val next = RecordSelectionReducer.reduce(initial, RecordSelectionMutation.SelectionCleared)

        assertEquals(RecordSelectionState(), next)
    }

    @Test
    fun `PrunedToAvailable keeps only available keys and preserves Confirming when non-empty`() {
        val initial = RecordSelectionState(
            selectedKeys = setOf(id1, id2),
            deleteState = DeleteRecordsState.Confirming
        )

        val next = RecordSelectionReducer.reduce(
            initial,
            RecordSelectionMutation.PrunedToAvailable(setOf(id2))
        )

        assertEquals(setOf(id2), next.selectedKeys)
        assertEquals(DeleteRecordsState.Confirming, next.deleteState)
    }

    @Test
    fun `PrunedToAvailable closes Confirming dialog when selection becomes empty`() {
        val initial = RecordSelectionState(
            selectedKeys = setOf(id1),
            deleteState = DeleteRecordsState.Confirming
        )

        val next = RecordSelectionReducer.reduce(
            initial,
            RecordSelectionMutation.PrunedToAvailable(emptySet())
        )

        assertTrue(next.selectedKeys.isEmpty())
        assertEquals(DeleteRecordsState.Idle, next.deleteState)
    }

    @Test
    fun `PrunedToAvailable preserves selectedKeys and Deleting state while deleting`() {
        val initial = RecordSelectionState(
            selectedKeys = setOf(id1, id2),
            deleteState = DeleteRecordsState.Deleting
        )

        val next = RecordSelectionReducer.reduce(
            initial,
            RecordSelectionMutation.PrunedToAvailable(emptySet())
        )

        assertEquals(setOf(id1, id2), next.selectedKeys)
        assertTrue(next.isSelectionMode)
        assertEquals(DeleteRecordsState.Deleting, next.deleteState)
    }

    @Test
    fun `DeleteFailed resets deleteState and prunes selectedKeys against availableKeys`() {
        val initial = RecordSelectionState(
            selectedKeys = setOf(id1, id2),
            deleteState = DeleteRecordsState.Deleting
        )

        val next = RecordSelectionReducer.reduce(
            initial,
            RecordSelectionMutation.DeleteFailed(setOf(id2))
        )

        assertEquals(setOf(id2), next.selectedKeys)
        assertTrue(next.isSelectionMode)
        assertEquals(DeleteRecordsState.Idle, next.deleteState)
    }

    @Test
    fun `DeleteFailed exits selection mode when no available keys remain`() {
        val initial = RecordSelectionState(
            selectedKeys = setOf(id1),
            deleteState = DeleteRecordsState.Deleting
        )

        val next = RecordSelectionReducer.reduce(
            initial,
            RecordSelectionMutation.DeleteFailed(emptySet())
        )

        assertTrue(next.selectedKeys.isEmpty())
        assertFalse(next.isSelectionMode)
        assertEquals(DeleteRecordsState.Idle, next.deleteState)
    }

    @Test
    fun `DeleteFailed preserves selectedKeys when availableKeys is null`() {
        val initial = RecordSelectionState(
            selectedKeys = setOf(id1, id2),
            deleteState = DeleteRecordsState.Deleting
        )

        val next = RecordSelectionReducer.reduce(
            initial,
            RecordSelectionMutation.DeleteFailed(availableKeys = null)
        )

        assertEquals(setOf(id1, id2), next.selectedKeys)
        assertEquals(DeleteRecordsState.Idle, next.deleteState)
    }

    @Test
    fun `DeleteStateChanged ignores Confirming when selectedKeys is empty`() {
        val initial = RecordSelectionState()

        val next = RecordSelectionReducer.reduce(
            initial,
            RecordSelectionMutation.DeleteStateChanged(DeleteRecordsState.Confirming)
        )

        assertEquals(DeleteRecordsState.Idle, next.deleteState)
    }

    @Test
    fun `DeleteSucceeded resets selectedKeys and deleteState`() {
        val initial = RecordSelectionState(
            selectedKeys = setOf(id1),
            deleteState = DeleteRecordsState.Deleting
        )

        val next = RecordSelectionReducer.reduce(initial, RecordSelectionMutation.DeleteSucceeded)

        assertEquals(RecordSelectionState(), next)
    }
}
