package ru.haykor.carmanager.feature.search.component

import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import org.junit.After
import org.junit.Before
import org.junit.Test
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.error.SearchError
import ru.haykor.carmanager.core.domain.fixtures.FakeCarRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeSearchRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeServiceCategoryRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeUserPreferencesRepository
import ru.haykor.carmanager.core.domain.fixtures.aCar
import ru.haykor.carmanager.core.domain.fixtures.aCategory
import ru.haykor.carmanager.core.domain.fixtures.clock
import ru.haykor.carmanager.core.domain.model.Currency
import ru.haykor.carmanager.core.domain.model.DateRange
import ru.haykor.carmanager.core.domain.model.DistanceUnit
import ru.haykor.carmanager.core.domain.model.SearchFilters
import ru.haykor.carmanager.core.domain.usecase.SearchCarsRecordsUseCase
import ru.haykor.carmanager.feature.search.component.SearchState.Content
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultSearchComponentTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val repository = FakeSearchRepository()
    private val carRepository = FakeCarRepository(emptyList())
    private val categoryRepository = FakeServiceCategoryRepository(emptyList())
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
    fun `initial blank query loads history`() = runTest(dispatcher) {
        val component = createComponent()

        advanceTimeBy(301)
        runCurrent()

        assertEquals(
            listOf(FakeSearchRepository.SearchCall(emptyList(), SearchFilters())),
            repository.searches
        )
        assertIs<Content.Results>(component.state.value.content)
    }

    @Test
    fun `query change searches after debounce`() = runTest(dispatcher) {
        val component = createComponent()
        advanceTimeBy(301)
        runCurrent()

        component.accept(SearchIntent.QueryChanged("Cam, oil!"))
        advanceTimeBy(299)
        runCurrent()

        assertEquals(listOf(emptyList<String>()), repository.searches.map { it.words })

        advanceTimeBy(2)
        runCurrent()

        assertEquals(listOf("Cam", "oil"), repository.searches.last().words)
        assertEquals("Cam, oil!", component.state.value.query)
    }

    @Test
    fun `clear query loads history`() = runTest(dispatcher) {
        val component = createComponent()
        advanceTimeBy(301)
        runCurrent()

        component.accept(SearchIntent.QueryChanged("Cam"))
        advanceTimeBy(301)
        runCurrent()

        component.accept(SearchIntent.ClearQueryClicked)
        advanceTimeBy(301)
        runCurrent()

        assertEquals(emptyList(), repository.searches.last().words)
        assertEquals("", component.state.value.query)
    }

    @Test
    fun `same query searched once`() = runTest(dispatcher) {
        val component = createComponent()
        advanceTimeBy(301)
        runCurrent()

        component.accept(SearchIntent.QueryChanged("Cam"))
        advanceTimeBy(301)
        runCurrent()
        component.accept(SearchIntent.QueryChanged("Cam"))
        advanceTimeBy(301)
        runCurrent()

        assertEquals(listOf(emptyList<String>(), listOf("Cam")), repository.searches.map { it.words })
    }

    @Test
    fun `draft filter changes do not search until applied`() = runTest(dispatcher) {
        val component = createComponent()
        advanceTimeBy(301)
        runCurrent()
        val carId = CarId("car")
        val categoryId = ServiceCategoryId("category")

        component.accept(SearchIntent.OpenFilters)
        component.accept(SearchIntent.SetCars(setOf(carId)))
        component.accept(SearchIntent.ToggleCategory(categoryId))
        component.accept(SearchIntent.SetPeriod(PeriodPreset.Last30Days))
        runCurrent()

        assertEquals(listOf(emptyList<String>()), repository.searches.map { it.words })
        assertEquals(SearchFilters(), component.state.value.filters)
        assertTrue(component.state.value.isFilterSheetVisible)

        val timeZone = TimeZone.currentSystemDefault()
        val today = Instant.fromEpochMilliseconds(clock.now().toEpochMilliseconds())
            .toLocalDateTime(timeZone)
            .date
        val expected = SearchFilters(
            carIds = setOf(carId),
            categories = setOf(categoryId),
            period = DateRange(
                from = today.minus(29, DateTimeUnit.DAY).atStartOfDayIn(timeZone).toEpochMilliseconds(),
                to = today.plus(1, DateTimeUnit.DAY).atStartOfDayIn(timeZone).toEpochMilliseconds() - 1
            )
        )

        component.accept(SearchIntent.ApplyFilters)
        advanceTimeBy(301)
        runCurrent()

        assertEquals(expected, component.state.value.filters)
        assertEquals(expected, component.state.value.draftFilters)
        assertEquals(expected, repository.searches.last().filters)
        assertFalse(component.state.value.isFilterSheetVisible)
    }

    @Test
    fun `reset draft filters keeps applied filters`() = runTest(dispatcher) {
        val component = createComponent()
        advanceTimeBy(301)
        runCurrent()
        val categoryId = ServiceCategoryId("category")

        component.accept(SearchIntent.OpenFilters)
        component.accept(SearchIntent.ToggleCategory(categoryId))
        component.accept(SearchIntent.ApplyFilters)
        advanceTimeBy(301)
        runCurrent()

        component.accept(SearchIntent.OpenFilters)
        component.accept(SearchIntent.ToggleCategory(categoryId))
        component.accept(SearchIntent.ResetDraftFilters)
        runCurrent()

        assertEquals(setOf(categoryId), component.state.value.filters.categories)
        assertTrue(component.state.value.draftFilters.isEmpty)
    }

    @Test
    fun `removing chip filter searches`() = runTest(dispatcher) {
        val component = createComponent()
        advanceTimeBy(301)
        runCurrent()
        val categoryId = ServiceCategoryId("category")

        component.accept(SearchIntent.OpenFilters)
        component.accept(SearchIntent.ToggleCategory(categoryId))
        component.accept(SearchIntent.ApplyFilters)
        advanceTimeBy(301)
        runCurrent()

        component.accept(SearchIntent.RemoveCategoryFilter(categoryId))
        advanceTimeBy(301)
        runCurrent()

        assertTrue(component.state.value.filters.isEmpty)
        assertTrue(repository.searches.last().filters.isEmpty)
    }

    @Test
    fun `apply during query debounce searches once with the latest query and filters`() = runTest(dispatcher) {
        val component = createComponent()
        advanceTimeBy(301)
        runCurrent()
        val categoryId = ServiceCategoryId("category")

        component.accept(SearchIntent.QueryChanged("Cam"))
        advanceTimeBy(150)
        runCurrent()

        component.accept(SearchIntent.OpenFilters)
        component.accept(SearchIntent.ToggleCategory(categoryId))
        component.accept(SearchIntent.ApplyFilters)
        advanceTimeBy(301)
        runCurrent()

        assertEquals(2, repository.searches.size)
        assertEquals(listOf("Cam"), repository.searches.last().words)
        assertEquals(setOf(categoryId), repository.searches.last().filters.categories)
    }

    @Test
    fun `filter options are loaded from repositories`() = runTest(dispatcher) {
        val car = aCar()
        val category = aCategory()
        val component = createComponent(
            carRepository = FakeCarRepository(listOf(car)),
            categoryRepository = FakeServiceCategoryRepository(listOf(category))
        )

        runCurrent()

        assertEquals(listOf(car), component.state.value.cars)
        assertEquals(listOf(category), component.state.value.categories)
    }

    @Test
    fun `car and record clicks call callbacks`() {
        val openedCars = mutableListOf<CarId>()
        val openedRecords = mutableListOf<ServiceRecordId>()
        val component = createComponent(
            onOpenCar = openedCars::add,
            onOpenRecord = openedRecords::add
        )
        val carId = CarId("car")
        val recordId = ServiceRecordId("record")

        component.accept(SearchIntent.CarClicked(carId))
        component.accept(SearchIntent.RecordClicked(recordId))

        assertEquals(listOf(carId), openedCars)
        assertEquals(listOf(recordId), openedRecords)
    }

    @Test
    fun `failure emits event and settles`() = runTest(dispatcher) {
        repository.error = DataError.Local.Unknown
        val component = createComponent()
        var event: SearchEvent? = null
        backgroundScope.launch { event = component.events.first() }

        advanceTimeBy(301)
        runCurrent()

        assertEquals(SearchEvent.Failed(SearchError.Data(DataError.Local.Unknown)), event)
        assertEquals(Content.Results(emptyList()), component.state.value.content)
    }

    @Test
    fun `deleted category is pruned from active and draft filters`() = runTest(dispatcher) {
        val oil = aCategory(id = ServiceCategoryId("oil"), name = "Oil Change")
        val repair = aCategory(id = ServiceCategoryId("repair"), name = "Repair")
        val categoriesRepo = FakeServiceCategoryRepository(listOf(oil, repair))
        val component = createComponent(categoryRepository = categoriesRepo)
        advanceTimeBy(301)
        runCurrent()

        component.accept(SearchIntent.OpenFilters)
        component.accept(SearchIntent.ToggleCategory(oil.id))
        component.accept(SearchIntent.ToggleCategory(repair.id))
        component.accept(SearchIntent.ApplyFilters)
        advanceTimeBy(301)
        runCurrent()
        assertEquals(setOf(oil.id, repair.id), component.state.value.filters.categories)

        categoriesRepo.emit(listOf(repair))
        advanceTimeBy(301)
        runCurrent()

        assertEquals(setOf(repair.id), component.state.value.filters.categories)
        assertEquals(setOf(repair.id), component.state.value.draftFilters.categories)
        assertEquals(setOf(repair.id), repository.searches.last().filters.categories)
    }

    @Test
    fun `currency updates reactively from preferences`() = runTest(dispatcher) {
        val component = createComponent()
        assertEquals(Currency.RUB, component.state.value.currency)

        preferencesRepository.emit(Currency.UAH)
        runCurrent()

        assertEquals(Currency.UAH, component.state.value.currency)
    }

    @Test
    fun `distance unit updates reactively from preferences`() = runTest(dispatcher) {
        val component = createComponent()
        assertEquals(DistanceUnit.KILOMETERS, component.state.value.distanceUnit)

        preferencesRepository.emitDistanceUnit(DistanceUnit.MILES)
        runCurrent()

        assertEquals(DistanceUnit.MILES, component.state.value.distanceUnit)
    }

    private fun createComponent(
        carRepository: FakeCarRepository = this.carRepository,
        categoryRepository: FakeServiceCategoryRepository = this.categoryRepository,
        onOpenCar: (CarId) -> Unit = {},
        onOpenRecord: (ServiceRecordId) -> Unit = {}
    ) = DefaultSearchComponent(
        componentContext = DefaultComponentContext(LifecycleRegistry()),
        searchCarsRecords = SearchCarsRecordsUseCase(repository),
        carRepository = carRepository,
        categoryRepository = categoryRepository,
        userPreferencesRepository = preferencesRepository,
        clock = clock,
        onOpenCar = onOpenCar,
        onOpenRecord = onOpenRecord
    )
}
