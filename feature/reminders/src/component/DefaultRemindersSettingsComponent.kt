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
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.error.ReminderRuleError
import ru.haykor.carmanager.core.domain.repository.ReminderRuleRepository
import ru.haykor.carmanager.core.domain.repository.ReminderScheduler
import ru.haykor.carmanager.core.domain.repository.ServiceCategoryRepository
import ru.haykor.carmanager.core.domain.usecase.ReminderRuleTarget
import ru.haykor.carmanager.core.domain.usecase.SaveReminderRuleUseCase
import ru.haykor.carmanager.core.presentation.component.createComponentScope
import ru.haykor.carmanager.core.result.DataResult

class DefaultRemindersSettingsComponent(
    componentContext: ComponentContext,
    private val saveRule: SaveReminderRuleUseCase,
    private val ruleRepository: ReminderRuleRepository,
    private val categoryRepository: ServiceCategoryRepository,
    private val scheduler: ReminderScheduler
) : RemindersSettingsComponent,
    ComponentContext by componentContext {

    private val scope = createComponentScope()

    private val _state = MutableValue(RemindersSettingsState())
    override val state: Value<RemindersSettingsState> = _state

    private val _events = Channel<RemindersSettingsEvent>(Channel.BUFFERED)
    override val events: Flow<RemindersSettingsEvent> = _events.receiveAsFlow()

    init {
        observeRows()
    }

    override fun accept(intent: RemindersSettingsIntent) {
        when (intent) {
            is RemindersSettingsIntent.Toggled -> toggle(intent.categoryId, intent.enabled)

            is RemindersSettingsIntent.EditClicked -> {
                state.value.rows.firstOrNull { it.category.id == intent.categoryId }?.let { row ->
                    reduce(RemindersSettingsMutation.EditorOpened(row.toEditorState()))
                }
            }

            is RemindersSettingsIntent.IntervalKmChanged -> {
                reduce(RemindersSettingsMutation.IntervalKmChanged(intent.value))
            }

            is RemindersSettingsIntent.IntervalMonthsChanged -> {
                reduce(RemindersSettingsMutation.IntervalMonthsChanged(intent.value))
            }

            RemindersSettingsIntent.SaveClicked -> saveEditor()

            RemindersSettingsIntent.EditorDismissed -> {
                if (!state.value.isSaving) reduce(RemindersSettingsMutation.EditorDismissed)
            }

            RemindersSettingsIntent.NotificationPermissionResult -> scheduler.requestImmediateCheck()
        }
    }

    private fun observeRows() {
        combine(
            categoryRepository.observeAll(),
            ruleRepository.observeRules()
        ) { categories, rules ->
            val categoryRules = rules.filter { it.carId == null }.associateBy { it.categoryId }
            RemindersSettingsMutation.RowsLoaded(
                categories.map { category -> CategoryRuleRow(category, categoryRules[category.id]) }
            )
        }
            .onEach(::reduce)
            .launchIn(scope)
    }

    private fun toggle(categoryId: ServiceCategoryId, enabled: Boolean) {
        val row = state.value.rows.firstOrNull { it.category.id == categoryId } ?: return
        when (val plan = RemindersSettingsReducer.togglePlan(row, enabled)) {
            is ReminderTogglePlan.Edit -> reduce(RemindersSettingsMutation.EditorOpened(row.toEditorState()))
            is ReminderTogglePlan.Save -> persist(plan)
        }
    }

    private fun persist(plan: ReminderTogglePlan.Save) {
        if (state.value.isSaving) return

        scope.launch {
            reduce(RemindersSettingsMutation.SaveStarted)
            when (
                val result = saveRule(
                    target = ReminderRuleTarget.Category(plan.categoryId),
                    intervalKm = plan.intervalKm,
                    intervalMonths = plan.intervalMonths,
                    enabled = plan.enabled
                )
            ) {
                is DataResult.Success -> onSaved()
                is DataResult.Failure -> onSaveFailed(result.error)
            }
        }
    }

    private fun saveEditor() {
        val editor = state.value.editor ?: return
        if (state.value.isSaving) return
        val inputs = editor.toIntervalInputs()
        inputs.parseError?.let { error ->
            reduce(RemindersSettingsMutation.SaveFailed(error))
            return
        }

        scope.launch {
            reduce(RemindersSettingsMutation.SaveStarted)
            when (
                val result = saveRule(
                    target = ReminderRuleTarget.Category(editor.categoryId),
                    intervalKm = inputs.km,
                    intervalMonths = inputs.months,
                    enabled = true
                )
            ) {
                is DataResult.Success -> onSaved()
                is DataResult.Failure -> onSaveFailed(result.error)
            }
        }
    }

    /** Scheduling is best-effort after a persisted save; a failure must not reopen or freeze the editor. */
    private suspend fun onSaved() {
        scheduleBestEffort { scheduler.sync() }
        scheduleBestEffort { scheduler.requestImmediateCheck() }
        reduce(RemindersSettingsMutation.SaveSucceeded)
    }

    private suspend fun onSaveFailed(error: ReminderRuleError) {
        reduce(RemindersSettingsMutation.SaveFailed(error))
        if (error is ReminderRuleError.Data) {
            _events.send(RemindersSettingsEvent.SaveFailed(error))
        }
    }

    private fun CategoryRuleRow.toEditorState() = ReminderRuleEditorState(
        categoryId = category.id,
        categoryName = category.name,
        intervalKm = rule?.intervalKm?.toString().orEmpty(),
        intervalMonths = rule?.intervalMonths?.toString().orEmpty()
    )

    private fun reduce(mutation: RemindersSettingsMutation) {
        _state.update { state -> RemindersSettingsReducer.reduce(state, mutation) }
    }
}

@ContributesBinding(AppScope::class)
@Inject
class DefaultRemindersSettingsComponentFactory(
    private val saveRule: SaveReminderRuleUseCase,
    private val ruleRepository: ReminderRuleRepository,
    private val categoryRepository: ServiceCategoryRepository,
    private val scheduler: ReminderScheduler
) : RemindersSettingsComponent.Factory {

    override fun create(ctx: ComponentContext): RemindersSettingsComponent = DefaultRemindersSettingsComponent(
        componentContext = ctx,
        saveRule = saveRule,
        ruleRepository = ruleRepository,
        categoryRepository = categoryRepository,
        scheduler = scheduler
    )
}
