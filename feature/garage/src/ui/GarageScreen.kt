package ru.haykor.carmanager.feature.garage.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.tooling.preview.Preview
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import ru.haykor.carmanager.*
import ru.haykor.carmanager.core.designsystem.CmSegmentedGap
import ru.haykor.carmanager.core.designsystem.LocalSpacing
import ru.haykor.carmanager.core.designsystem.cmAnimateItem
import ru.haykor.carmanager.core.designsystem.cmSegmentedShape
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.model.Car
import ru.haykor.carmanager.core.domain.model.DistanceUnit
import ru.haykor.carmanager.core.domain.model.ReminderLevel
import ru.haykor.carmanager.core.ui.CarCard
import ru.haykor.carmanager.core.ui.ScreenTransition
import ru.haykor.carmanager.core.ui.SearchBar
import ru.haykor.carmanager.core.ui.sharedBounds
import ru.haykor.carmanager.core.ui.theme.AppTheme
import ru.haykor.carmanager.feature.garage.component.GarageComponent
import ru.haykor.carmanager.feature.garage.component.GarageIntent
import ru.haykor.carmanager.feature.garage.component.GarageState

// region composables
@Composable
fun GarageScreen(component: GarageComponent, modifier: Modifier = Modifier) {
    val state by component.state.subscribeAsState()

    GarageContent(
        state = state,
        onIntent = component::accept,
        modifier = modifier
    )
}

@Composable
internal fun GarageContent(state: GarageState, onIntent: (GarageIntent) -> Unit, modifier: Modifier = Modifier) {
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

    Scaffold(
        topBar = {
            if (state.content !is GarageState.Content.EmptyGarage) {
                GarageTopBar(
                    query = state.query,
                    onQueryChange = { onIntent(GarageIntent.QueryChanged(it)) },
                    onClearQuery = { onIntent(GarageIntent.ClearQueryClicked) },
                    scrollBehavior = scrollBehavior
                )
            }
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { onIntent(GarageIntent.AddCarClicked) }) {
                Icon(painterResource(Res.drawable.plus), contentDescription = stringResource(Res.string.garage_add_car))
            }
        },
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection)
    ) { padding ->
        GarageBody(state = state, onIntent = onIntent, padding = padding)
    }
}

@Composable
fun GarageTopBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onClearQuery: () -> Unit,
    scrollBehavior: TopAppBarScrollBehavior,
    modifier: Modifier = Modifier
) {
    TopAppBar(
        scrollBehavior = scrollBehavior,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
            scrolledContainerColor = MaterialTheme.colorScheme.background
        ),
        title = {
            SearchBar(
                query = query,
                onQueryChange = onQueryChange,
                onClearQuery = onClearQuery,
                placeholder = stringResource(Res.string.search_hint)
            )
        },
        modifier = modifier
    )
}

@Composable
private fun GarageBody(
    state: GarageState,
    onIntent: (GarageIntent) -> Unit,
    padding: PaddingValues,
    modifier: Modifier = Modifier
) {
    val spacing = LocalSpacing.current
    val body = when (val content = state.content) {
        GarageState.Content.Loading -> GarageBodyState.Loading
        is GarageState.Content.EmptySearch -> GarageBodyState.EmptySearch(content.query)
        GarageState.Content.EmptyGarage -> GarageBodyState.EmptyGarage
        is GarageState.Content.Cars -> GarageBodyState.Cars(content.items)
    }

    AnimatedContent(
        targetState = body,
        transitionSpec = {
            fadeIn(animationSpec = ScreenTransition.springSpec) togetherWith
                fadeOut(animationSpec = ScreenTransition.springSpec)
        },
        contentKey = { it is GarageBodyState.Cars },
        label = "GarageBody",
        modifier = modifier
            .fillMaxSize()
            .padding(top = spacing.xs)
    ) { target ->
        when (target) {
            GarageBodyState.Loading -> Unit

            is GarageBodyState.EmptySearch -> GarageEmptySearch(
                query = target.query,
                modifier = Modifier.padding(padding)
            )

            GarageBodyState.EmptyGarage -> GarageEmpty(
                onAddClick = { onIntent(GarageIntent.AddCarClicked) },
                modifier = Modifier.padding(padding)
            )

            is GarageBodyState.Cars -> GarageCarsList(
                items = target.items,
                reminderLevels = state.reminderLevels,
                distanceUnit = state.distanceUnit,
                padding = padding,
                onIntent = onIntent
            )
        }
    }
}

@Composable
private fun GarageCarsList(
    items: List<Car>,
    reminderLevels: Map<CarId, ReminderLevel>,
    distanceUnit: DistanceUnit,
    padding: PaddingValues,
    onIntent: (GarageIntent) -> Unit
) {
    val spacing = LocalSpacing.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = padding,
        verticalArrangement = Arrangement.spacedBy(CmSegmentedGap)
    ) {
        itemsIndexed(items, key = { _, car -> car.id.value }) { index, car ->
            CarCard(
                car = car,
                distanceUnit = distanceUnit,
                reminderLevel = reminderLevels[car.id],
                shapes = cmSegmentedShape(index, items.size),
                onClick = { onIntent(GarageIntent.CarClicked(car.id)) },
                modifier = Modifier
                    .sharedBounds(key = car.id.value)
                    .padding(horizontal = spacing.md)
                    .cmAnimateItem()
            )
        }
    }
}

private sealed interface GarageBodyState {
    data object Loading : GarageBodyState
    data class EmptySearch(val query: String) : GarageBodyState
    data object EmptyGarage : GarageBodyState
    data class Cars(val items: List<Car>) : GarageBodyState
}

@Composable
private fun GarageEmpty(onAddClick: () -> Unit, modifier: Modifier = Modifier) {
    val spacing = LocalSpacing.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(spacing.xxl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(stringResource(Res.string.garage_empty_title), style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(spacing.md))
        OutlinedButton(onClick = onAddClick) { Text(stringResource(Res.string.garage_add_car)) }
    }
}

@Composable
private fun GarageEmptySearch(query: String, modifier: Modifier = Modifier) {
    val spacing = LocalSpacing.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(spacing.xxl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(stringResource(Res.string.garage_empty_on_query, query), style = MaterialTheme.typography.titleLarge)
    }
}

// endregion

// region preview

@Preview(showBackground = true)
@Composable
private fun GarageEmptyPreview() = AppTheme {
    GarageEmpty(onAddClick = {}, modifier = Modifier.fillMaxSize())
}

// endregion
