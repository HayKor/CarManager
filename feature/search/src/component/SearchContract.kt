package ru.haykor.carmanager.feature.search.component

import androidx.compose.runtime.Stable
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.error.SearchError
import ru.haykor.carmanager.core.domain.model.Car
import ru.haykor.carmanager.core.domain.model.CarSearchResult
import ru.haykor.carmanager.core.domain.model.Currency
import ru.haykor.carmanager.core.domain.model.DistanceUnit
import ru.haykor.carmanager.core.domain.model.SearchFilters
import ru.haykor.carmanager.core.domain.model.ServiceCategory
import ru.haykor.carmanager.feature.search.component.SearchState.Content

@Stable
data class SearchState(
    val query: String = "",
    val filters: SearchFilters = SearchFilters(),
    val draftFilters: SearchFilters = SearchFilters(),
    val draftPeriodPreset: PeriodPreset? = null,
    val isFilterSheetVisible: Boolean = false,
    val cars: List<Car> = emptyList(),
    val categories: List<ServiceCategory> = emptyList(),
    val currency: Currency = Currency.DEFAULT,
    val distanceUnit: DistanceUnit = DistanceUnit.DEFAULT,
    val content: Content = Content.Loading
) {
    val activeFilterCount: Int
        get() = filters.carIds.size + filters.categories.size + if (filters.period != null) 1 else 0

    sealed interface Content {
        data object Loading : Content
        data class Results(val groups: List<CarSearchResult>) : Content
    }
}

sealed interface PeriodPreset {
    data object Last30Days : PeriodPreset
    data object LastYear : PeriodPreset
    data object AllTime : PeriodPreset
    data class Custom(val from: Long, val to: Long) : PeriodPreset
}

sealed interface SearchIntent {
    data class QueryChanged(val query: String) : SearchIntent
    data object ClearQueryClicked : SearchIntent
    data class CarClicked(val id: CarId) : SearchIntent
    data class RecordClicked(val id: ServiceRecordId) : SearchIntent

    data object OpenFilters : SearchIntent
    data object DismissFilters : SearchIntent
    data object ApplyFilters : SearchIntent
    data object ResetDraftFilters : SearchIntent
    data class ToggleCategory(val id: ServiceCategoryId) : SearchIntent
    data class SetCars(val ids: Set<CarId>) : SearchIntent
    data class SetPeriod(val preset: PeriodPreset) : SearchIntent

    data class RemoveCarFilter(val id: CarId) : SearchIntent
    data class RemoveCategoryFilter(val id: ServiceCategoryId) : SearchIntent
    data object RemovePeriodFilter : SearchIntent
    data object ClearFilters : SearchIntent
}

sealed interface SearchEvent {
    data class Failed(val error: SearchError) : SearchEvent
}

sealed interface SearchMutation {
    data class ResultsLoaded(val groups: List<CarSearchResult>) : SearchMutation
    data class QueryChanged(val query: String) : SearchMutation
    data object LoadFailed : SearchMutation

    data class FiltersChanged(val filters: SearchFilters) : SearchMutation
    data class DraftFiltersChanged(val filters: SearchFilters, val periodPreset: PeriodPreset?) : SearchMutation
    data class FiltersOpened(val periodPreset: PeriodPreset?) : SearchMutation
    data object FiltersDismissed : SearchMutation
    data class OptionsLoaded(val cars: List<Car>, val categories: List<ServiceCategory>) : SearchMutation
    data class FiltersPruned(val validCategoryIds: Set<ServiceCategoryId>) : SearchMutation
    data class CurrencyChanged(val currency: Currency) : SearchMutation
    data class DistanceUnitChanged(val unit: DistanceUnit) : SearchMutation
}

object SearchReducer {
    fun reduce(state: SearchState, mutation: SearchMutation): SearchState = when (mutation) {
        is SearchMutation.ResultsLoaded -> {
            state.copy(content = Content.Results(mutation.groups))
        }

        is SearchMutation.QueryChanged -> {
            state.copy(query = mutation.query)
        }

        SearchMutation.LoadFailed -> {
            when (state.content) {
                Content.Loading -> state.copy(content = Content.Results(emptyList()))
                is Content.Results -> state
            }
        }

        is SearchMutation.FiltersChanged -> {
            state.copy(
                filters = mutation.filters,
                draftFilters = mutation.filters,
                draftPeriodPreset = null,
                isFilterSheetVisible = false
            )
        }

        is SearchMutation.DraftFiltersChanged -> {
            state.copy(draftFilters = mutation.filters, draftPeriodPreset = mutation.periodPreset)
        }

        is SearchMutation.FiltersOpened -> {
            state.copy(
                isFilterSheetVisible = true,
                draftFilters = state.filters,
                draftPeriodPreset = mutation.periodPreset
            )
        }

        SearchMutation.FiltersDismissed -> {
            state.copy(isFilterSheetVisible = false)
        }

        is SearchMutation.OptionsLoaded -> {
            state.copy(cars = mutation.cars, categories = mutation.categories)
        }

        is SearchMutation.FiltersPruned -> {
            state.copy(
                filters = state.filters.copy(
                    categories = state.filters.categories.intersect(mutation.validCategoryIds)
                ),
                draftFilters = state.draftFilters.copy(
                    categories = state.draftFilters.categories.intersect(mutation.validCategoryIds)
                )
            )
        }

        is SearchMutation.CurrencyChanged -> state.copy(currency = mutation.currency)

        is SearchMutation.DistanceUnitChanged -> state.copy(distanceUnit = mutation.unit)
    }
}
