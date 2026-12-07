package ru.haykor.carmanager.feature.settings.component

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.update
import com.arkivanov.essenty.lifecycle.Lifecycle
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import ru.haykor.carmanager.core.domain.model.Currency
import ru.haykor.carmanager.core.domain.model.DistanceUnit
import ru.haykor.carmanager.core.domain.repository.UserPreferencesRepository
import ru.haykor.carmanager.core.presentation.component.createComponentScope
import ru.haykor.carmanager.core.result.DataResult

class DefaultSettingsComponent(
    componentContext: ComponentContext,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val onOpenReminderRules: () -> Unit,
    private val onOpenCategories: () -> Unit
) : SettingsComponent,
    ComponentContext by componentContext {

    private val scope = createComponentScope()
    private val _state = MutableValue(SettingsState())
    override val state: Value<SettingsState> = _state
    private val _events = Channel<SettingsEvent>(Channel.BUFFERED)
    override val events = _events.receiveAsFlow()

    init {
        userPreferencesRepository.observeCurrency()
            .onEach { reduce(SettingsMutation.CurrencyLoaded(it)) }
            .launchIn(scope)
        userPreferencesRepository.observeDistanceUnit()
            .onEach { reduce(SettingsMutation.DistanceUnitLoaded(it)) }
            .launchIn(scope)
    }

    override fun accept(intent: SettingsIntent) {
        if (lifecycle.state == Lifecycle.State.DESTROYED) return

        when (intent) {
            SettingsIntent.ReminderRulesClicked -> onOpenReminderRules()
            SettingsIntent.CategoriesClicked -> onOpenCategories()
            SettingsIntent.CurrencyClicked -> reduce(SettingsMutation.SetCurrencyDialogVisible(true))
            SettingsIntent.CurrencyDialogDismissed -> reduce(SettingsMutation.SetCurrencyDialogVisible(false))
            is SettingsIntent.CurrencySelected -> selectCurrency(intent.currency)
            is SettingsIntent.DistanceUnitSelected -> selectDistanceUnit(intent.unit)
        }
    }

    private fun selectCurrency(currency: Currency) {
        reduce(SettingsMutation.SetCurrencyDialogVisible(false))
        if (currency == state.value.currency) return

        scope.launch {
            when (val result = userPreferencesRepository.setCurrency(currency)) {
                is DataResult.Success -> Unit
                is DataResult.Failure -> _events.send(SettingsEvent.SaveFailed(result.error))
            }
        }
    }

    private fun selectDistanceUnit(unit: DistanceUnit) {
        if (unit == state.value.distanceUnit) return

        scope.launch {
            when (val result = userPreferencesRepository.setDistanceUnit(unit)) {
                is DataResult.Success -> Unit
                is DataResult.Failure -> _events.send(SettingsEvent.SaveFailed(result.error))
            }
        }
    }

    private fun reduce(mutation: SettingsMutation) {
        _state.update { SettingsReducer.reduce(it, mutation) }
    }
}

@Inject
@ContributesBinding(AppScope::class)
class DefaultSettingsComponentFactory(private val userPreferencesRepository: UserPreferencesRepository) :
    SettingsComponent.Factory {
    override fun create(
        ctx: ComponentContext,
        onOpenReminderRules: () -> Unit,
        onOpenCategories: () -> Unit
    ): SettingsComponent = DefaultSettingsComponent(
        componentContext = ctx,
        userPreferencesRepository = userPreferencesRepository,
        onOpenReminderRules = onOpenReminderRules,
        onOpenCategories = onOpenCategories
    )
}
