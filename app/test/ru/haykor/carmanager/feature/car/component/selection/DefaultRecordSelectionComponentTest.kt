package ru.haykor.carmanager.feature.car.component.selection

import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.backhandler.BackDispatcher
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.resume
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.fixtures.FakePhotoRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeReminderScheduler
import ru.haykor.carmanager.core.domain.fixtures.FakeServiceRecordRepository
import ru.haykor.carmanager.core.domain.fixtures.aCategory
import ru.haykor.carmanager.core.domain.fixtures.aRecord
import ru.haykor.carmanager.core.domain.usecase.DeleteServiceRecordsUseCase
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultRecordSelectionComponentTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val lifecycle = LifecycleRegistry().apply { resume() }
    private val category = aCategory()
    private val record1 = aRecord(categoryId = category.id, photoUri = "photo/1.jpg")
    private val record2 = aRecord(categoryId = category.id)
    private lateinit var recordRepository: FakeServiceRecordRepository
    private lateinit var photoRepository: FakePhotoRepository
    private lateinit var scheduler: FakeReminderScheduler
    private lateinit var availableIds: MutableStateFlow<Set<ServiceRecordId>>
    private lateinit var backDispatcher: BackDispatcher
    private val openedRecords = mutableListOf<ServiceRecordId>()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        recordRepository = FakeServiceRecordRepository(listOf(record1, record2), category)
        photoRepository = FakePhotoRepository()
        scheduler = FakeReminderScheduler()
        availableIds = MutableStateFlow(setOf(record1.id, record2.id))
        backDispatcher = BackDispatcher()
        openedRecords.clear()
    }

    @After
    fun tearDown() {
        lifecycle.destroy()
        Dispatchers.resetMain()
    }

    @Test
    fun `click outside selection mode opens record`() = runTest(dispatcher) {
        val component = createComponent()

        component.accept(RecordSelectionIntent.RecordClicked(record1.id))

        assertEquals(listOf(record1.id), openedRecords)
        assertFalse(component.state.value.isSelectionMode)
    }

    @Test
    fun `long click enters selection mode and selects record`() = runTest(dispatcher) {
        val component = createComponent()

        component.accept(RecordSelectionIntent.RecordLongClicked(record1.id))

        assertTrue(component.state.value.isSelectionMode)
        assertEquals(setOf(record1.id), component.state.value.selectedIds)
        assertTrue(openedRecords.isEmpty())
    }

    @Test
    fun `click inside selection mode toggles selection without opening record`() = runTest(dispatcher) {
        val component = createComponent()

        component.accept(RecordSelectionIntent.RecordLongClicked(record1.id))
        component.accept(RecordSelectionIntent.RecordClicked(record2.id))
        assertEquals(setOf(record1.id, record2.id), component.state.value.selectedIds)

        component.accept(RecordSelectionIntent.RecordClicked(record1.id))
        assertEquals(setOf(record2.id), component.state.value.selectedIds)

        component.accept(RecordSelectionIntent.RecordClicked(record2.id))
        assertFalse(component.state.value.isSelectionMode)
        assertTrue(openedRecords.isEmpty())
    }

    @Test
    fun `long click on already selected record keeps it selected`() = runTest(dispatcher) {
        val component = createComponent()

        component.accept(RecordSelectionIntent.RecordLongClicked(record1.id))
        component.accept(RecordSelectionIntent.RecordLongClicked(record1.id))

        assertEquals(setOf(record1.id), component.state.value.selectedIds)
    }

    @Test
    fun `clear button exits selection mode`() = runTest(dispatcher) {
        val component = createComponent()
        component.accept(RecordSelectionIntent.RecordLongClicked(record1.id))

        component.accept(RecordSelectionIntent.ClearSelectionClicked)

        assertFalse(component.state.value.isSelectionMode)
        assertTrue(component.state.value.selectedIds.isEmpty())
    }

    @Test
    fun `back press clears selection only when selection mode is active`() = runTest(dispatcher) {
        val component = createComponent()

        assertFalse(backDispatcher.back())

        component.accept(RecordSelectionIntent.RecordLongClicked(record1.id))
        assertTrue(backDispatcher.back())
        assertFalse(component.state.value.isSelectionMode)
        assertFalse(backDispatcher.back())
    }

    @Test
    fun `confirm delete deletes selected records and clears selection on success`() = runTest(dispatcher) {
        val component = createComponent()
        val events = mutableListOf<RecordSelectionEvent>()
        backgroundScope.launch { component.events.toList(events) }

        component.accept(RecordSelectionIntent.RecordLongClicked(record1.id))
        component.accept(RecordSelectionIntent.DeleteClicked)
        assertTrue(component.state.value.isConfirmingDelete)

        component.accept(RecordSelectionIntent.DeleteConfirmed)

        assertEquals(listOf(setOf(record1.id)), recordRepository.deletedBatches)
        assertEquals(listOf(listOf("photo/1.jpg")), photoRepository.deleted)
        assertFalse(component.state.value.isSelectionMode)
        assertEquals(DeleteRecordsState.Idle, component.state.value.deleteState)
        assertTrue(events.isEmpty())
    }

    @Test
    fun `double tap on confirm deletes once and ignores interactions while deleting`() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        recordRepository.deleteGate = gate
        val component = createComponent()

        component.accept(RecordSelectionIntent.RecordLongClicked(record1.id))
        component.accept(RecordSelectionIntent.DeleteClicked)
        component.accept(RecordSelectionIntent.DeleteConfirmed)
        component.accept(RecordSelectionIntent.DeleteConfirmed)
        component.accept(RecordSelectionIntent.RecordClicked(record2.id))
        component.accept(RecordSelectionIntent.RecordLongClicked(record2.id))
        component.accept(RecordSelectionIntent.ClearSelectionClicked)
        assertTrue(component.state.value.isDeleting)
        assertTrue(backDispatcher.back())
        assertTrue(component.state.value.isDeleting)
        assertEquals(setOf(record1.id), component.state.value.selectedIds)

        gate.complete(Unit)

        assertEquals(1, recordRepository.deletedBatches.size)
        assertFalse(component.state.value.isDeleting)
        assertFalse(component.state.value.isSelectionMode)
    }

    @Test
    fun `delete failure restores Idle state, preserves selection, and emits error event`() = runTest(dispatcher) {
        recordRepository.writeError = DataError.Local.Unknown
        val component = createComponent()
        val events = mutableListOf<RecordSelectionEvent>()
        backgroundScope.launch { component.events.toList(events) }

        component.accept(RecordSelectionIntent.RecordLongClicked(record1.id))
        component.accept(RecordSelectionIntent.DeleteClicked)
        component.accept(RecordSelectionIntent.DeleteConfirmed)

        assertEquals(DeleteRecordsState.Idle, component.state.value.deleteState)
        assertEquals(setOf(record1.id), component.state.value.selectedIds)
        assertEquals(
            listOf<RecordSelectionEvent>(RecordSelectionEvent.DeleteFailed(DataError.Local.Unknown)),
            events
        )
    }

    @Test
    fun `availableRecordIds emission prunes vanished ids and dismisses confirmation dialog`() = runTest(dispatcher) {
        val component = createComponent()

        component.accept(RecordSelectionIntent.RecordLongClicked(record1.id))
        component.accept(RecordSelectionIntent.RecordClicked(record2.id))
        component.accept(RecordSelectionIntent.DeleteClicked)
        assertTrue(component.state.value.isConfirmingDelete)

        availableIds.value = setOf(record2.id)
        assertEquals(setOf(record2.id), component.state.value.selectedIds)
        assertTrue(component.state.value.isConfirmingDelete)

        availableIds.value = emptySet()
        assertTrue(component.state.value.selectedIds.isEmpty())
        assertEquals(DeleteRecordsState.Idle, component.state.value.deleteState)
    }

    @Test
    fun `availableRecordIds emission mid-delete keeps selection active until delete succeeds`() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        recordRepository.deleteGate = gate
        val component = createComponent()

        component.accept(RecordSelectionIntent.RecordLongClicked(record1.id))
        component.accept(RecordSelectionIntent.DeleteClicked)
        component.accept(RecordSelectionIntent.DeleteConfirmed)

        // Room emits updated list before photo cleanup / scheduler finish
        availableIds.value = setOf(record2.id)
        assertTrue(component.state.value.isDeleting)
        assertTrue(component.state.value.isSelectionMode)
        assertEquals(1, component.state.value.selectedCount)
        assertTrue(backDispatcher.back())
        assertTrue(component.state.value.isSelectionMode)

        gate.complete(Unit)

        assertFalse(component.state.value.isDeleting)
        assertFalse(component.state.value.isSelectionMode)
        assertEquals(0, component.state.value.selectedCount)
    }

    @Test
    fun `delete failure re-prunes selectedIds against latest availableRecordIds`() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        recordRepository.deleteGate = gate
        recordRepository.writeError = DataError.Local.Unknown
        val component = createComponent()
        val events = mutableListOf<RecordSelectionEvent>()
        backgroundScope.launch { component.events.toList(events) }

        component.accept(RecordSelectionIntent.RecordLongClicked(record1.id))
        component.accept(RecordSelectionIntent.RecordClicked(record2.id))
        component.accept(RecordSelectionIntent.DeleteClicked)
        component.accept(RecordSelectionIntent.DeleteConfirmed)

        availableIds.value = setOf(record2.id)
        assertEquals(setOf(record1.id, record2.id), component.state.value.selectedIds)

        gate.complete(Unit)

        assertEquals(DeleteRecordsState.Idle, component.state.value.deleteState)
        assertEquals(setOf(record2.id), component.state.value.selectedIds)
        assertEquals(
            listOf<RecordSelectionEvent>(RecordSelectionEvent.DeleteFailed(DataError.Local.Unknown)),
            events
        )
    }

    private fun createComponent(): DefaultRecordSelectionComponent = DefaultRecordSelectionComponent(
        componentContext = DefaultComponentContext(lifecycle, backHandler = backDispatcher),
        availableRecordIds = availableIds,
        deleteServiceRecords = DeleteServiceRecordsUseCase(recordRepository, photoRepository, scheduler),
        onOpenRecord = { openedRecords += it }
    )
}
