package ru.haykor.carmanager.feature.garage.component

import androidx.compose.runtime.Stable
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.model.Car
import ru.haykor.carmanager.core.domain.model.DistanceUnit
import ru.haykor.carmanager.core.domain.model.ReminderLevel
import ru.haykor.carmanager.feature.garage.component.GarageState.Content

@Stable
data class GarageState(
    val query: String = "",
    val content: Content = Content.Loading,
    val reminderLevels: Map<CarId, ReminderLevel> = emptyMap(),
    val distanceUnit: DistanceUnit = DistanceUnit.DEFAULT
) {
    sealed interface Content {
        data object Loading : Content
        data object EmptyGarage : Content
        data class EmptySearch(val query: String) : Content
        data class Cars(val items: List<Car>) : Content
    }
}

sealed interface GarageIntent {
    data object AddCarClicked : GarageIntent
    data class CarClicked(val id: CarId) : GarageIntent
    data class QueryChanged(val query: String) : GarageIntent
    data object ClearQueryClicked : GarageIntent
}

sealed interface GarageMutation {
    data object LoadingStarted : GarageMutation
    data class CarsLoaded(val items: List<Car>) : GarageMutation
    data class ReminderLevelsChanged(val levels: Map<CarId, ReminderLevel>) : GarageMutation
    data class QueryChanged(val query: String) : GarageMutation
    data class DistanceUnitChanged(val unit: DistanceUnit) : GarageMutation
}

object GarageReducer {
    fun reduce(state: GarageState, mutation: GarageMutation): GarageState = when (mutation) {
        is GarageMutation.CarsLoaded -> {
            val content = when {
                mutation.items.isNotEmpty() -> Content.Cars(mutation.items)
                state.query.isBlank() -> Content.EmptyGarage
                else -> Content.EmptySearch(state.query.trim())
            }
            state.copy(content = content)
        }

        is GarageMutation.ReminderLevelsChanged -> {
            state.copy(reminderLevels = mutation.levels)
        }

        GarageMutation.LoadingStarted -> {
            state.copy(content = Content.Loading)
        }

        is GarageMutation.QueryChanged -> {
            state.copy(query = mutation.query)
        }

        is GarageMutation.DistanceUnitChanged -> {
            state.copy(distanceUnit = mutation.unit)
        }
    }
}
