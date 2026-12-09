package ru.haykor.carmanager.feature.search.component

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.update
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.model.DateRange
import ru.haykor.carmanager.core.domain.model.SearchFilters
import ru.haykor.carmanager.core.domain.model.ServiceCategory
import ru.haykor.carmanager.core.domain.repository.CarRepository
import ru.haykor.carmanager.core.domain.repository.ServiceCategoryRepository
import ru.haykor.carmanager.core.domain.repository.UserPreferencesRepository
import ru.haykor.carmanager.core.domain.usecase.SearchCarsRecordsUseCase
import ru.haykor.carmanager.core.presentation.component.createComponentScope
import ru.haykor.carmanager.core.result.DataResult
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

class DefaultSearchComponent(
    componentContext: ComponentContext,
    private val searchCarsRecords: SearchCarsRecordsUseCase,
    private val carRepository: CarRepository,
    private val categoryRepository: ServiceCategoryRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val clock: Clock,
    private val onOpenCar: (CarId) -> Unit,
    private val onOpenRecord: (ServiceRecordId) -> Unit
) : SearchComponent,
    ComponentContext by componentContext {

    private val scope = createComponentScope()

    private val _state = MutableValue(SearchState())
    override val state: Value<SearchState> = _state

    private val _events = Channel<SearchEvent>(Channel.BUFFERED)
    override val events: Flow<SearchEvent> = _events.receiveAsFlow()

    private val queryFlow = MutableStateFlow("")
    private val filtersFlow = MutableStateFlow(SearchFilters())

    init {
        observeQuery()
        observeFilterOptions()
        observeCurrency()
        observeDistanceUnit()
    }

    override fun accept(intent: SearchIntent) = when (intent) {
        is SearchIntent.QueryChanged -> {
            reduce(SearchMutation.QueryChanged(intent.query))
            queryFlow.update { intent.query }
        }

        SearchIntent.ClearQueryClicked -> {
            reduce(SearchMutation.QueryChanged(""))
            queryFlow.update { "" }
        }

        is SearchIntent.CarClicked -> onOpenCar(intent.id)

        is SearchIntent.RecordClicked -> onOpenRecord(intent.id)

        SearchIntent.OpenFilters -> {
            val period = state.value.filters.period
            val preset = period?.let { PeriodPreset.Custom(it.from, it.to) } ?: PeriodPreset.AllTime
            reduce(SearchMutation.FiltersOpened(preset))
        }

        SearchIntent.DismissFilters -> reduce(SearchMutation.FiltersDismissed)

        SearchIntent.ApplyFilters -> applyFilters(state.value.draftFilters)

        SearchIntent.ResetDraftFilters -> {
            reduce(SearchMutation.DraftFiltersChanged(SearchFilters(), PeriodPreset.AllTime))
        }

        is SearchIntent.ToggleCategory -> {
            val draft = state.value.draftFilters
            val categories = if (intent.id in draft.categories) {
                draft.categories - intent.id
            } else {
                draft.categories + intent.id
            }
            reduce(
                SearchMutation.DraftFiltersChanged(draft.copy(categories = categories), state.value.draftPeriodPreset)
            )
        }

        is SearchIntent.SetCars -> {
            reduce(
                SearchMutation.DraftFiltersChanged(
                    state.value.draftFilters.copy(carIds = intent.ids),
                    state.value.draftPeriodPreset
                )
            )
        }

        is SearchIntent.SetPeriod -> {
            reduce(
                SearchMutation.DraftFiltersChanged(
                    state.value.draftFilters.copy(period = intent.preset.toDateRange()),
                    intent.preset
                )
            )
        }

        is SearchIntent.RemoveCarFilter -> {
            applyFilters(state.value.filters.copy(carIds = state.value.filters.carIds - intent.id))
        }

        is SearchIntent.RemoveCategoryFilter -> {
            applyFilters(state.value.filters.copy(categories = state.value.filters.categories - intent.id))
        }

        SearchIntent.RemovePeriodFilter -> {
            applyFilters(state.value.filters.copy(period = null))
        }

        SearchIntent.ClearFilters -> applyFilters(SearchFilters())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeQuery() {
        combine(
            queryFlow,
            filtersFlow
        ) { query, filters -> query to filters }
            .debounce(300.milliseconds)
            .distinctUntilChanged()
            .flatMapLatest { (query, filters) -> searchCarsRecords(query, filters) }
            .onEach { result ->
                when (result) {
                    is DataResult.Success -> reduce(SearchMutation.ResultsLoaded(result.data))

                    is DataResult.Failure -> {
                        _events.send(SearchEvent.Failed(result.error))
                        reduce(SearchMutation.LoadFailed)
                    }
                }
            }
            .launchIn(scope)
    }

    private fun observeFilterOptions() {
        combine(
            carRepository.observeCars(),
            categoryRepository.observeAll()
        ) { cars, categories -> cars to categories }
            .onEach { (cars, categories) ->
                pruneDeletedCategories(categories)
                reduce(SearchMutation.OptionsLoaded(cars, categories))
            }
            .launchIn(scope)
    }

    private fun observeCurrency() {
        userPreferencesRepository.observeCurrency()
            .onEach { reduce(SearchMutation.CurrencyChanged(it)) }
            .launchIn(scope)
    }

    private fun observeDistanceUnit() {
        userPreferencesRepository.observeDistanceUnit()
            .onEach { reduce(SearchMutation.DistanceUnitChanged(it)) }
            .launchIn(scope)
    }

    private fun pruneDeletedCategories(categories: List<ServiceCategory>) {
        if (categories.isEmpty()) return
        val validIds = categories.mapTo(hashSetOf()) { it.id }
        val currentFilters = filtersFlow.value
        val prunedFilters = currentFilters.copy(categories = currentFilters.categories.intersect(validIds))
        if (prunedFilters != currentFilters) {
            filtersFlow.update { prunedFilters }
            reduce(SearchMutation.FiltersPruned(validIds))
        } else if (state.value.draftFilters.categories.any { it !in validIds }) {
            reduce(SearchMutation.FiltersPruned(validIds))
        }
    }

    private fun applyFilters(filters: SearchFilters) {
        reduce(SearchMutation.FiltersChanged(filters))
        filtersFlow.update { filters }
    }

    private fun PeriodPreset.toDateRange(): DateRange? {
        val today = clock.now().toEpochMilliseconds()
        return when (this) {
            PeriodPreset.Last30Days -> DateRange(
                from = (today - 29.days.inWholeMilliseconds).startOfLocalDay(),
                to = today.endOfLocalDay()
            )

            PeriodPreset.LastYear -> DateRange(
                from = (today - 364.days.inWholeMilliseconds).startOfLocalDay(),
                to = today.endOfLocalDay()
            )

            PeriodPreset.AllTime -> null

            is PeriodPreset.Custom -> DateRange(from = from, to = to)
        }
    }

    private fun Long.startOfLocalDay(): Long {
        val timeZone = TimeZone.currentSystemDefault()
        return Instant.fromEpochMilliseconds(this)
            .toLocalDateTime(timeZone)
            .date
            .atStartOfDayIn(timeZone)
            .toEpochMilliseconds()
    }

    private fun Long.endOfLocalDay(): Long {
        val timeZone = TimeZone.currentSystemDefault()
        val date = Instant.fromEpochMilliseconds(this)
            .toLocalDateTime(timeZone)
            .date
        return date.plus(1, DateTimeUnit.DAY)
            .atStartOfDayIn(timeZone)
            .toEpochMilliseconds() - 1
    }

    private fun reduce(mutation: SearchMutation) {
        _state.update { state -> SearchReducer.reduce(state, mutation) }
    }
}

@ContributesBinding(AppScope::class)
@Inject
class DefaultSearchComponentFactory(
    private val searchCarsRecords: SearchCarsRecordsUseCase,
    private val carRepository: CarRepository,
    private val categoryRepository: ServiceCategoryRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val clock: Clock
) : SearchComponent.Factory {

    override fun create(
        ctx: ComponentContext,
        onOpenCar: (CarId) -> Unit,
        onOpenRecord: (ServiceRecordId) -> Unit
    ): SearchComponent = DefaultSearchComponent(
        componentContext = ctx,
        searchCarsRecords = searchCarsRecords,
        carRepository = carRepository,
        categoryRepository = categoryRepository,
        userPreferencesRepository = userPreferencesRepository,
        clock = clock,
        onOpenCar = onOpenCar,
        onOpenRecord = onOpenRecord
    )
}
