package ru.haykor.carmanager.feature.car.component

import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import junit.framework.TestCase.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.fixtures.FakeCarRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeReminderRuleRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeReminderScheduler
import ru.haykor.carmanager.core.domain.fixtures.FakeServiceCategoryRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeServiceRecordRepository
import ru.haykor.carmanager.core.domain.fixtures.aCar
import ru.haykor.carmanager.core.domain.fixtures.aCategory
import ru.haykor.carmanager.core.domain.fixtures.aRecord
import ru.haykor.carmanager.core.domain.fixtures.clock
import ru.haykor.carmanager.core.domain.model.ReminderRule
import ru.haykor.carmanager.core.domain.usecase.DeleteCarUseCase
import ru.haykor.carmanager.core.domain.usecase.ObserveCarRemindersUseCase
import ru.haykor.carmanager.core.domain.usecase.UpdateCarMileageUseCase
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultCarComponentTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val carRepository = FakeCarRepository(listOf(defaultCar))
    private val recordRepository = FakeServiceRecordRepository(listOf(defaultRecord), defaultCategory)
    private val deleteCar = DeleteCarUseCase(carRepository)
    private val scheduler = FakeReminderScheduler()
    private lateinit var ruleRepository: FakeReminderRuleRepository
    private var closeCount: Int = 0

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        ruleRepository = FakeReminderRuleRepository()
    }

    @After
    fun tearDown() {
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

    private fun createComponent(
        id: CarId = defaultCar.id,
        lifecycleRegistry: LifecycleRegistry = LifecycleRegistry(),
        onOpenReminderRules: () -> Unit = {}
    ) = DefaultCarComponent(
        componentContext = DefaultComponentContext(lifecycleRegistry),
        carRepository = carRepository,
        recordRepository = recordRepository,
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
        id = id,
        onBack = { closeCount++ },
        onOpenEdit = {},
        onOpenRecord = {},
        onOpenCreateRecord = {},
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
    }
}
