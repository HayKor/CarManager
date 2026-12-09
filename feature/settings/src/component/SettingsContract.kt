package ru.haykor.carmanager.feature.settings.component

import androidx.compose.runtime.Immutable
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.model.Currency
import ru.haykor.carmanager.core.domain.model.DistanceUnit

@Immutable
data class SettingsState(
    val currency: Currency = Currency.DEFAULT,
    val distanceUnit: DistanceUnit = DistanceUnit.DEFAULT,
    val isCurrencyDialogVisible: Boolean = false
)

sealed interface SettingsIntent {
    data object ReminderRulesClicked : SettingsIntent
    data object CategoriesClicked : SettingsIntent
    data object CurrencyClicked : SettingsIntent
    data class CurrencySelected(val currency: Currency) : SettingsIntent
    data object CurrencyDialogDismissed : SettingsIntent
    data class DistanceUnitSelected(val unit: DistanceUnit) : SettingsIntent
}

sealed interface SettingsEvent {
    data class SaveFailed(val error: DataError) : SettingsEvent
}

sealed interface SettingsMutation {
    data class CurrencyLoaded(val currency: Currency) : SettingsMutation
    data class DistanceUnitLoaded(val unit: DistanceUnit) : SettingsMutation
    data class SetCurrencyDialogVisible(val visible: Boolean) : SettingsMutation
}

object SettingsReducer {
    fun reduce(state: SettingsState, mutation: SettingsMutation): SettingsState = when (mutation) {
        is SettingsMutation.CurrencyLoaded -> state.copy(currency = mutation.currency)
        is SettingsMutation.DistanceUnitLoaded -> state.copy(distanceUnit = mutation.unit)
        is SettingsMutation.SetCurrencyDialogVisible -> state.copy(isCurrencyDialogVisible = mutation.visible)
    }
}
