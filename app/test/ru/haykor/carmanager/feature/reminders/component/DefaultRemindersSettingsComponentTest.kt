package ru.haykor.carmanager.feature.reminders.component

import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.create
import com.arkivanov.essenty.lifecycle.destroy
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.error.ReminderRuleError
import ru.haykor.carmanager.core.domain.fixtures.CategoryRuleCall
import ru.haykor.carmanager.core.domain.fixtures.FakeReminderRuleRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeReminderScheduler
import ru.haykor.carmanager.core.domain.fixtures.FakeServiceCategoryRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeUserPreferencesRepository
import ru.haykor.carmanager.core.domain.fixtures.aCategory
import ru.haykor.carmanager.core.domain.model.DistanceUnit
import ru.haykor.carmanager.core.domain.model.ReminderRule
import ru.haykor.carmanager.core.domain.repository.ReminderRuleRepository
import ru.haykor.carmanager.core.domain.repository.ReminderScheduler
import ru.haykor.carmanager.core.domain.usecase.SaveReminderRuleUseCase
import ru.haykor.carmanager.core.result.EmptyResult
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultRemindersSettingsComponentTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val categories = listOf(aCategory(name = "Oil Change"), aCategory(name = "Repair"))
    private val categoryRepository = FakeServiceCategoryRepository(categories)
    private val ruleRepository = FakeReminderRuleRepository()
    private val scheduler = FakeReminderScheduler()
    private val preferencesRepository = FakeUserPreferencesRepository()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `observes category defaults only`() = runTest(dispatcher) {
        val carId = CarId.random()
        val categoryRule = ReminderRule(categories[0].id, null, 5_000L, 6, enabled = true)
        ruleRepository.emit(
            listOf(
                categoryRule,
                ReminderRule(categories[0].id, carId, 1_000L, 2, enabled = true)
            )
        )

        val component = createComponent()
        runCurrent()

        assertEquals(
            listOf(
                CategoryRuleRow(categories[0], categoryRule),
                CategoryRuleRow(categories[1], null)
            ),
            component.state.value.rows
        )
        assertFalse(component.state.value.isLoading)
    }

    @Test
    fun `saving a rule calls scheduler sync and immediate check`() = runTest(dispatcher) {
        ruleRepository.emit(listOf(ReminderRule(categories[0].id, null, 5_000L, 6, enabled = true)))
        val component = createComponent()
        runCurrent()

        component.accept(RemindersSettingsIntent.Toggled(categories[0].id, enabled = false))
        runCurrent()

        assertEquals(
            listOf(CategoryRuleCall(categories[0].id, 5_000L, 6, enabled = false)),
            ruleRepository.categoryCalls
        )
        assertEquals(1, scheduler.syncCalls)
        assertEquals(1, scheduler.immediateChecks)
        assertNull(component.state.value.rows.first().pendingSave)
    }

    @Test
    fun `a repository failure emits SaveFailed`() = runTest(dispatcher) {
        ruleRepository.writeError = DataError.Local.Unknown
        ruleRepository.emit(listOf(ReminderRule(categories[0].id, null, 5_000L, 6, enabled = true)))
        val component = createComponent()
        runCurrent()

        val event = async { component.events.first() }
        component.accept(RemindersSettingsIntent.Toggled(categories[0].id, enabled = false))
        runCurrent()

        assertEquals(
            RemindersSettingsEvent.SaveFailed(ReminderRuleError.Data(DataError.Local.Unknown)),
            event.await()
        )
        assertEquals(true, component.state.value.rows.first().rule?.enabled)
        assertEquals(0, scheduler.syncCalls)
        assertEquals(0, scheduler.immediateChecks)
    }

    @Test
    fun `blank editor save surfaces the validation error and keeps the editor open`() = runTest(dispatcher) {
        val component = createComponent()
        runCurrent()

        component.accept(RemindersSettingsIntent.Toggled(categories[0].id, enabled = true))
        component.accept(RemindersSettingsIntent.SaveClicked)
        runCurrent()

        val editor = component.state.value.editor
        assertNotNull(editor)
        assertEquals(ReminderRuleError.AtLeastOneIntervalRequired, editor.error)
        assertTrue(ruleRepository.categoryCalls.isEmpty())
    }

    @Test
    fun `editing Oil Change intervals preserves the disabled rule`() = runTest(dispatcher) {
        ruleRepository.emit(listOf(ReminderRule(categories[0].id, null, 10_000L, 6, enabled = false)))
        val component = createComponent()
        runCurrent()
        val event = async { component.events.first() }
        runCurrent()

        component.accept(RemindersSettingsIntent.EditClicked(categories[0].id))
        component.accept(RemindersSettingsIntent.IntervalKmChanged(" 12000 "))
        component.accept(RemindersSettingsIntent.IntervalMonthsChanged(" 8 "))
        component.accept(RemindersSettingsIntent.SaveClicked)
        runCurrent()

        assertEquals(
            listOf(CategoryRuleCall(categories[0].id, 12_000L, 8, enabled = false)),
            ruleRepository.categoryCalls
        )
        assertEquals(1, scheduler.syncCalls)
        assertEquals(1, scheduler.immediateChecks)
        assertEquals(null, component.state.value.editor)
        assertFalse(event.isCompleted)
        event.cancel()
    }

    @Test
    fun `cancelling enable without intervals leaves Repair off and emits no event`() = runTest(dispatcher) {
        val repair = ReminderRule(categories[1].id, null, null, null, enabled = false)
        ruleRepository.emit(listOf(repair))
        val component = createComponent()
        val event = async { component.events.first() }
        runCurrent()

        component.accept(RemindersSettingsIntent.Toggled(repair.categoryId, enabled = true))
        assertNotNull(component.state.value.editor)
        component.accept(RemindersSettingsIntent.EditorDismissed)
        runCurrent()

        assertEquals(null, component.state.value.editor)
        assertEquals(repair, component.state.value.rows[1].rule)
        assertTrue(ruleRepository.categoryCalls.isEmpty())
        assertFalse(event.isCompleted)
        event.cancel()
    }

    @Test
    fun `enable without intervals emits RuleEnabled only after Repair is persisted`() = runTest(dispatcher) {
        val repair = ReminderRule(categories[1].id, null, null, null, enabled = false)
        ruleRepository.emit(listOf(repair))
        val allowWrite = CompletableDeferred<Unit>()
        val repository = object : ReminderRuleRepository by ruleRepository {
            override suspend fun setCategoryRule(
                categoryId: ServiceCategoryId,
                intervalKm: Long?,
                intervalMonths: Int?,
                enabled: Boolean
            ) = allowWrite.await().let {
                ruleRepository.setCategoryRule(categoryId, intervalKm, intervalMonths, enabled)
            }
        }
        val component = createComponent(repository)
        val event = async { component.events.first() }
        runCurrent()

        component.accept(RemindersSettingsIntent.Toggled(repair.categoryId, enabled = true))
        component.accept(RemindersSettingsIntent.IntervalKmChanged("5000"))
        component.accept(RemindersSettingsIntent.SaveClicked)
        runCurrent()
        try {
            assertTrue(ruleRepository.categoryCalls.isEmpty())
            assertFalse(event.isCompleted)
        } finally {
            allowWrite.complete(Unit)
            runCurrent()
        }

        assertEquals(listOf(CategoryRuleCall(repair.categoryId, 5_000L, null, true)), ruleRepository.categoryCalls)
        assertEquals(RemindersSettingsEvent.RuleEnabled, event.await())
        assertNull(component.state.value.editor)
    }

    @Test
    fun `saved switch value survives stale Room emissions and leaves its neighbour alone`() = runTest(dispatcher) {
        val oil = ReminderRule(categories[0].id, null, 10_000L, 6, enabled = true)
        val repair = ReminderRule(categories[1].id, null, 5_000L, 3, enabled = false)
        val observed = MutableStateFlow(listOf(oil, repair))
        val repository = object : ReminderRuleRepository by ruleRepository {
            override fun observeRules() = observed
        }
        val component = createComponent(repository)
        runCurrent()

        component.accept(RemindersSettingsIntent.Toggled(oil.categoryId, enabled = false))
        runCurrent()
        assertEquals(false, component.state.value.rows[0].rule?.enabled)
        assertEquals(repair, component.state.value.rows[1].rule)

        val refreshedRepair = repair.copy(intervalMonths = 4)
        observed.value = listOf(oil, refreshedRepair)
        runCurrent()
        assertEquals(false, component.state.value.rows[0].rule?.enabled)
        assertEquals(refreshedRepair, component.state.value.rows[1].rule)

        observed.value = listOf(oil.copy(enabled = false), refreshedRepair)
        runCurrent()
        assertEquals(false, component.state.value.rows[0].rule?.enabled)
        assertEquals(listOf(CategoryRuleCall(oil.categoryId, 10_000L, 6, false)), ruleRepository.categoryCalls)
        assertNull(component.state.value.rows[0].pendingSave)
    }

    @Test
    fun `the editor closes before scheduling while overlapping writes stay ordered`() = runTest(dispatcher) {
        val oil = ReminderRule(categories[0].id, null, 10_000L, 6, enabled = false)
        val repair = ReminderRule(categories[1].id, null, 5_000L, 3, enabled = false)
        ruleRepository.emit(listOf(oil, repair))
        val allowSync = CompletableDeferred<Unit>()
        val scheduledAfter = mutableListOf<ServiceCategoryId>()
        val slowScheduler = object : ReminderScheduler by scheduler {
            override suspend fun sync() {
                scheduledAfter.add(ruleRepository.categoryCalls.last().categoryId)
                allowSync.await()
            }
        }
        val component = createComponent(reminderScheduler = slowScheduler)
        runCurrent()

        try {
            component.accept(RemindersSettingsIntent.EditClicked(oil.categoryId))
            component.accept(RemindersSettingsIntent.IntervalKmChanged("12000"))
            component.accept(RemindersSettingsIntent.SaveClicked)
            runCurrent()

            assertNull(component.state.value.editor)
            assertEquals(listOf(oil.categoryId), scheduledAfter)
            assertEquals(repair, component.state.value.rows[1].rule)
            assertNull(component.state.value.rows[1].pendingSave)

            component.accept(RemindersSettingsIntent.Toggled(repair.categoryId, enabled = true))
            component.accept(RemindersSettingsIntent.Toggled(repair.categoryId, enabled = false))
            runCurrent()
            assertEquals(true, component.state.value.rows[1].rule?.enabled)
            assertEquals(listOf(oil.categoryId), ruleRepository.categoryCalls.map { it.categoryId })
        } finally {
            allowSync.complete(Unit)
            runCurrent()
        }

        assertEquals(listOf(oil.categoryId, repair.categoryId), scheduledAfter)
        assertEquals(
            listOf(
                CategoryRuleCall(oil.categoryId, 12_000L, 6, false),
                CategoryRuleCall(repair.categoryId, 5_000L, 3, true)
            ),
            ruleRepository.categoryCalls
        )
    }

    @Test
    fun `leaving and reopening preserves accepted writes without requesting permission twice`() = runTest(dispatcher) {
        val oil = ReminderRule(categories[0].id, null, 10_000L, 6, enabled = false)
        val repair = ReminderRule(categories[1].id, null, 5_000L, 3, enabled = false)
        ruleRepository.emit(listOf(oil, repair))
        val allowWrite = CompletableDeferred<Unit>()
        val operations = mutableListOf<String>()
        val repository = object : ReminderRuleRepository by ruleRepository {
            override suspend fun setCategoryRule(
                categoryId: ServiceCategoryId,
                intervalKm: Long?,
                intervalMonths: Int?,
                enabled: Boolean
            ): EmptyResult<DataError> {
                operations.add("write:${categories.first { it.id == categoryId }.name}")
                allowWrite.await()
                return ruleRepository.setCategoryRule(categoryId, intervalKm, intervalMonths, enabled)
            }
        }
        val recordingScheduler = object : ReminderScheduler {
            override suspend fun sync() {
                operations.add("sync")
            }

            override fun requestImmediateCheck() {
                operations.add("check")
            }
        }
        val factory = DefaultRemindersSettingsComponentFactory(
            SaveReminderRuleUseCase(repository),
            repository,
            categoryRepository,
            preferencesRepository,
            recordingScheduler
        )
        val lifecycle = LifecycleRegistry().apply { create() }
        val component = factory.create(DefaultComponentContext(lifecycle), onBack = lifecycle::destroy)
        val departedEvents = mutableListOf<RemindersSettingsEvent>()
        backgroundScope.launch(dispatcher) { component.events.collect { departedEvents.add(it) } }
        runCurrent()

        component.accept(RemindersSettingsIntent.Toggled(oil.categoryId, enabled = true))
        component.accept(RemindersSettingsIntent.Toggled(repair.categoryId, enabled = true))
        runCurrent()
        val stateBeforeBack = component.state.value
        component.accept(RemindersSettingsIntent.BackClicked)

        val reopenedLifecycle = LifecycleRegistry().apply { create() }
        val reopened = factory.create(DefaultComponentContext(reopenedLifecycle), onBack = reopenedLifecycle::destroy)
        val reopenedEvents = mutableListOf<RemindersSettingsEvent>()
        backgroundScope.launch(dispatcher) { reopened.events.collect { reopenedEvents.add(it) } }
        runCurrent()

        try {
            reopened.accept(RemindersSettingsIntent.Toggled(oil.categoryId, enabled = true))
            runCurrent()
            assertEquals(listOf("write:Oil Change"), operations)
        } finally {
            allowWrite.complete(Unit)
            runCurrent()
            reopenedLifecycle.destroy()
        }

        assertEquals(
            listOf(
                "write:Oil Change", "sync", "check",
                "write:Repair", "sync", "check",
                "write:Oil Change", "sync", "check"
            ),
            operations
        )
        assertEquals(
            listOf(oil.categoryId, repair.categoryId, oil.categoryId),
            ruleRepository.categoryCalls.map { it.categoryId }
        )
        assertEquals(
            setOf(oil.copy(enabled = true), repair.copy(enabled = true)),
            ruleRepository.observeRules().first().toSet()
        )
        assertEquals(stateBeforeBack, component.state.value)
        assertTrue(departedEvents.isEmpty())
        assertTrue(reopenedEvents.isEmpty())
    }

    @Test
    fun `non numeric interval surfaces InvalidInterval and does not save`() = runTest(dispatcher) {
        val component = createComponent()
        runCurrent()

        component.accept(RemindersSettingsIntent.EditClicked(categories[0].id))
        component.accept(RemindersSettingsIntent.IntervalKmChanged("abc"))
        component.accept(RemindersSettingsIntent.SaveClicked)
        runCurrent()

        val editor = component.state.value.editor
        assertNotNull(editor)
        assertEquals(ReminderRuleError.InvalidInterval, editor.error)
        assertTrue(ruleRepository.categoryCalls.isEmpty())
        assertFalse(editor.isSaving)
        assertEquals(0, scheduler.syncCalls)
    }

    @Test
    fun `scheduler failure does not block save completion`() = runTest(dispatcher) {
        scheduler.syncError = IllegalStateException("sync failed")
        scheduler.immediateCheckError = IllegalStateException("check failed")
        ruleRepository.emit(listOf(ReminderRule(categories[0].id, null, 5_000L, 6, enabled = true)))
        val component = createComponent()
        runCurrent()

        component.accept(RemindersSettingsIntent.Toggled(categories[0].id, enabled = false))
        runCurrent()

        assertEquals(
            listOf(CategoryRuleCall(categories[0].id, 5_000L, 6, enabled = false)),
            ruleRepository.categoryCalls
        )
        assertEquals(1, scheduler.syncCalls)
        assertEquals(1, scheduler.immediateChecks)
        assertNull(component.state.value.rows.first().pendingSave)
    }

    @Test
    fun `toggle on with intervals enables the rule`() = runTest(dispatcher) {
        ruleRepository.emit(listOf(ReminderRule(categories[0].id, null, 5_000L, 6, enabled = false)))
        val component = createComponent()
        runCurrent()

        component.accept(RemindersSettingsIntent.Toggled(categories[0].id, enabled = true))
        runCurrent()

        assertEquals(
            listOf(CategoryRuleCall(categories[0].id, 5_000L, 6, enabled = true)),
            ruleRepository.categoryCalls
        )
        assertEquals(1, scheduler.syncCalls)
        assertEquals(1, scheduler.immediateChecks)
    }

    @Test
    fun `failed permission lookup does not prevent enabling or trigger a permission event`() = runTest(dispatcher) {
        val oil = ReminderRule(categories[0].id, null, 5_000L, 6, enabled = false)
        ruleRepository.emit(listOf(oil))
        var subscriptions = 0
        val repository = object : ReminderRuleRepository by ruleRepository {
            override fun observeRules() = ruleRepository.observeRules().onStart {
                if (++subscriptions == 2) error("Rule lookup failed")
            }
        }
        val component = createComponent(repository)
        val events = mutableListOf<RemindersSettingsEvent>()
        backgroundScope.launch(dispatcher) { component.events.collect { events.add(it) } }
        runCurrent()

        component.accept(RemindersSettingsIntent.Toggled(oil.categoryId, enabled = true))
        runCurrent()

        assertEquals(listOf(oil.copy(enabled = true)), ruleRepository.observeRules().first())
        assertNull(component.state.value.rows.first().pendingSave)
        assertEquals(1, scheduler.syncCalls)
        assertEquals(1, scheduler.immediateChecks)
        assertTrue(events.isEmpty())
    }

    @Test
    fun `notification permission result requests an immediate check`() {
        val component = createComponent()

        component.accept(RemindersSettingsIntent.NotificationPermissionResult)

        assertEquals(1, scheduler.immediateChecks)
    }

    @Test
    fun `distance unit updates reactively from preferences`() = runTest(dispatcher) {
        val component = createComponent()
        assertEquals(DistanceUnit.KILOMETERS, component.state.value.distanceUnit)

        preferencesRepository.emitDistanceUnit(DistanceUnit.MILES)
        assertEquals(DistanceUnit.MILES, component.state.value.distanceUnit)
    }

    private fun createComponent(
        repository: ReminderRuleRepository = ruleRepository,
        reminderScheduler: ReminderScheduler = scheduler
    ) = DefaultRemindersSettingsComponentFactory(
        saveRule = SaveReminderRuleUseCase(repository),
        ruleRepository = repository,
        categoryRepository = categoryRepository,
        userPreferencesRepository = preferencesRepository,
        scheduler = reminderScheduler
    ).create(DefaultComponentContext(LifecycleRegistry()), onBack = {})
}
