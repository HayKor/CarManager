package ru.haykor.carmanager.feature.serviceEditor.component

import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.backhandler.BackDispatcher
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import org.junit.After
import org.junit.Before
import org.junit.Test
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.fixtures.FakeAttachmentRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeCarRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeReminderRuleRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeReminderScheduler
import ru.haykor.carmanager.core.domain.fixtures.FakeServiceCategoryRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeServiceRecordRepository
import ru.haykor.carmanager.core.domain.fixtures.aCar
import ru.haykor.carmanager.core.domain.fixtures.aCategory
import ru.haykor.carmanager.core.domain.fixtures.aRecord
import ru.haykor.carmanager.core.domain.fixtures.anAttachment
import ru.haykor.carmanager.core.domain.fixtures.clock
import ru.haykor.carmanager.core.domain.fixtures.recordParser
import ru.haykor.carmanager.core.domain.model.AttachmentKind
import ru.haykor.carmanager.core.domain.model.EditorMode
import ru.haykor.carmanager.core.domain.model.RecordField
import ru.haykor.carmanager.core.domain.model.ReminderRule
import ru.haykor.carmanager.core.domain.policy.AttachmentPolicy
import ru.haykor.carmanager.core.domain.policy.UnlimitedAttachmentPolicy
import ru.haykor.carmanager.core.domain.usecase.GetInitialServiceEditorDataUseCase
import ru.haykor.carmanager.core.domain.usecase.SaveServiceRecordUseCase
import ru.haykor.carmanager.core.result.DataResult
import ru.haykor.carmanager.feature.serviceEditor.component.ServiceEditorState.Form
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultServiceEditorComponentTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val carId = CarId("car")
    private val category = aCategory(id = ServiceCategoryId("category"), name = "Maintenance")
    private val otherCategory = aCategory(id = ServiceCategoryId("other"), name = "Tires")
    private val rule = ReminderRule(
        categoryId = category.id,
        carId = null,
        intervalKm = 10_000,
        intervalMonths = 12,
        enabled = true
    )
    private val otherRule = ReminderRule(
        categoryId = otherCategory.id,
        carId = null,
        intervalKm = 5_000,
        intervalMonths = 6,
        enabled = true
    )
    private val car = aCar(id = carId, mileage = 100_000)
    private val storedImage = anAttachment(kind = AttachmentKind.IMAGE, relativePath = STORED_PHOTO, sortOrder = 0)
    private val existingRecord = aRecord(
        id = ServiceRecordId("record"),
        carId = carId,
        categoryId = category.id,
        atMileage = 90_000,
        date = 0L
    )
    private val editableRecord = aRecord(
        id = ServiceRecordId("editable-record"),
        carId = carId,
        categoryId = category.id,
        atMileage = car.mileage,
        date = 0L
    )

    private val carRepository = FakeCarRepository(listOf(car))
    private val recordRepository = FakeServiceRecordRepository(
        initial = listOf(existingRecord, editableRecord),
        category = category,
        initialAttachments = mapOf(
            existingRecord.id to listOf(storedImage),
            editableRecord.id to listOf(storedImage)
        )
    )
    private val categoryRepository = FakeServiceCategoryRepository(listOf(category, otherCategory))
    private val attachmentRepository = FakeAttachmentRepository()
    private val reminderScheduler = FakeReminderScheduler()
    private var closeCount: Int = 0

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `create mode starts clean`() = runTest(dispatcher) {
        val component = createComponent()

        val state = component.state.value
        assertIs<Form>(state)
        assertEquals(state.initialInput, state.input)
        assertFalse(state.isDirty)
    }

    @Test
    fun `edit mode loads the record and restores stored attachments`() = runTest(dispatcher) {
        val component = createComponent(mode = EditorMode.Edit(existingRecord.id))

        val state = component.state.value
        assertIs<Form>(state)
        assertEquals(existingRecord.atMileage.toString(), state.input.atMileage)
        assertEquals(listOf(storedImage), state.input.attachments)
        assertFalse(state.isDirty)
    }

    @Test
    fun `picking image and pdf appends both in order and makes form dirty`() = runTest(dispatcher) {
        val component = createComponent()

        component.accept(ServiceEditorIntent.AttachmentPicked("picked.jpg", AttachmentKind.IMAGE))
        component.accept(ServiceEditorIntent.AttachmentPicked("receipt.pdf", AttachmentKind.PDF))

        val state = component.state.value as Form
        assertEquals(2, state.input.attachments.size)
        assertEquals(listOf(AttachmentKind.IMAGE, AttachmentKind.PDF), state.input.attachments.map { it.kind })
        assertEquals(listOf(0, 1), state.input.attachments.map { it.sortOrder })
        assertTrue(state.isDirty)
    }

    @Test
    fun `attachment policy maxCount prevents adding beyond limit`() = runTest(dispatcher) {
        val policy = object : AttachmentPolicy {
            override val maxCount: Int = 1
            override val allowedKinds: Set<AttachmentKind> = setOf(AttachmentKind.IMAGE, AttachmentKind.PDF)
        }
        val component = createComponent(policy = policy)

        component.accept(ServiceEditorIntent.AttachmentPicked("first.jpg", AttachmentKind.IMAGE))
        component.accept(ServiceEditorIntent.AttachmentPicked("second.pdf", AttachmentKind.PDF))

        val state = component.state.value as Form
        assertEquals(1, state.input.attachments.size)
        assertFalse(state.canAddAttachment)
        assertEquals(1, attachmentRepository.imported.size)
    }

    @Test
    fun `failed import keeps stored attachments and emits event`() = runTest(dispatcher) {
        attachmentRepository.importResult = DataResult.Failure(DataError.Local.Unknown)
        val component = createComponent(mode = EditorMode.Edit(existingRecord.id))

        component.accept(ServiceEditorIntent.AttachmentPicked("picked.jpg", AttachmentKind.IMAGE))

        val state = component.state.value as Form
        assertEquals(listOf(storedImage), state.input.attachments)
        assertFalse(state.isImporting)
        assertEquals(ServiceEditorEvent.AttachmentImportFailed(DataError.Local.Unknown), component.events.first())
    }

    @Test
    fun `save during import is ignored until import finishes`() = runTest(dispatcher) {
        val gate = attachmentRepository.gateImport("picked.jpg")
        val component = createComponent()

        component.accept(ServiceEditorIntent.AttachmentPicked("picked.jpg", AttachmentKind.IMAGE))
        component.accept(ServiceEditorIntent.SaveClicked)

        assertTrue(recordRepository.created.isEmpty())
        assertEquals(0, closeCount)

        gate.complete(Unit)
        component.accept(ServiceEditorIntent.SaveClicked)

        assertEquals(1, recordRepository.created.size)
        assertEquals(
            listOf("attachments/img_1.jpg"),
            recordRepository.created.single().attachments.map {
                it.relativePath
            }
        )
        assertEquals(1, closeCount)
    }

    @Test
    fun `discarding an edit deletes only newly imported files`() = runTest(dispatcher) {
        val component = createComponent(mode = EditorMode.Edit(existingRecord.id))
        component.accept(ServiceEditorIntent.AttachmentPicked("picked.jpg", AttachmentKind.IMAGE))
        component.accept(ServiceEditorIntent.BackClicked)
        component.accept(ServiceEditorIntent.DialogIgnoreClicked)

        assertEquals(listOf(listOf("attachments/img_1.jpg")), attachmentRepository.deletedFiles)
        assertTrue(attachmentRepository.deletedFiles.flatten().none { it == STORED_PHOTO })
        assertEquals(1, closeCount)
    }

    @Test
    fun `removing stored attachment and saving deletes it only after commit`() = runTest(dispatcher) {
        val component = createComponent(mode = EditorMode.Edit(editableRecord.id))

        component.accept(ServiceEditorIntent.AttachmentRemoved(storedImage.id))
        assertTrue(attachmentRepository.deletedFiles.isEmpty())

        component.accept(ServiceEditorIntent.SaveClicked)

        assertTrue(recordRepository.updated.single().second.attachments.isEmpty())
        assertEquals(listOf(listOf(STORED_PHOTO)), attachmentRepository.deletedFiles)
        assertEquals(1, closeCount)
    }

    @Test
    fun `removing newly imported attachment then backing out deletes orphan without dialog`() = runTest(dispatcher) {
        val backDispatcher = BackDispatcher()
        val component = createComponent(backDispatcher = backDispatcher)
        component.accept(ServiceEditorIntent.AttachmentPicked("picked.jpg", AttachmentKind.IMAGE))
        val addedId = (component.state.value as Form).input.attachments.single().id
        component.accept(ServiceEditorIntent.AttachmentRemoved(addedId))

        assertFalse((component.state.value as Form).isDirty)
        assertTrue(backDispatcher.back())

        assertEquals(listOf(listOf("attachments/img_1.jpg")), attachmentRepository.deletedFiles)
        assertEquals(1, closeCount)
    }

    @Test
    fun `deleting record cleans up stored attachments and session imports`() = runTest(dispatcher) {
        val component = createComponent(mode = EditorMode.Edit(existingRecord.id))
        component.accept(ServiceEditorIntent.AttachmentPicked("picked.pdf", AttachmentKind.PDF))

        component.accept(ServiceEditorIntent.DeleteClicked)

        assertEquals(setOf(STORED_PHOTO, "attachments/doc_1.pdf"), attachmentRepository.deletedFiles.single().toSet())
        assertEquals(1, reminderScheduler.immediateChecks)
        assertEquals(1, closeCount)
    }

    @Test
    fun `tapping image opens viewer with all image paths at tapped index`() = runTest(dispatcher) {
        var openedPaths: List<String>? = null
        var openedIndex = -1
        val component = createComponent(
            onOpenImages = { paths, index ->
                openedPaths = paths
                openedIndex = index
            }
        )
        component.accept(ServiceEditorIntent.AttachmentPicked("1.jpg", AttachmentKind.IMAGE))
        component.accept(ServiceEditorIntent.AttachmentPicked("doc.pdf", AttachmentKind.PDF))
        component.accept(ServiceEditorIntent.AttachmentPicked("2.jpg", AttachmentKind.IMAGE))

        val attachments = (component.state.value as Form).input.attachments
        component.accept(ServiceEditorIntent.AttachmentClicked(attachments[2]))

        assertEquals(listOf("attachments/img_1.jpg", "attachments/img_3.jpg"), openedPaths)
        assertEquals(1, openedIndex)
    }

    @Test
    fun `tapping pdf when no viewer installed emits PdfOpenFailed`() = runTest(dispatcher) {
        val component = createComponent(onOpenPdf = { false })
        component.accept(ServiceEditorIntent.AttachmentPicked("doc.pdf", AttachmentKind.PDF))
        val pdf = (component.state.value as Form).input.attachments.single()

        component.accept(ServiceEditorIntent.AttachmentClicked(pdf))

        assertEquals(ServiceEditorEvent.PdfOpenFailed, component.events.first())
    }

    @Test
    fun `next due rule prefill and category reset still work`() = runTest(dispatcher) {
        val component = createComponent(rules = listOf(rule, otherRule))
        component.accept(ServiceEditorIntent.FieldChanged(RecordField.NEXT_DUE_KM, "115000"))
        component.accept(ServiceEditorIntent.CategoryPicked(otherCategory.id))

        val state = component.state.value as Form
        assertEquals("", state.input.nextDueKm)
        assertEquals("105000", state.nextDue.kmText)
    }

    private fun expectedDueDate(date: Long, months: Int): Long {
        val zone = TimeZone.currentSystemDefault()
        return Instant.fromEpochMilliseconds(date).toLocalDateTime(zone).date
            .plus(months, DateTimeUnit.MONTH)
            .atStartOfDayIn(zone)
            .toEpochMilliseconds()
    }

    private fun createComponent(
        mode: EditorMode = EditorMode.Create(carId),
        lifecycleRegistry: LifecycleRegistry = LifecycleRegistry(),
        backDispatcher: BackDispatcher = BackDispatcher(),
        records: FakeServiceRecordRepository = recordRepository,
        rules: List<ReminderRule> = emptyList(),
        policy: AttachmentPolicy = UnlimitedAttachmentPolicy(),
        onOpenImages: (List<String>, Int) -> Unit = { _, _ -> },
        onOpenPdf: (String) -> Boolean = { true }
    ) = DefaultServiceEditorComponent(
        componentContext = DefaultComponentContext(lifecycleRegistry, backHandler = backDispatcher),
        editorMode = mode,
        getInitialServiceEditorData = GetInitialServiceEditorDataUseCase(
            carRepository,
            records,
            categoryRepository,
            FakeReminderRuleRepository(rules),
            clock
        ),
        saveServiceRecord = SaveServiceRecordUseCase(records, carRepository, recordParser),
        recordRepo = records,
        attachmentRepo = attachmentRepository,
        attachmentPolicy = policy,
        scheduler = reminderScheduler,
        onBack = { closeCount++ },
        onOpenImages = onOpenImages,
        onOpenPdf = onOpenPdf
    )

    private companion object {
        const val STORED_PHOTO = "photo/stored.jpg"
    }
}
