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
import ru.haykor.carmanager.core.domain.ServiceBundleId
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.fixtures.FakeAttachmentRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeReminderScheduler
import ru.haykor.carmanager.core.domain.fixtures.FakeServiceBundleRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeServiceRecordRepository
import ru.haykor.carmanager.core.domain.fixtures.aBundle
import ru.haykor.carmanager.core.domain.fixtures.aBundleDetails
import ru.haykor.carmanager.core.domain.fixtures.aCategory
import ru.haykor.carmanager.core.domain.fixtures.aRecord
import ru.haykor.carmanager.core.domain.fixtures.anAttachment
import ru.haykor.carmanager.core.domain.usecase.DeleteTimelineItemsUseCase
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultRecordSelectionComponentTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val lifecycle = LifecycleRegistry().apply { resume() }
    private val category = aCategory()
    private val record1 = aRecord(categoryId = category.id)
    private val record2 = aRecord(categoryId = category.id)
    private val bundle1 = aBundleDetails(
        bundle = aBundle(),
        attachments = listOf(anAttachment(relativePath = "attachments/bundle.pdf"))
    )
    private val key1 = TimelineSelectionKey.Record(record1.id)
    private val key2 = TimelineSelectionKey.Record(record2.id)
    private val bundleKey = TimelineSelectionKey.Bundle(bundle1.bundle.id)

    private lateinit var recordRepository: FakeServiceRecordRepository
    private lateinit var bundleRepository: FakeServiceBundleRepository
    private lateinit var attachmentRepository: FakeAttachmentRepository
    private lateinit var scheduler: FakeReminderScheduler
    private lateinit var availableKeys: MutableStateFlow<Set<TimelineSelectionKey>>
    private lateinit var backDispatcher: BackDispatcher
    private val openedRecords = mutableListOf<ServiceRecordId>()
    private val openedBundles = mutableListOf<ServiceBundleId>()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        recordRepository = FakeServiceRecordRepository(
            initial = listOf(record1, record2),
            category = category,
            initialAttachments = mapOf(record1.id to listOf(anAttachment(relativePath = "photo/1.jpg")))
        )
        bundleRepository = FakeServiceBundleRepository(
            initial = listOf(bundle1),
            recordRepository = recordRepository
        )
        attachmentRepository = FakeAttachmentRepository()
        scheduler = FakeReminderScheduler()
        availableKeys = MutableStateFlow(setOf(key1, key2, bundleKey))
        backDispatcher = BackDispatcher()
        openedRecords.clear()
        openedBundles.clear()
    }

    @After
    fun tearDown() {
        lifecycle.destroy()
        Dispatchers.resetMain()
    }

    @Test
    fun `click outside selection mode opens record or bundle`() = runTest(dispatcher) {
        val component = createComponent()

        component.accept(RecordSelectionIntent.ItemClicked(key1))
        component.accept(RecordSelectionIntent.ItemClicked(bundleKey))

        assertEquals(listOf(record1.id), openedRecords)
        assertEquals(listOf(bundle1.bundle.id), openedBundles)
        assertFalse(component.state.value.isSelectionMode)
    }

    @Test
    fun `long click enters selection mode and selects item`() = runTest(dispatcher) {
        val component = createComponent()

        component.accept(RecordSelectionIntent.ItemLongClicked(key1))

        assertTrue(component.state.value.isSelectionMode)
        assertEquals(setOf(key1), component.state.value.selectedKeys)
        assertTrue(openedRecords.isEmpty())
    }

    @Test
    fun `click inside selection mode toggles mixed records and bundles without opening`() = runTest(dispatcher) {
        val component = createComponent()

        component.accept(RecordSelectionIntent.ItemLongClicked(key1))
        component.accept(RecordSelectionIntent.ItemClicked(bundleKey))
        assertEquals(setOf(key1, bundleKey), component.state.value.selectedKeys)

        component.accept(RecordSelectionIntent.ItemClicked(key1))
        assertEquals(setOf(bundleKey), component.state.value.selectedKeys)

        component.accept(RecordSelectionIntent.ItemClicked(bundleKey))
        assertFalse(component.state.value.isSelectionMode)
        assertTrue(openedRecords.isEmpty())
        assertTrue(openedBundles.isEmpty())
    }

    @Test
    fun `back press clears selection only when selection mode is active`() = runTest(dispatcher) {
        val component = createComponent()

        assertFalse(backDispatcher.back())

        component.accept(RecordSelectionIntent.ItemLongClicked(key1))
        assertTrue(backDispatcher.back())
        assertFalse(component.state.value.isSelectionMode)
        assertFalse(backDispatcher.back())
    }

    @Test
    fun `confirm delete deletes mixed records and bundles and cleans up attachments`() = runTest(dispatcher) {
        val component = createComponent()
        val events = mutableListOf<RecordSelectionEvent>()
        backgroundScope.launch { component.events.toList(events) }

        component.accept(RecordSelectionIntent.ItemLongClicked(key1))
        component.accept(RecordSelectionIntent.ItemClicked(bundleKey))
        component.accept(RecordSelectionIntent.DeleteClicked)
        assertTrue(component.state.value.isConfirmingDelete)

        component.accept(RecordSelectionIntent.DeleteConfirmed)

        assertEquals(listOf(setOf(record1.id) to setOf(bundle1.bundle.id)), bundleRepository.deletedTimelineBatches)
        assertEquals(listOf(listOf("photo/1.jpg", "attachments/bundle.pdf")), attachmentRepository.deletedFiles)
        assertEquals(1, scheduler.immediateChecks)
        assertFalse(component.state.value.isSelectionMode)
        assertEquals(DeleteRecordsState.Idle, component.state.value.deleteState)
        assertTrue(events.isEmpty())
    }

    @Test
    fun `double tap on confirm deletes once and ignores interactions while deleting`() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        bundleRepository.deleteGate = gate
        val component = createComponent()

        component.accept(RecordSelectionIntent.ItemLongClicked(key1))
        component.accept(RecordSelectionIntent.DeleteClicked)
        component.accept(RecordSelectionIntent.DeleteConfirmed)
        component.accept(RecordSelectionIntent.DeleteConfirmed)
        component.accept(RecordSelectionIntent.ItemClicked(key2))
        component.accept(RecordSelectionIntent.ClearSelectionClicked)
        assertTrue(component.state.value.isDeleting)
        assertTrue(backDispatcher.back())
        assertEquals(setOf(key1), component.state.value.selectedKeys)

        gate.complete(Unit)

        assertEquals(1, bundleRepository.deletedTimelineBatches.size)
        assertFalse(component.state.value.isDeleting)
        assertFalse(component.state.value.isSelectionMode)
    }

    @Test
    fun `delete failure restores Idle state, preserves selection, and emits error event`() = runTest(dispatcher) {
        bundleRepository.writeError = DataError.Local.Unknown
        val component = createComponent()
        val events = mutableListOf<RecordSelectionEvent>()
        backgroundScope.launch { component.events.toList(events) }

        component.accept(RecordSelectionIntent.ItemLongClicked(key1))
        component.accept(RecordSelectionIntent.DeleteClicked)
        component.accept(RecordSelectionIntent.DeleteConfirmed)

        assertEquals(DeleteRecordsState.Idle, component.state.value.deleteState)
        assertEquals(setOf(key1), component.state.value.selectedKeys)
        assertEquals(
            listOf<RecordSelectionEvent>(RecordSelectionEvent.DeleteFailed(DataError.Local.Unknown)),
            events
        )
    }

    @Test
    fun `availableKeys emission prunes vanished keys and dismisses confirmation dialog`() = runTest(dispatcher) {
        val component = createComponent()

        component.accept(RecordSelectionIntent.ItemLongClicked(key1))
        component.accept(RecordSelectionIntent.ItemClicked(key2))
        component.accept(RecordSelectionIntent.DeleteClicked)
        assertTrue(component.state.value.isConfirmingDelete)

        availableKeys.value = setOf(key2)
        assertEquals(setOf(key2), component.state.value.selectedKeys)
        assertTrue(component.state.value.isConfirmingDelete)

        availableKeys.value = emptySet()
        assertTrue(component.state.value.selectedKeys.isEmpty())
        assertEquals(DeleteRecordsState.Idle, component.state.value.deleteState)
    }

    private fun createComponent(): DefaultRecordSelectionComponent = DefaultRecordSelectionComponent(
        componentContext = DefaultComponentContext(lifecycle, backHandler = backDispatcher),
        availableKeys = availableKeys,
        deleteTimelineItems = DeleteTimelineItemsUseCase(bundleRepository, attachmentRepository, scheduler),
        onOpenRecord = { openedRecords += it },
        onOpenBundle = { openedBundles += it }
    )
}
