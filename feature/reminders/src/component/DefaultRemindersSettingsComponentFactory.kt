package ru.haykor.carmanager.feature.reminders.component

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.update
import com.arkivanov.essenty.lifecycle.Lifecycle
import com.arkivanov.essenty.lifecycle.doOnDestroy
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.error.ReminderRuleError
import ru.haykor.carmanager.core.domain.model.ReminderRule
import ru.haykor.carmanager.core.domain.repository.ReminderRuleRepository
import ru.haykor.carmanager.core.domain.repository.ReminderScheduler
import ru.haykor.carmanager.core.domain.repository.ServiceCategoryRepository
import ru.haykor.carmanager.core.domain.repository.UserPreferencesRepository
import ru.haykor.carmanager.core.domain.usecase.ReminderRuleTarget
import ru.haykor.carmanager.core.domain.usecase.SaveReminderRuleUseCase
import ru.haykor.carmanager.core.presentation.component.createComponentScope
import ru.haykor.carmanager.core.result.DataResult
import ru.haykor.carmanager.core.result.EmptyResult
import kotlin.coroutines.cancellation.CancellationException

private class DefaultRemindersSettingsComponent(
    componentContext: ComponentContext,
    private val categoryWrites: CategoryRuleWrites,
    private val ruleRepository: ReminderRuleRepository,
    private val categoryRepository: ServiceCategoryRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val scheduler: ReminderScheduler,
    private val onBack: () -> Unit
) : RemindersSettingsComponent,
    ComponentContext by componentContext {

    private val scope = createComponentScope()

    private val _state = MutableValue(RemindersSettingsState())
    override val state: Value<RemindersSettingsState> = _state

    private val _events = Channel<RemindersSettingsEvent>(Channel.BUFFERED)
    override val events: Flow<RemindersSettingsEvent> = _events.receiveAsFlow()

    init {
        lifecycle.doOnDestroy { _events.cancel() }
        observeRows()
        userPreferencesRepository.observeDistanceUnit()
            .onEach { reduce(RemindersSettingsMutation.DistanceUnitChanged(it)) }
            .launchIn(scope)
    }

    override fun accept(intent: RemindersSettingsIntent) {
        if (lifecycle.state == Lifecycle.State.DESTROYED) return

        when (intent) {
            RemindersSettingsIntent.BackClicked -> onBack()

            is RemindersSettingsIntent.Toggled -> toggle(intent.categoryId, intent.enabled)

            is RemindersSettingsIntent.EditClicked -> {
                val row = rowFor(intent.categoryId)
                if (row != null) openEditor(row, enabledOnSave = row.rule?.enabled == true)
            }

            is RemindersSettingsIntent.IntervalKmChanged -> {
                reduce(RemindersSettingsMutation.IntervalKmChanged(intent.value))
            }

            is RemindersSettingsIntent.IntervalMonthsChanged -> {
                reduce(RemindersSettingsMutation.IntervalMonthsChanged(intent.value))
            }

            RemindersSettingsIntent.SaveClicked -> saveEditor()

            RemindersSettingsIntent.EditorDismissed -> {
                if (state.value.editor?.isSaving != true) reduce(RemindersSettingsMutation.EditorDismissed)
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

    private fun rowFor(categoryId: ServiceCategoryId): CategoryRuleRow? =
        state.value.rows.firstOrNull { it.category.id == categoryId && it.pendingSave == null }

    private fun toggle(categoryId: ServiceCategoryId, enabled: Boolean) {
        val row = rowFor(categoryId) ?: return
        val wasEnabled = row.rule?.enabled == true
        if (enabled == wasEnabled || state.value.editor?.categoryId == categoryId) return

        when (val plan = RemindersSettingsReducer.togglePlan(row, enabled)) {
            is ReminderTogglePlan.Edit -> openEditor(row, enabledOnSave = true)

            is ReminderTogglePlan.Save -> persist(
                ReminderRule(plan.categoryId, null, plan.intervalKm, plan.intervalMonths, plan.enabled)
            )
        }
    }

    private fun openEditor(row: CategoryRuleRow, enabledOnSave: Boolean) {
        if (state.value.editor != null) return
        reduce(
            RemindersSettingsMutation.EditorOpened(
                ReminderRuleEditorState(
                    categoryId = row.category.id,
                    categoryName = row.category.name,
                    enabledOnSave = enabledOnSave,
                    intervalKm = row.rule?.intervalKm?.toString().orEmpty(),
                    intervalMonths = row.rule?.intervalMonths?.toString().orEmpty()
                )
            )
        )
    }

    private fun saveEditor() {
        val editor = state.value.editor ?: return
        if (rowFor(editor.categoryId) == null) return
        val inputs = editor.toIntervalInputs()
        inputs.parseError?.let { error ->
            reduce(RemindersSettingsMutation.SaveFailed(editor.categoryId, error))
            return
        }

        persist(ReminderRule(editor.categoryId, null, inputs.km, inputs.months, editor.enabledOnSave))
    }

    private fun persist(rule: ReminderRule) {
        reduce(RemindersSettingsMutation.SaveStarted(rule))
        categoryWrites.submit(rule) { result, enabled ->
            if (lifecycle.state == Lifecycle.State.DESTROYED) return@submit

            when (result) {
                is DataResult.Success -> {
                    reduce(RemindersSettingsMutation.SaveSucceeded(rule.categoryId))
                    if (enabled) _events.trySend(RemindersSettingsEvent.RuleEnabled)
                }

                is DataResult.Failure -> {
                    reduce(RemindersSettingsMutation.SaveFailed(rule.categoryId, result.error))
                    if (result.error is ReminderRuleError.Data) {
                        _events.trySend(RemindersSettingsEvent.SaveFailed(result.error))
                    }
                }
            }
        }
    }

    private fun reduce(mutation: RemindersSettingsMutation) {
        _state.update { state -> RemindersSettingsReducer.reduce(state, mutation) }
    }
}

// Accepted writes outlive the route, but each write and its scheduling run before the next write.
private class CategoryRuleWrites(
    private val saveRule: SaveReminderRuleUseCase,
    private val ruleRepository: ReminderRuleRepository,
    private val scheduler: ReminderScheduler
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutex = Mutex()

    fun submit(rule: ReminderRule, onWritten: (EmptyResult<ReminderRuleError>, Boolean) -> Unit) {
        scope.launch {
            mutex.withLock {
                // A previous screen may have saved while this save was queued. Use the committed value.
                val enabling = rule.enabled && isConfirmedOff(rule.categoryId)
                val result = saveRule(
                    target = ReminderRuleTarget.Category(rule.categoryId),
                    intervalKm = rule.intervalKm,
                    intervalMonths = rule.intervalMonths,
                    enabled = rule.enabled
                )
                onWritten(result, enabling)
                if (result is DataResult.Success) {
                    scheduleBestEffort { scheduler.sync() }
                    scheduleBestEffort { scheduler.requestImmediateCheck() }
                }
            }
        }
    }

    private suspend fun isConfirmedOff(categoryId: ServiceCategoryId): Boolean = try {
        ruleRepository.observeRules().first().none {
            it.carId == null && it.categoryId == categoryId && it.enabled
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        // An unknown previous state cannot justify a permission prompt, but does not prevent saving.
        false
    }
}

@ContributesBinding(AppScope::class)
@Inject
@SingleIn(AppScope::class)
class DefaultRemindersSettingsComponentFactory(
    saveRule: SaveReminderRuleUseCase,
    private val ruleRepository: ReminderRuleRepository,
    private val categoryRepository: ServiceCategoryRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val scheduler: ReminderScheduler
) : RemindersSettingsComponent.Factory {

    private val categoryWrites = CategoryRuleWrites(saveRule, ruleRepository, scheduler)

    override fun create(ctx: ComponentContext, onBack: () -> Unit): RemindersSettingsComponent =
        DefaultRemindersSettingsComponent(
            componentContext = ctx,
            categoryWrites = categoryWrites,
            ruleRepository = ruleRepository,
            categoryRepository = categoryRepository,
            userPreferencesRepository = userPreferencesRepository,
            scheduler = scheduler,
            onBack = onBack
        )
}
