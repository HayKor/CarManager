package ru.haykor.carmanager.feature.search.ui

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import ru.haykor.carmanager.*
import ru.haykor.carmanager.core.designsystem.CmDateRangePickerDialog
import ru.haykor.carmanager.core.designsystem.CmFilterChip
import ru.haykor.carmanager.core.designsystem.CmSegmentedGap
import ru.haykor.carmanager.core.designsystem.LocalSpacing
import ru.haykor.carmanager.core.designsystem.cmAnimateItem
import ru.haykor.carmanager.core.designsystem.cmSegmentedShape
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.PlateCountry
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.model.*
import ru.haykor.carmanager.core.presentation.coroutines.ObserveAsEvents
import ru.haykor.carmanager.core.ui.*
import ru.haykor.carmanager.core.ui.theme.AppTheme
import ru.haykor.carmanager.feature.search.component.*
import ru.haykor.carmanager.feature.search.component.SearchState.Content

// region composables
@Composable
fun SearchScreen(component: SearchComponent, modifier: Modifier = Modifier) {
    val state by component.state.subscribeAsState()

    val context = LocalContext.current
    ObserveAsEvents(component.events) { event ->
        when (event) {
            is SearchEvent.Failed -> {
                Toast.makeText(context, getString(event.error.toUiText()), Toast.LENGTH_SHORT).show()
            }
        }
    }

    SearchContent(
        state = state,
        onIntent = component::accept,
        modifier = modifier
    )
}

@Composable
internal fun SearchContent(state: SearchState, onIntent: (SearchIntent) -> Unit, modifier: Modifier = Modifier) {
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

    Scaffold(
        topBar = {
            TopAppBar(
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    SearchBar(
                        query = state.query,
                        onQueryChange = { onIntent(SearchIntent.QueryChanged(it)) },
                        onClearQuery = { onIntent(SearchIntent.ClearQueryClicked) },
                        placeholder = stringResource(Res.string.search_hint)
                    )
                }
            )
        },
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection)
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            ActiveFiltersRow(state = state, onIntent = onIntent)

            Box(modifier = Modifier.weight(1f)) {
                when (val content = state.content) {
                    Content.Loading -> Unit

                    is Content.Results -> SearchBody(
                        query = state.query,
                        filters = state.filters,
                        groups = content.groups,
                        onIntent = onIntent
                    )
                }
            }
        }
    }

    if (state.isFilterSheetVisible) {
        FilterSheet(state = state, onIntent = onIntent)
    }
}

@Composable
private fun ActiveFiltersRow(state: SearchState, onIntent: (SearchIntent) -> Unit) {
    val spacing = LocalSpacing.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = spacing.md, vertical = spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CmFilterChip(
            selected = state.activeFilterCount > 0,
            onClick = { onIntent(SearchIntent.OpenFilters) },
            leadingIcon = {
                Icon(
                    painter = painterResource(Res.drawable.tune),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            },
            label = { Text(stringResource(Res.string.search_filters_count, state.activeFilterCount)) }
        )

        state.filters.carIds.forEach { id ->
            val car = state.cars.firstOrNull { it.id == id } ?: return@forEach
            ActiveFilterChip(
                text = car.title,
                onClick = { onIntent(SearchIntent.RemoveCarFilter(id)) }
            )
        }

        state.filters.categories.forEach { id ->
            val category = state.categories.firstOrNull { it.id == id } ?: return@forEach
            ActiveFilterChip(
                text = category.name,
                onClick = { onIntent(SearchIntent.RemoveCategoryFilter(id)) }
            )
        }

        state.filters.period?.let { period ->
            ActiveFilterChip(
                text = stringResource(
                    Res.string.search_filters_period_range,
                    formatDate(period.from),
                    formatDate(period.to)
                ),
                onClick = { onIntent(SearchIntent.RemovePeriodFilter) }
            )
        }
    }
}

@Composable
private fun ActiveFilterChip(text: String, onClick: () -> Unit) {
    CmFilterChip(
        selected = true,
        onClick = onClick,
        label = {
            Text(
                text = text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        trailingIcon = {
            Icon(
                painter = painterResource(Res.drawable.close),
                contentDescription = stringResource(Res.string.search_filters_remove),
                modifier = Modifier.size(18.dp)
            )
        }
    )
}

@Composable
private fun SearchBody(
    query: String,
    filters: SearchFilters,
    groups: List<CarSearchResult>,
    onIntent: (SearchIntent) -> Unit,
    modifier: Modifier = Modifier
) {
    val body = when {
        groups.isEmpty() && query.isBlank() && filters.isEmpty -> SearchBodyState.EmptyHistory
        groups.isEmpty() && query.isBlank() -> SearchBodyState.EmptyFilters
        groups.isEmpty() -> SearchBodyState.EmptyQuery(query.trim())
        else -> SearchBodyState.Results(groups)
    }

    AnimatedContent(
        targetState = body,
        transitionSpec = {
            fadeIn(animationSpec = ScreenTransition.springSpec) togetherWith
                fadeOut(animationSpec = ScreenTransition.springSpec)
        },
        contentKey = { it is SearchBodyState.Results },
        label = "SearchBody",
        modifier = modifier.fillMaxSize()
    ) { target ->
        when (target) {
            SearchBodyState.EmptyHistory -> SearchEmpty(
                text = stringResource(Res.string.search_empty_history)
            )

            SearchBodyState.EmptyFilters -> SearchEmpty(
                text = stringResource(Res.string.search_empty_on_filters)
            )

            is SearchBodyState.EmptyQuery -> SearchEmpty(
                text = stringResource(Res.string.search_empty_on_query, target.query)
            )

            is SearchBodyState.Results -> SearchResultsList(
                groups = target.groups,
                onIntent = onIntent
            )
        }
    }
}

@Composable
private fun SearchResultsList(groups: List<CarSearchResult>, onIntent: (SearchIntent) -> Unit) {
    val spacing = LocalSpacing.current
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = spacing.md)
            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)),
        contentPadding = PaddingValues(top = spacing.xs)
    ) {
        groups.forEachIndexed { groupIndex, group ->
            if (groupIndex > 0) {
                item(key = "gap_${group.car.id.value}") {
                    Spacer(Modifier.height(spacing.xl))
                }
            }

            stickyHeader(key = "car_${group.car.id.value}") {
                SearchCarHeader(
                    car = group.car,
                    hasRecords = !group.isEmpty,
                    onClick = { onIntent(SearchIntent.CarClicked(group.car.id)) },
                    modifier = Modifier
                        .padding(bottom = CmSegmentedGap / 2)
                        .cmAnimateItem()
                )
            }

            val timeline = group.timelineItems
            itemsIndexed(
                items = timeline,
                key = { _, item ->
                    when (item) {
                        is ServiceTimelineItem.SingleRecord -> "record_${item.details.record.id.value}"
                        is ServiceTimelineItem.Bundle -> "bundle_${item.details.bundle.id.value}"
                    }
                }
            ) { index, item ->
                val shapes = cmSegmentedShape(index + 1, timeline.size + 1)
                when (item) {
                    is ServiceTimelineItem.SingleRecord -> {
                        ServiceRecordRow(
                            record = item.details,
                            shapes = shapes,
                            onClick = { onIntent(SearchIntent.RecordClicked(item.details.record.id)) },
                            modifier = Modifier
                                .sharedBounds(key = item.details.record.id.value)
                                .padding(bottom = CmSegmentedGap / 2)
                                .cmAnimateItem()
                        )
                    }

                    is ServiceTimelineItem.Bundle -> {
                        ServiceBundleCard(
                            bundle = item.details,
                            shapes = shapes,
                            onClick = { onIntent(SearchIntent.BundleClicked(item.details.bundle.id)) },
                            modifier = Modifier
                                .sharedBounds(key = item.details.bundle.id.value)
                                .padding(bottom = CmSegmentedGap / 2)
                                .cmAnimateItem()
                        )
                    }
                }
            }
        }
    }
}

private sealed interface SearchBodyState {
    data object EmptyHistory : SearchBodyState
    data object EmptyFilters : SearchBodyState
    data class EmptyQuery(val query: String) : SearchBodyState
    data class Results(val groups: List<CarSearchResult>) : SearchBodyState
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun FilterSheet(state: SearchState, onIntent: (SearchIntent) -> Unit) {
    val spacing = LocalSpacing.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var carQuery by remember { mutableStateOf("") }
    var showRangePicker by remember { mutableStateOf(false) }
    val filteredCars = remember(state.cars, carQuery) {
        if (carQuery.isBlank()) {
            state.cars
        } else {
            state.cars.filter { car ->
                car.title.contains(carQuery, ignoreCase = true) ||
                    car.plate.orEmpty().contains(carQuery, ignoreCase = true)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = { onIntent(SearchIntent.DismissFilters) },
        sheetState = sheetState
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = spacing.lg, end = spacing.lg, bottom = spacing.xl),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            item {
                Text(
                    text = stringResource(Res.string.search_filters),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(top = spacing.xs)
                )
            }

            item {
                SearchBar(
                    query = carQuery,
                    onQueryChange = { carQuery = it },
                    onClearQuery = { carQuery = "" },
                    placeholder = stringResource(Res.string.search_filters_car_search_hint)
                )
            }

            if (filteredCars.isEmpty()) {
                item {
                    Text(
                        text = stringResource(Res.string.search_filters_no_cars),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(filteredCars, key = { it.id.value }) { car ->
                    CarFilterRow(
                        car = car,
                        checked = car.id in state.draftFilters.carIds,
                        onCheckedChange = {
                            val carIds = if (car.id in state.draftFilters.carIds) {
                                state.draftFilters.carIds - car.id
                            } else {
                                state.draftFilters.carIds + car.id
                            }
                            onIntent(SearchIntent.SetCars(carIds))
                        }
                    )
                }
            }

            item {
                HorizontalDivider(modifier = Modifier.padding(vertical = spacing.xs))
                Text(
                    text = stringResource(Res.string.search_filters_categories),
                    style = MaterialTheme.typography.titleMedium
                )
            }

            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    state.categories.forEach { category ->
                        val selected = category.id in state.draftFilters.categories
                        CmFilterChip(
                            selected = selected,
                            onClick = { onIntent(SearchIntent.ToggleCategory(category.id)) },
                            label = { Text(category.name) },
                            leadingIcon = if (selected) {
                                {
                                    Icon(
                                        painter = painterResource(Res.drawable.check),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else {
                                null
                            }
                        )
                    }
                }
            }

            item {
                HorizontalDivider(modifier = Modifier.padding(vertical = spacing.xs))
                Text(
                    text = stringResource(Res.string.search_filters_period),
                    style = MaterialTheme.typography.titleMedium
                )
            }

            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    CmFilterChip(
                        selected = state.draftPeriodPreset == PeriodPreset.Last30Days,
                        onClick = { onIntent(SearchIntent.SetPeriod(PeriodPreset.Last30Days)) },
                        label = { Text(stringResource(Res.string.search_filters_last_30_days)) }
                    )
                    CmFilterChip(
                        selected = state.draftPeriodPreset == PeriodPreset.LastYear,
                        onClick = { onIntent(SearchIntent.SetPeriod(PeriodPreset.LastYear)) },
                        label = { Text(stringResource(Res.string.search_filters_last_year)) }
                    )
                    CmFilterChip(
                        selected = state.draftPeriodPreset == PeriodPreset.AllTime,
                        onClick = { onIntent(SearchIntent.SetPeriod(PeriodPreset.AllTime)) },
                        label = { Text(stringResource(Res.string.search_filters_all_time)) }
                    )
                    CmFilterChip(
                        selected = state.draftPeriodPreset is PeriodPreset.Custom,
                        onClick = { showRangePicker = true },
                        label = {
                            val period = state.draftFilters.period
                            Text(
                                if (period == null) {
                                    stringResource(Res.string.search_filters_custom_range)
                                } else {
                                    stringResource(
                                        Res.string.search_filters_period_range,
                                        formatDate(period.from),
                                        formatDate(period.to)
                                    )
                                }
                            )
                        }
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm, Alignment.End)
                ) {
                    TextButton(
                        onClick = {
                            carQuery = ""
                            onIntent(SearchIntent.ResetDraftFilters)
                        }
                    ) {
                        Text(stringResource(Res.string.search_filters_reset))
                    }
                    Button(onClick = { onIntent(SearchIntent.ApplyFilters) }) {
                        Text(stringResource(Res.string.search_filters_apply))
                    }
                }
            }
        }
    }

    if (showRangePicker) {
        CmDateRangePickerDialog(
            initialStartMillis = state.draftFilters.period?.from,
            initialEndMillis = state.draftFilters.period?.to,
            confirmLabel = stringResource(Res.string.confirm),
            dismissLabel = stringResource(Res.string.cancel),
            onConfirm = { from, to ->
                onIntent(SearchIntent.SetPeriod(PeriodPreset.Custom(from, to)))
                showRangePicker = false
            },
            onDismiss = { showRangePicker = false }
        )
    }
}

@Composable
private fun CarFilterRow(car: Car, checked: Boolean, onCheckedChange: () -> Unit) {
    val spacing = LocalSpacing.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onCheckedChange)
            .padding(vertical = spacing.xxs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = { onCheckedChange() })
        Spacer(Modifier.width(spacing.sm))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = car.title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            car.plate?.takeIf { it.isNotBlank() }?.let { plate ->
                Text(
                    text = plate,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SearchCarHeader(car: Car, hasRecords: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val distanceUnit = LocalFormatSettings.current.distanceUnit
    val subtitle = listOfNotNull(
        stringResource(distanceUnit.mileageRes(), formatNumber(car.mileage)),
        car.plate
    ).joinToString(" · ")

    val spacing = LocalSpacing.current
    val bottomDp by animateDpAsState(targetValue = if (hasRecords) spacing.default else spacing.xl)

    Surface(
        onClick = onClick,
        shape =
            RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomEnd = bottomDp, bottomStart = bottomDp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = spacing.lg, vertical = spacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(spacing.xxs)
            ) {
                Text(
                    text = car.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                painter = painterResource(Res.drawable.keyboard_arrow_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SearchEmpty(text: String, modifier: Modifier = Modifier) {
    val spacing = LocalSpacing.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(spacing.xxl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center
        )
    }
}

// endregion

// region preview
private val previewCar = Car(
    id = CarId.random(),
    brand = "Nissan",
    model = "Qashqai",
    year = 2010,
    note = "My family car",
    vin = "SJNFAAJ10U1234567",
    plateCountry = PlateCountry.RU,
    plate = "С123ОМ77",
    mileage = 128_400,
    photoUri = null,
    createdAt = 0L,
    updatedAt = 0L
)

private val previewRecord = ServiceRecordDetails(
    record = ServiceRecord(
        id = ServiceRecordId.random(),
        carId = previewCar.id,
        atMileage = 120_000,
        price = 1500,
        categoryId = ServiceCategoryId.random(),
        note = "Replaced oil and oil filter",
        date = 0L,
        createdAt = 0L,
        updatedAt = 0L
    ),
    category = ServiceCategory(
        id = ServiceCategoryId.random(),
        name = "Oil Change"
    )
)

private val previewRecordOther = ServiceRecordDetails(
    record = previewRecord.record.copy(
        id = ServiceRecordId.random(),
        atMileage = 128_000,
        price = 4200,
        note = "Replaced brake pads"
    ),
    category = ServiceCategory(
        id = ServiceCategoryId.random(),
        name = "Brake Service"
    )
)

private val previewResults = Content.Results(
    groups = listOf(
        CarSearchResult(car = previewCar, records = listOf(previewRecord, previewRecordOther))
    )
)

@Preview(showBackground = true)
@Composable
private fun SearchContentPreview() = AppTheme {
    SearchContent(
        state = SearchState(
            query = "oil",
            filters = SearchFilters(carIds = setOf(previewCar.id)),
            cars = listOf(previewCar),
            categories = listOf(previewRecord.category, previewRecordOther.category),
            content = previewResults
        ),
        onIntent = {}
    )
}
// endregion
