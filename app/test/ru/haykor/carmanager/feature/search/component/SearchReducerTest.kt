package ru.haykor.carmanager.feature.search.component

import org.junit.Test
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.fixtures.aCar
import ru.haykor.carmanager.core.domain.fixtures.aCategory
import ru.haykor.carmanager.core.domain.model.CarSearchResult
import ru.haykor.carmanager.core.domain.model.Currency
import ru.haykor.carmanager.core.domain.model.DistanceUnit
import ru.haykor.carmanager.core.domain.model.SearchFilters
import ru.haykor.carmanager.feature.search.component.SearchState.Content
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull

class SearchReducerTest {

    private val result = CarSearchResult(car = aCar(), records = emptyList())

    @Test
    fun `query change updates query`() {
        val state = SearchReducer.reduce(SearchState(), SearchMutation.QueryChanged("Cam"))

        assertEquals("Cam", state.query)
        assertEquals(Content.Loading, state.content)
    }

    @Test
    fun `results replace content`() {
        val state = SearchReducer.reduce(SearchState(), SearchMutation.ResultsLoaded(listOf(result)))

        assertEquals(Content.Results(listOf(result)), state.content)
    }

    @Test
    fun `load failed from loading becomes empty results`() {
        val state = SearchReducer.reduce(SearchState(content = Content.Loading), SearchMutation.LoadFailed)

        assertEquals(Content.Results(emptyList()), state.content)
    }

    @Test
    fun `load failed keeps existing results`() {
        val content = Content.Results(listOf(result))
        val state = SearchReducer.reduce(SearchState(content = content), SearchMutation.LoadFailed)

        assertIs<Content.Results>(state.content)
        assertEquals(content, state.content)
    }

    @Test
    fun `filters change applies filters, syncs draft and closes sheet`() {
        val filters = SearchFilters(carIds = setOf(CarId("car")))
        val state = SearchReducer.reduce(
            SearchState(
                draftFilters = SearchFilters(categories = setOf(ServiceCategoryId("old"))),
                draftPeriodPreset = PeriodPreset.Last30Days,
                isFilterSheetVisible = true
            ),
            SearchMutation.FiltersChanged(filters)
        )

        assertEquals(filters, state.filters)
        assertEquals(filters, state.draftFilters)
        assertNull(state.draftPeriodPreset)
        assertFalse(state.isFilterSheetVisible)
    }

    @Test
    fun `draft filters change keeps applied filters`() {
        val applied = SearchFilters(carIds = setOf(CarId("car")))
        val draft = SearchFilters(categories = setOf(ServiceCategoryId("category")))

        val state = SearchReducer.reduce(
            SearchState(filters = applied),
            SearchMutation.DraftFiltersChanged(draft, PeriodPreset.LastYear)
        )

        assertEquals(applied, state.filters)
        assertEquals(draft, state.draftFilters)
        assertEquals(PeriodPreset.LastYear, state.draftPeriodPreset)
    }

    @Test
    fun `filters opened copies applied filters into draft`() {
        val applied = SearchFilters(carIds = setOf(CarId("car")))

        val state = SearchReducer.reduce(
            SearchState(filters = applied, draftFilters = SearchFilters()),
            SearchMutation.FiltersOpened(PeriodPreset.LastYear)
        )

        assertEquals(applied, state.draftFilters)
        assertEquals(PeriodPreset.LastYear, state.draftPeriodPreset)
        assertEquals(true, state.isFilterSheetVisible)
    }

    @Test
    fun `filters dismissed closes sheet`() {
        val state = SearchReducer.reduce(
            SearchState(isFilterSheetVisible = true),
            SearchMutation.FiltersDismissed
        )

        assertFalse(state.isFilterSheetVisible)
    }

    @Test
    fun `options loaded updates cars and categories`() {
        val car = aCar()
        val category = aCategory()

        val state = SearchReducer.reduce(
            SearchState(),
            SearchMutation.OptionsLoaded(listOf(car), listOf(category))
        )

        assertEquals(listOf(car), state.cars)
        assertEquals(listOf(category), state.categories)
    }

    @Test
    fun `currency changed updates currency`() {
        val state = SearchReducer.reduce(SearchState(), SearchMutation.CurrencyChanged(Currency.USD))

        assertEquals(Currency.USD, state.currency)
    }

    @Test
    fun `distance unit changed updates distanceUnit`() {
        val state = SearchReducer.reduce(SearchState(), SearchMutation.DistanceUnitChanged(DistanceUnit.MILES))

        assertEquals(DistanceUnit.MILES, state.distanceUnit)
    }
}
