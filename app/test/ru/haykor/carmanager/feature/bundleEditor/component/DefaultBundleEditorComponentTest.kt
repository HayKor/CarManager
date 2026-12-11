package ru.haykor.carmanager.feature.bundleEditor.component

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
import org.junit.After
import org.junit.Before
import org.junit.Test
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceBundleDraftParser
import ru.haykor.carmanager.core.domain.ServiceBundleId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.fixtures.FakeAttachmentRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeCarRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeReminderRuleRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeReminderScheduler
import ru.haykor.carmanager.core.domain.fixtures.FakeServiceBundleRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeServiceCategoryRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeServiceRecordRepository
import ru.haykor.carmanager.core.domain.fixtures.aBundle
import ru.haykor.carmanager.core.domain.fixtures.aBundleDetails
import ru.haykor.carmanager.core.domain.fixtures.aCar
import ru.haykor.carmanager.core.domain.fixtures.aCategory
import ru.haykor.carmanager.core.domain.fixtures.aRecord
import ru.haykor.carmanager.core.domain.fixtures.anAttachment
import ru.haykor.carmanager.core.domain.fixtures.clock
import ru.haykor.carmanager.core.domain.model.AttachmentKind
import ru.haykor.carmanager.core.domain.model.BundleEditorMode
import ru.haykor.carmanager.core.domain.model.BundleField
import ru.haykor.carmanager.core.domain.model.BundleItemField
import ru.haykor.carmanager.core.domain.model.ServiceRecordDetails
import ru.haykor.carmanager.core.domain.policy.UnlimitedAttachmentPolicy
import ru.haykor.carmanager.core.domain.usecase.GetInitialBundleEditorDataUseCase
import ru.haykor.carmanager.core.domain.usecase.SaveServiceBundleUseCase
import ru.haykor.carmanager.feature.bundleEditor.component.BundleEditorState.Form
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultBundleEditorComponentTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val carId = CarId("car")
    private val cat1 = aCategory(id = ServiceCategoryId("c1"), name = "Oil Change")
    private val cat2 = aCategory(id = ServiceCategoryId("c2"), name = "Filters")
    private val car = aCar(id = carId, mileage = 60_000L)
    private val storedPdf =
        anAttachment(kind = AttachmentKind.PDF, relativePath = "attachments/stored.pdf", sortOrder = 0)
    private val existingBundleId = ServiceBundleId("bundle-1")
    private val existingBundle = aBundleDetails(
        bundle = aBundle(
            id = existingBundleId,
            carId = carId,
            title = "60k TO",
            date = 1_000L,
            atMileage = 60_000L,
            totalPriceOverride = 12_000L
        ),
        items = listOf(
            ServiceRecordDetails(
                record = aRecord(
                    carId = carId,
                    categoryId = cat1.id,
                    atMileage = 60_000L,
                    date = 1_000L,
                    bundleId = existingBundleId
                ),
                category = cat1
            )
        ),
        attachments = listOf(storedPdf)
    )

    private val carRepo = FakeCarRepository(listOf(car))
    private val recordRepo = FakeServiceRecordRepository(emptyList(), cat1)
    private val bundleRepo = FakeServiceBundleRepository(
        initial = listOf(existingBundle),
        categories = mapOf(cat1.id to cat1, cat2.id to cat2),
        recordRepository = recordRepo
    )
    private val categoryRepo = FakeServiceCategoryRepository(listOf(cat1, cat2))
    private val attachmentRepo = FakeAttachmentRepository()
    private val scheduler = FakeReminderScheduler()
    private var closeCount = 0

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `create mode starts with one item and saves multi-item bundle`() = runTest(dispatcher) {
        val component = createComponent()
        val initial = assertIs<Form>(component.state.value)
        assertEquals(1, initial.input.items.size)
        assertFalse(initial.isDirty)

        component.accept(BundleEditorIntent.FieldChanged(BundleField.TITLE, "Major visit"))
        component.accept(BundleEditorIntent.ItemFieldChanged(initial.input.items[0].key, BundleItemField.PRICE, "3000"))
        component.accept(BundleEditorIntent.AddItemClicked)
        val secondKey = (component.state.value as Form).input.items[1].key
        component.accept(BundleEditorIntent.ItemCategoryPicked(secondKey, cat2.id))
        component.accept(BundleEditorIntent.ItemFieldChanged(secondKey, BundleItemField.PRICE, "1500"))
        component.accept(BundleEditorIntent.SaveClicked)

        assertEquals(1, bundleRepo.created.size)
        assertEquals(2, bundleRepo.created.single().items.size)
        assertEquals(1, closeCount)
    }

    @Test
    fun `discarding newly imported attachment on edit keeps stored attachment and deletes new file`() =
        runTest(dispatcher) {
            val backDispatcher = BackDispatcher()
            val component =
                createComponent(mode = BundleEditorMode.Edit(existingBundleId), backDispatcher = backDispatcher)

            component.accept(BundleEditorIntent.AttachmentPicked("new.jpg", AttachmentKind.IMAGE))
            assertTrue(backDispatcher.back())
            assertTrue((component.state.value as Form).isExitDialogVisible)

            component.accept(BundleEditorIntent.DialogIgnoreClicked)

            assertEquals(listOf(listOf("attachments/img_1.jpg")), attachmentRepo.deletedFiles)
            assertEquals(1, closeCount)
        }

    @Test
    fun `deleting bundle removes stored attachments and schedules reminder check`() = runTest(dispatcher) {
        val component = createComponent(mode = BundleEditorMode.Edit(existingBundleId))

        component.accept(BundleEditorIntent.DeleteClicked)

        assertEquals(listOf(existingBundleId), bundleRepo.deletedIds)
        assertEquals(listOf(listOf("attachments/stored.pdf")), attachmentRepo.deletedFiles)
        assertEquals(1, scheduler.immediateChecks)
        assertEquals(1, closeCount)
    }

    @Test
    fun `pdf open failure emits PdfOpenFailed event`() = runTest(dispatcher) {
        val component = createComponent(
            mode = BundleEditorMode.Edit(existingBundleId),
            onOpenPdf = { false }
        )

        component.accept(BundleEditorIntent.AttachmentClicked(storedPdf))

        assertEquals(BundleEditorEvent.PdfOpenFailed, component.events.first())
    }

    private fun createComponent(
        mode: BundleEditorMode = BundleEditorMode.Create(carId),
        backDispatcher: BackDispatcher = BackDispatcher(),
        onOpenImages: (List<String>, Int) -> Unit = { _, _ -> },
        onOpenPdf: (String) -> Boolean = { true }
    ) = DefaultBundleEditorComponent(
        componentContext = DefaultComponentContext(LifecycleRegistry(), backHandler = backDispatcher),
        editorMode = mode,
        getInitialBundleEditorData = GetInitialBundleEditorDataUseCase(
            carRepo,
            bundleRepo,
            categoryRepo,
            FakeReminderRuleRepository(emptyList()),
            clock
        ),
        saveServiceBundle = SaveServiceBundleUseCase(
            bundleRepo,
            recordRepo,
            carRepo,
            ServiceBundleDraftParser(),
            scheduler
        ),
        bundleRepo = bundleRepo,
        attachmentRepo = attachmentRepo,
        attachmentPolicy = UnlimitedAttachmentPolicy(),
        scheduler = scheduler,
        onBack = { closeCount++ },
        onOpenImages = onOpenImages,
        onOpenPdf = onOpenPdf
    )
}
