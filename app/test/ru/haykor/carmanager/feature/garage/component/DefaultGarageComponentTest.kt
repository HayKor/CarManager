package ru.haykor.carmanager.feature.garage.component

import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import ru.haykor.carmanager.core.domain.fixtures.FakeCarRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeReminderRuleRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeServiceCategoryRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeServiceRecordRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeUserPreferencesRepository
import ru.haykor.carmanager.core.domain.fixtures.aCar
import ru.haykor.carmanager.core.domain.fixtures.aCategory
import ru.haykor.carmanager.core.domain.fixtures.aRecord
import ru.haykor.carmanager.core.domain.fixtures.clock
import ru.haykor.carmanager.core.domain.model.DistanceUnit
import ru.haykor.carmanager.core.domain.model.ReminderLevel
import ru.haykor.carmanager.core.domain.model.ReminderRule
import ru.haykor.carmanager.core.domain.usecase.ObserveGarageReminderLevelsUseCase
import ru.haykor.carmanager.core.domain.usecase.SearchCarsUseCase
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultGarageComponentTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val car = aCar(brand = "Nissan", model = "Qashqai")
    private val repository = FakeCarRepository(listOf(car))
    private val oil = aCategory(name = "Oil Change")
    private val records = FakeServiceRecordRepository(
        listOf(aRecord(carId = car.id, categoryId = oil.id, atMileage = 90_000)),
        oil
    )
    private val rules = FakeReminderRuleRepository(
        listOf(ReminderRule(oil.id, null, intervalKm = 10_000, intervalMonths = null, enabled = true))
    )
    private val preferencesRepository = FakeUserPreferencesRepository()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial query loads all cars`() = runTest(dispatcher) {
        val component = createComponent()

        advanceTimeBy(301)
        runCurrent()

        assertEquals(2, repository.observeCarsCalls)
        assertEquals(GarageState.Content.Cars(listOf(car)), component.state.value.content)
    }

    @Test
    fun `query change searches and clear returns to all cars`() = runTest(dispatcher) {
        val component = createComponent()
        advanceTimeBy(301)
        runCurrent()

        component.accept(GarageIntent.QueryChanged("Nis"))
        advanceTimeBy(301)
        runCurrent()

        assertEquals(listOf("Nis*"), repository.searchedQueries)
        assertEquals("Nis", component.state.value.query)
        assertEquals(GarageState.Content.Cars(listOf(car)), component.state.value.content)

        component.accept(GarageIntent.ClearQueryClicked)
        advanceTimeBy(301)
        runCurrent()

        assertEquals(3, repository.observeCarsCalls)
        assertEquals("", component.state.value.query)
        assertEquals(GarageState.Content.Cars(listOf(car)), component.state.value.content)
    }

    @Test
    fun `search filters cards without losing or reloading reminder levels`() = runTest(dispatcher) {
        val component = createComponent()
        runCurrent()
        assertEquals(mapOf(car.id to ReminderLevel.OVERDUE), component.state.value.reminderLevels)

        advanceTimeBy(301)
        runCurrent()
        assertEquals(GarageState.Content.Cars(listOf(car)), component.state.value.content)

        component.accept(GarageIntent.QueryChanged("Honda"))
        advanceTimeBy(301)
        runCurrent()
        assertEquals(GarageState.Content.EmptySearch("Honda"), component.state.value.content)
        assertEquals(mapOf(car.id to ReminderLevel.OVERDUE), component.state.value.reminderLevels)

        component.accept(GarageIntent.ClearQueryClicked)
        advanceTimeBy(301)
        runCurrent()
        assertEquals(GarageState.Content.Cars(listOf(car)), component.state.value.content)
        assertEquals(mapOf(car.id to ReminderLevel.OVERDUE), component.state.value.reminderLevels)
        assertEquals(3, repository.observeCarsCalls)
    }

    @Test
    fun `same query is not searched twice`() = runTest(dispatcher) {
        val component = createComponent()
        advanceTimeBy(301)
        runCurrent()

        component.accept(GarageIntent.QueryChanged("Nis"))
        advanceTimeBy(301)
        runCurrent()
        component.accept(GarageIntent.QueryChanged("Nis"))
        advanceTimeBy(301)
        runCurrent()

        assertEquals(listOf("Nis*"), repository.searchedQueries)
    }

    @Test
    fun `add and car intents call their callbacks`() {
        var addCount = 0
        val openedIds = mutableListOf<CarId>()
        val component = createComponent(
            onOpenCar = openedIds::add,
            onAddCar = { addCount++ }
        )

        component.accept(GarageIntent.AddCarClicked)
        component.accept(GarageIntent.CarClicked(car.id))

        assertEquals(1, addCount)
        assertEquals(listOf(car.id), openedIds)
    }

    @Test
    fun `distance unit updates reactively from preferences`() = runTest(dispatcher) {
        val component = createComponent()
        assertEquals(DistanceUnit.KILOMETERS, component.state.value.distanceUnit)

        preferencesRepository.emitDistanceUnit(DistanceUnit.MILES)
        assertEquals(DistanceUnit.MILES, component.state.value.distanceUnit)
    }

    private fun createComponent(onOpenCar: (CarId) -> Unit = {}, onAddCar: () -> Unit = {}) = DefaultGarageComponent(
        componentContext = DefaultComponentContext(LifecycleRegistry()),
        observeReminderLevels = ObserveGarageReminderLevelsUseCase(
            repository,
            records,
            FakeServiceCategoryRepository(listOf(oil)),
            rules,
            clock
        ),
        searchCars = SearchCarsUseCase(repository),
        userPreferencesRepository = preferencesRepository,
        onOpenCar = onOpenCar,
        onAddCar = onAddCar
    )
}
