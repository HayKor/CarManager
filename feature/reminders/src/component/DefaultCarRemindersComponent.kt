package ru.haykor.carmanager.feature.reminders.component

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.update
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.error.ReminderRuleError
import ru.haykor.carmanager.core.domain.model.ReminderRule
import ru.haykor.carmanager.core.domain.repository.CarRepository
import ru.haykor.carmanager.core.domain.repository.ReminderRuleRepository
import ru.haykor.carmanager.core.domain.repository.ReminderScheduler
import ru.haykor.carmanager.core.domain.repository.ServiceCategoryRepository
import ru.haykor.carmanager.core.domain.repository.UserPreferencesRepository
import ru.haykor.carmanager.core.domain.usecase.ClearCarReminderRuleUseCase
import ru.haykor.carmanager.core.domain.usecase.ReminderRuleTarget
import ru.haykor.carmanager.core.domain.usecase.SaveReminderRuleUseCase
import ru.haykor.carmanager.core.presentation.component.createComponentScope
import ru.haykor.carmanager.core.result.DataResult
import ru.haykor.carmanager.core.ui.title

class DefaultCarRemindersComponent(
    componentContext: ComponentContext,
    private val carId: CarId,
    private val saveRule: SaveReminderRuleUseCase,
    private val clearCarRule: ClearCarReminderRuleUseCase,
    private val ruleRepository: ReminderRuleRepository,
    private val categoryRepository: ServiceCategoryRepository,
    private val carRepository: CarRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val scheduler: ReminderScheduler,
    private val onBack: () -> Unit
) : CarRemindersComponent,
    ComponentContext by componentContext {

    private val scope = createComponentScope()

    private val _state = MutableValue(CarRemindersState())
    override val state: Value<CarRemindersState> = _state

    private val _events = Channel<CarRemindersEvent>(Channel.BUFFERED)
    override val events: Flow<CarRemindersEvent> = _events.receiveAsFlow()

    /** Latest rules, used to rebuild the editor without waiting for a new emission. */
    private var rules: List<ReminderRule> = emptyList()

    init {
        observe()
        userPreferencesRepository.observeDistanceUnit()
            .onEach { reduce(CarRemindersMutation.DistanceUnitChanged(it)) }
            .launchIn(scope)
    }

    override fun accept(intent: CarRemindersIntent) {
        when (intent) {
            CarRemindersIntent.BackClicked -> onBack()

            is CarRemindersIntent.RowClicked -> openEditor(intent.categoryId)

            is CarRemindersIntent.ModeChanged -> {
                if (!state.value.isSaving) reduce(CarRemindersMutation.ModeChanged(intent.mode))
            }

            is CarRemindersIntent.IntervalKmChanged -> {
                if (!state.value.isSaving) reduce(CarRemindersMutation.IntervalKmChanged(intent.value))
            }

            is CarRemindersIntent.IntervalMonthsChanged -> {
                if (!state.value.isSaving) reduce(CarRemindersMutation.IntervalMonthsChanged(intent.value))
            }

            CarRemindersIntent.SaveClicked -> save()

            CarRemindersIntent.EditorDismissed -> {
                if (!state.value.isSaving) reduce(CarRemindersMutation.EditorDismissed)
            }

            CarRemindersIntent.NotificationPermissionResult -> scheduler.requestImmediateCheck()
        }
    }

    private fun observe() {
        combine(
            carRepository.observeCar(carId),
            categoryRepository.observeAll(),
            ruleRepository.observeRules()
        ) { car, categories, currentRules ->
            rules = currentRules
            CarRemindersMutation.DataLoaded(
                carTitle = car?.title.orEmpty(),
                rows = CarRemindersReducer.rows(categories, currentRules, carId)
            )
        }
            .onEach(::reduce)
            .launchIn(scope)
    }

    private fun openEditor(categoryId: ServiceCategoryId) {
        val row = state.value.rows.firstOrNull { it.category.id == categoryId } ?: return
        val carRule = rules.firstOrNull { it.carId == carId && it.categoryId == categoryId }
        val defaultRule = rules.firstOrNull { it.carId == null && it.categoryId == categoryId }
        reduce(CarRemindersMutation.EditorOpened(CarRemindersReducer.editorFor(row, carRule, defaultRule)))
    }

    private fun save() {
        val editor = state.value.editor ?: return
        if (state.value.isSaving) return

        scope.launch {
            reduce(CarRemindersMutation.SaveStarted)
            val result = when (val plan = CarRemindersReducer.savePlan(editor)) {
                is CarRuleSavePlan.Clear -> clearCarRule(carId, plan.categoryId)

                is CarRuleSavePlan.Invalid -> {
                    onSaveFailed(plan.error)
                    return@launch
                }

                is CarRuleSavePlan.Save -> saveRule(
                    target = ReminderRuleTarget.Car(carId, plan.categoryId),
                    intervalKm = plan.intervalKm,
                    intervalMonths = plan.intervalMonths,
                    enabled = plan.enabled
                )
            }
            when (result) {
                is DataResult.Success -> onSaved()
                is DataResult.Failure -> onSaveFailed(result.error)
            }
        }
    }

    /** Scheduling is best-effort after a persisted save; a failure must not reopen or freeze the editor. */
    private suspend fun onSaved() {
        scheduleBestEffort { scheduler.sync() }
        scheduleBestEffort { scheduler.requestImmediateCheck() }
        reduce(CarRemindersMutation.SaveSucceeded)
    }

    private suspend fun onSaveFailed(error: ReminderRuleError) {
        reduce(CarRemindersMutation.SaveFailed(error))
        if (error is ReminderRuleError.Data) {
            _events.send(CarRemindersEvent.SaveFailed(error))
        }
    }

    private fun reduce(mutation: CarRemindersMutation) {
        _state.update { state -> CarRemindersReducer.reduce(state, mutation) }
    }
}

@ContributesBinding(AppScope::class)
@Inject
class DefaultCarRemindersComponentFactory(
    private val saveRule: SaveReminderRuleUseCase,
    private val clearCarRule: ClearCarReminderRuleUseCase,
    private val ruleRepository: ReminderRuleRepository,
    private val categoryRepository: ServiceCategoryRepository,
    private val carRepository: CarRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val scheduler: ReminderScheduler
) : CarRemindersComponent.Factory {

    override fun create(ctx: ComponentContext, carId: CarId, onBack: () -> Unit): CarRemindersComponent =
        DefaultCarRemindersComponent(
            componentContext = ctx,
            carId = carId,
            saveRule = saveRule,
            clearCarRule = clearCarRule,
            ruleRepository = ruleRepository,
            categoryRepository = categoryRepository,
            carRepository = carRepository,
            userPreferencesRepository = userPreferencesRepository,
            scheduler = scheduler,
            onBack = onBack
        )
}
