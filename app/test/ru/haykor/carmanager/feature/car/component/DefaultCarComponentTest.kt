package ru.haykor.carmanager.feature.car.component

import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.resume
import com.arkivanov.essenty.lifecycle.stop
import junit.framework.TestCase.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceBundleId
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.fixtures.FakeAttachmentRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeCarRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeReminderRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeReminderRuleRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeReminderScheduler
import ru.haykor.carmanager.core.domain.fixtures.FakeServiceBundleRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeServiceCategoryRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeServiceRecordRepository
import ru.haykor.carmanager.core.domain.fixtures.aCar
import ru.haykor.carmanager.core.domain.fixtures.aCategory
import ru.haykor.carmanager.core.domain.fixtures.aRecord
import ru.haykor.carmanager.core.domain.fixtures.clock
import ru.haykor.carmanager.core.domain.model.ReminderLevel
import ru.haykor.carmanager.core.domain.model.ReminderPlan
import ru.haykor.carmanager.core.domain.model.ReminderRule
import ru.haykor.carmanager.core.domain.repository.CarReminderSnoozer
import ru.haykor.carmanager.core.domain.repository.ReminderRepository
import ru.haykor.carmanager.core.domain.usecase.DeleteCarUseCase
import ru.haykor.carmanager.core.domain.usecase.DeleteTimelineItemsUseCase
import ru.haykor.carmanager.core.domain.usecase.ObserveCarRemindersUseCase
import ru.haykor.carmanager.core.domain.usecase.ObserveCarTimelineUseCase
import ru.haykor.carmanager.core.domain.usecase.UpdateCarMileageUseCase
import ru.haykor.carmanager.core.result.DataResult
import ru.haykor.carmanager.feature.car.component.selection.DefaultRecordSelectionComponentFactory
import ru.haykor.carmanager.feature.car.component.selection.RecordSelectionIntent
import ru.haykor.carmanager.feature.car.component.selection.TimelineSelectionKey
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultCarComponentTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val lifecycle = LifecycleRegistry().apply { resume() }
    private val carRepository = FakeCarRepository(listOf(defaultCar))
    private val recordRepository = FakeServiceRecordRepository(listOf(defaultRecord), defaultCategory)
    private val bundleRepository = FakeServiceBundleRepository(recordRepository = recordRepository)
    private val attachmentRepository = FakeAttachmentRepository()
    private val scheduler = FakeReminderScheduler()
    private val deleteCar = DeleteCarUseCase(carRepository, attachmentRepository, scheduler)
    private val reminderRepository = FakeReminderRepository()
    private var clockOffsetMillis = 0L
    private val componentClock = object : Clock {
        override fun now() = clock.now() + (dispatcher.scheduler.currentTime + clockOffsetMillis).milliseconds
    }
    private var snoozer = CarReminderSnoozer { id ->
        val until = (componentClock.now() + 7.days).toEpochMilliseconds()
        when (val result = reminderRepository.snooze(id, until)) {
            is DataResult.Success -> DataResult.Success(until)
            is DataResult.Failure -> result
        }
    }
    private lateinit var ruleRepository: FakeReminderRuleRepository
    private var closeCount: Int = 0

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        ruleRepository = FakeReminderRuleRepository()
    }

    @After
    fun tearDown() {
        lifecycle.destroy()
        Dispatchers.resetMain()
    }

    @Test
    fun `confirm deletes car and calls onBack`() = runTest(dispatcher) {
        val component = createComponent()
        component.run {
            accept(CarIntent.DeleteClicked)
            accept(CarIntent.DeleteConfirmed)
        }
        assertEquals(1, carRepository.deleted.size)
        assertEquals(1, closeCount)
        assertEquals(listOf(defaultCar.id), carRepository.deleted)
    }

    @Test
    fun `dismiss doesn't call useCase and onBack`() = runTest(dispatcher) {
        val component = createComponent()
        component.run {
            accept(CarIntent.DeleteClicked)
            accept(CarIntent.DeleteDismissed)
        }
        assertEquals(0, carRepository.deleted.size)
        assertEquals(0, closeCount)
    }

    @Test
    fun `confirm button dismisses dialog`() = runTest(dispatcher) {
        val component = createComponent()
        component.run {
            accept(CarIntent.DeleteClicked)
            accept(CarIntent.DeleteConfirmed)
        }
        val state = component.state.value
        assertFalse(state.isShowDialog)
    }

    @Test
    fun `double tap on Confirm deletes car once`() = runTest(dispatcher) {
        // Arrange
        val gate = CompletableDeferred<Unit>()
        carRepository.deleteGate = gate
        val component = createComponent()

        // Act
        component.run {
            accept(CarIntent.DeleteClicked)
            repeat(2) {
                accept(CarIntent.DeleteConfirmed)
            }
        }

        // Assert
        val state = component.state.value
        assertEquals(1, carRepository.deleted.size)
        assertTrue(state.isDeleting)
        assertEquals(0, closeCount)

        // Act
        gate.complete(Unit)

        // Assert
        assertEquals(1, carRepository.deleted.size)
        assertEquals(1, closeCount)
    }

    @Test
    fun `shows error thrown in repo`() = runTest(dispatcher) {
        val dataError = DataError.Local.Unknown
        carRepository.deleteError = dataError
        val component = createComponent()

        val events = mutableListOf<CarEvent>()
        backgroundScope.launch { component.events.toList(events) }

        component.run {
            accept(CarIntent.DeleteClicked)
            accept(CarIntent.DeleteConfirmed)
        }

        val state = component.state.value
        assertFalse(state.isShowDialog)
        assertFalse(state.isDeleting)
        assertEquals(0, closeCount)
        assertEquals(listOf<CarEvent>(CarEvent.DeleteFailed(dataError)), events)
    }

    @Test
    fun `reminders flow renders active statuses`() = runTest(dispatcher) {
        ruleRepository.emit(listOf(defaultRule))
        val component = createComponent()

        val section = component.state.value.remindersSection
        assertIs<RemindersSection.Loaded>(section)
        assertEquals(1, section.items.size)
        assertEquals(defaultCategory, section.items.single().category)
    }

    @Test
    fun `empty reminders leave the block hidden`() = runTest(dispatcher) {
        val component = createComponent()

        val section = component.state.value.remindersSection
        assertIs<RemindersSection.Loaded>(section)
        assertTrue(section.items.isEmpty())
    }

    @Test
    fun `snooze persists the deadline without hiding the overdue reminder and can repeat after expiry`() =
        runTest(dispatcher) {
            ruleRepository.emit(listOf(overdueRule))
            val component = createComponent()
            val firstDeadline = clock.now().toEpochMilliseconds() + 604_800_000L
            assertNull(component.state.value.snoozedUntil)
            assertEquals(ReminderLevel.OVERDUE, reminderLevel(component))

            component.accept(CarIntent.SnoozeClicked)
            runCurrent()

            assertEquals(listOf(defaultCar.id to firstDeadline), reminderRepository.snoozed)
            assertEquals(firstDeadline, component.state.value.snoozedUntil)
            assertEquals(ReminderLevel.OVERDUE, reminderLevel(component))

            advanceTimeBy(604_799_999L)
            runCurrent()
            assertEquals(firstDeadline, component.state.value.snoozedUntil)

            advanceTimeBy(1L)
            runCurrent()
            assertNull(component.state.value.snoozedUntil)
            assertEquals(ReminderLevel.OVERDUE, reminderLevel(component))

            component.accept(CarIntent.SnoozeClicked)
            runCurrent()
            val secondDeadline = firstDeadline + 604_800_000L
            assertEquals(
                listOf(defaultCar.id to firstDeadline, defaultCar.id to secondDeadline),
                reminderRepository.snoozed
            )
            assertEquals(secondDeadline, component.state.value.snoozedUntil)
        }

    @Test
    fun `failed snooze remains available and emits the error`() = runTest(dispatcher) {
        ruleRepository.emit(listOf(overdueRule))
        val error = DataError.Local.Unknown
        reminderRepository.snoozeError = error
        val component = createComponent()
        val events = mutableListOf<CarEvent>()
        backgroundScope.launch { component.events.toList(events) }

        component.accept(CarIntent.SnoozeClicked)
        runCurrent()

        assertNull(component.state.value.snoozedUntil)
        assertFalse(component.state.value.isSnoozing)
        assertEquals(ReminderLevel.OVERDUE, reminderLevel(component))
        assertEquals(listOf<CarEvent>(CarEvent.SnoozeFailed(error)), events)
    }

    @Test
    fun `double tap snoozes the car only once while a request is pending`() = runTest(dispatcher) {
        ruleRepository.emit(listOf(overdueRule))
        val gate = CompletableDeferred<Unit>()
        val save = snoozer
        snoozer = CarReminderSnoozer { id ->
            gate.await()
            save.snooze(id)
        }
        val component = createComponent()

        repeat(2) { component.accept(CarIntent.SnoozeClicked) }
        assertTrue(component.state.value.isSnoozing)
        gate.complete(Unit)
        runCurrent()

        assertEquals(1, reminderRepository.snoozed.size)
        assertFalse(component.state.value.isSnoozing)
    }

    @Test
    fun `successful snooze is visible before Room and yields to a real clear`() = runTest(dispatcher) {
        ruleRepository.emit(listOf(overdueRule))
        val initialObservation = CompletableDeferred<Unit>()
        val currentObservation = CompletableDeferred<Unit>()
        var firstCollection = true
        val repository = object : ReminderRepository by reminderRepository {
            override fun observeSnoozedUntil(carId: CarId) = flow {
                val deadlines = reminderRepository.observeSnoozedUntil(carId)
                if (firstCollection) {
                    firstCollection = false
                    val initial = deadlines.first()
                    initialObservation.await()
                    emit(initial)
                }
                currentObservation.await()
                emitAll(deadlines)
            }
        }
        val component = createComponent(repository = repository)
        runCurrent()
        val until = componentClock.now().toEpochMilliseconds() + 604_800_000L

        component.accept(CarIntent.SnoozeClicked)
        runCurrent()

        assertEquals(until, component.state.value.snoozedUntil)
        assertFalse(component.state.value.isSnoozing)
        component.accept(CarIntent.SnoozeClicked)
        runCurrent()
        assertEquals(listOf(defaultCar.id to until), reminderRepository.snoozed)

        initialObservation.complete(Unit)
        runCurrent()
        assertEquals(until, component.state.value.snoozedUntil)

        reminderRepository.apply(
            ReminderPlan(
                notifications = emptyList(),
                cancelCarIds = emptyList(),
                logUpserts = emptyList(),
                logDeletes = emptyList(),
                snoozeClears = listOf(defaultCar.id)
            )
        )
        currentObservation.complete(Unit)
        runCurrent()
        assertNull(component.state.value.snoozedUntil)
    }

    @Test
    fun `resuming rechecks wall clock and expires without a Room update`() = runTest(dispatcher) {
        val until = componentClock.now().toEpochMilliseconds() + 100
        reminderRepository.snooze(defaultCar.id, until)
        val component = createComponent()
        runCurrent()
        assertEquals(until, component.state.value.snoozedUntil)

        lifecycle.stop()
        clockOffsetMillis = 200
        lifecycle.resume()
        runCurrent()

        assertNull(component.state.value.snoozedUntil)
    }

    @Test
    fun `expiry timer rechecks the deadline when the wall clock moved back`() = runTest(dispatcher) {
        val until = componentClock.now().toEpochMilliseconds() + 100
        reminderRepository.snooze(defaultCar.id, until)
        val component = createComponent()
        runCurrent()
        assertEquals(until, component.state.value.snoozedUntil)

        clockOffsetMillis = -100
        advanceTimeBy(100L)
        runCurrent()
        assertEquals(until, component.state.value.snoozedUntil)

        advanceTimeBy(100L)
        runCurrent()
        assertNull(component.state.value.snoozedUntil)
    }

    @Test
    fun `changed persisted snooze replaces the old expiry timer`() = runTest(dispatcher) {
        ruleRepository.emit(listOf(overdueRule))
        val now = componentClock.now().toEpochMilliseconds()
        reminderRepository.snooze(defaultCar.id, now + 100)
        val component = createComponent()
        runCurrent()
        assertEquals(now + 100, component.state.value.snoozedUntil)

        reminderRepository.snooze(defaultCar.id, now + 200)
        runCurrent()
        advanceTimeBy(100L)
        runCurrent()
        assertEquals(now + 200, component.state.value.snoozedUntil)

        advanceTimeBy(100L)
        runCurrent()
        assertNull(component.state.value.snoozedUntil)
    }

    @Test
    fun `mileage dialog saves and requests an immediate check`() = runTest(dispatcher) {
        val component = createComponent()
        component.run {
            accept(CarIntent.UpdateMileageClicked)
            accept(CarIntent.MileageChanged(" 130000 "))
            accept(CarIntent.MileageSaveClicked)
        }

        assertEquals(listOf(defaultCar.id to 130_000L), carRepository.updatedMileages)
        assertEquals(1, scheduler.immediateChecks)
        assertIs<MileageDialog.Hidden>(component.state.value.mileageDialog)
        val carSection = component.state.value.carSection
        assertIs<CarSection.Loaded>(carSection)
        assertEquals(130_000L, carSection.car.mileage)
    }

    @Test
    fun `invalid mileage shows an error and does not call the use case`() = runTest(dispatcher) {
        val component = createComponent()
        component.run {
            accept(CarIntent.UpdateMileageClicked)
            accept(CarIntent.MileageChanged("10 000 000"))
            accept(CarIntent.MileageSaveClicked)
        }

        val dialog = component.state.value.mileageDialog
        assertIs<MileageDialog.Editing>(dialog)
        assertTrue(dialog.error)
        assertTrue(carRepository.updatedMileages.isEmpty())
        assertEquals(0, scheduler.immediateChecks)
    }

    @Test
    fun `reminder rules intent calls the callback`() = runTest(dispatcher) {
        var calls = 0
        val component = createComponent(onOpenReminderRules = { calls++ })

        component.accept(CarIntent.ReminderRulesClicked)

        assertEquals(1, calls)
    }

    @Test
    fun `recordSelection delegates clicks outside selection mode to onOpenRecord`() = runTest(dispatcher) {
        val opened = mutableListOf<ServiceRecordId>()
        val component = createComponent(onOpenRecord = { opened += it })

        component.recordSelection.accept(
            RecordSelectionIntent.ItemClicked(TimelineSelectionKey.Record(defaultRecord.id))
        )

        assertEquals(listOf(defaultRecord.id), opened)
    }

    @Test
    fun `deleting selected record updates recordsSection and exits selection mode`() = runTest(dispatcher) {
        val component = createComponent()

        component.recordSelection.accept(
            RecordSelectionIntent.ItemLongClicked(TimelineSelectionKey.Record(defaultRecord.id))
        )
        component.recordSelection.accept(RecordSelectionIntent.DeleteClicked)
        component.recordSelection.accept(RecordSelectionIntent.DeleteConfirmed)

        val recordsSection = assertIs<RecordsSection.Loaded>(component.state.value.recordsSection)
        assertTrue(recordsSection.items.isEmpty())
        assertFalse(component.recordSelection.state.value.isSelectionMode)
    }

    @Test
    fun `car becoming NotFound clears active record selection`() = runTest(dispatcher) {
        val component = createComponent()
        component.recordSelection.accept(
            RecordSelectionIntent.ItemLongClicked(TimelineSelectionKey.Record(defaultRecord.id))
        )
        assertTrue(component.recordSelection.state.value.isSelectionMode)

        carRepository.delete(defaultCar.id)

        assertIs<CarSection.NotFound>(component.state.value.carSection)
        assertFalse(component.recordSelection.state.value.isSelectionMode)
    }

    @Test
    fun `car intents work in selection mode but are ignored while deleting records`() = runTest(dispatcher) {
        var reminderRulesCalls = 0
        val gate = CompletableDeferred<Unit>()
        bundleRepository.deleteGate = gate
        val component = createComponent(onOpenReminderRules = { reminderRulesCalls++ })

        component.recordSelection.accept(
            RecordSelectionIntent.ItemLongClicked(TimelineSelectionKey.Record(defaultRecord.id))
        )
        assertTrue(component.recordSelection.state.value.isSelectionMode)

        component.accept(CarIntent.ReminderRulesClicked)
        assertEquals(1, reminderRulesCalls)

        component.recordSelection.accept(RecordSelectionIntent.DeleteClicked)
        component.recordSelection.accept(RecordSelectionIntent.DeleteConfirmed)
        assertTrue(component.recordSelection.state.value.isDeleting)

        component.accept(CarIntent.BackClicked)
        component.accept(CarIntent.ReminderRulesClicked)
        component.accept(CarIntent.UpdateMileageClicked)

        assertEquals(0, closeCount)
        assertEquals(1, reminderRulesCalls)
        assertEquals(MileageDialog.Hidden, component.state.value.mileageDialog)

        gate.complete(Unit)
        assertFalse(component.recordSelection.state.value.isDeleting)

        component.accept(CarIntent.ReminderRulesClicked)
        assertEquals(2, reminderRulesCalls)
    }

    private fun reminderLevel(component: CarComponent): ReminderLevel =
        assertIs<RemindersSection.Loaded>(component.state.value.remindersSection).items.single().level

    private fun createComponent(
        repository: ReminderRepository = reminderRepository,
        onOpenRecord: (ServiceRecordId) -> Unit = {},
        onOpenBundle: (ServiceBundleId) -> Unit = {},
        onOpenReminderRules: () -> Unit = {}
    ) = DefaultCarComponent(
        componentContext = DefaultComponentContext(lifecycle),
        carRepository = carRepository,
        observeCarTimeline = ObserveCarTimelineUseCase(recordRepository, bundleRepository),
        deleteCar = deleteCar,
        observeCarReminders = ObserveCarRemindersUseCase(
            cars = carRepository,
            records = recordRepository,
            categories = FakeServiceCategoryRepository(listOf(defaultCategory)),
            rules = ruleRepository,
            clock = clock
        ),
        updateMileage = UpdateCarMileageUseCase(carRepository),
        scheduler = scheduler,
        reminderRepository = repository,
        reminderSnoozer = snoozer,
        clock = componentClock,
        recordSelectionFactory = DefaultRecordSelectionComponentFactory(
            DeleteTimelineItemsUseCase(bundleRepository, attachmentRepository, scheduler)
        ),
        id = defaultCar.id,
        onBack = { closeCount++ },
        onOpenEdit = {},
        onOpenRecord = onOpenRecord,
        onOpenBundle = onOpenBundle,
        onOpenCreateRecord = {},
        onOpenCreateBundle = {},
        onOpenReminderRules = onOpenReminderRules
    )

    private companion object {
        val defaultCar = aCar()
        val defaultCategory = aCategory()
        val defaultRecord = aRecord(carId = defaultCar.id, categoryId = defaultCategory.id)
        val defaultRule = ReminderRule(
            categoryId = defaultCategory.id,
            carId = null,
            intervalKm = 10_000,
            intervalMonths = null,
            enabled = true
        )
        val overdueRule = defaultRule.copy(intervalMonths = 1)
    }
}
