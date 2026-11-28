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
import ru.haykor.carmanager.core.domain.fixtures.aCar
import ru.haykor.carmanager.core.domain.fixtures.aCategory
import ru.haykor.carmanager.core.domain.fixtures.clock
import ru.haykor.carmanager.core.domain.model.DateRange
import ru.haykor.carmanager.core.domain.model.SearchFilters
import ru.haykor.carmanager.core.domain.usecase.SearchCarsRecordsUseCase
import ru.haykor.carmanager.feature.search.component.SearchState.Content
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultSearchComponentTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val repository = FakeSearchRepository()
    private val carRepository = FakeCarRepository(emptyList())
    private val categoryRepository = FakeServiceCategoryRepository(emptyList())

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

        val now = clock.now().toEpochMilliseconds()
        val expected = SearchFilters(
            carIds = setOf(carId),
            categories = setOf(categoryId),
            period = DateRange(from = now - 30.days.inWholeMilliseconds, to = now)
        )

        component.accept(SearchIntent.ApplyFilters)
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
        runCurrent()

        component.accept(SearchIntent.OpenFilters)
        component.accept(SearchIntent.ToggleCategory(categoryId))
        component.accept(SearchIntent.ResetDraftFilters)
        runCurrent()

        assertEquals(setOf(categoryId), component.state.value.filters.categories)
        assertTrue(component.state.value.draftFilters.isEmpty)
    }

    @Test
    fun `removing chip filter searches immediately`() = runTest(dispatcher) {
        val component = createComponent()
        advanceTimeBy(301)
        runCurrent()
        val categoryId = ServiceCategoryId("category")

        component.accept(SearchIntent.OpenFilters)
        component.accept(SearchIntent.ToggleCategory(categoryId))
        component.accept(SearchIntent.ApplyFilters)
        runCurrent()

        component.accept(SearchIntent.RemoveCategoryFilter(categoryId))
        runCurrent()

        assertTrue(component.state.value.filters.isEmpty)
        assertTrue(repository.searches.last().filters.isEmpty)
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
        clock = clock,
        onOpenCar = onOpenCar,
        onOpenRecord = onOpenRecord
    )
}
