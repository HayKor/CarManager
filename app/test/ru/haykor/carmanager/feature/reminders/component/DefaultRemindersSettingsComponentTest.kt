package ru.haykor.carmanager.feature.reminders.component

import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.error.ReminderRuleError
import ru.haykor.carmanager.core.domain.fixtures.CategoryRuleCall
import ru.haykor.carmanager.core.domain.fixtures.FakeReminderRuleRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeReminderScheduler
import ru.haykor.carmanager.core.domain.fixtures.FakeServiceCategoryRepository
import ru.haykor.carmanager.core.domain.fixtures.aCategory
import ru.haykor.carmanager.core.domain.model.ReminderRule
import ru.haykor.carmanager.core.domain.usecase.SaveReminderRuleUseCase
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultRemindersSettingsComponentTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val categories = listOf(aCategory(name = "Oil"), aCategory(name = "Brakes"))
    private val categoryRepository = FakeServiceCategoryRepository(categories)
    private val ruleRepository = FakeReminderRuleRepository()
    private val scheduler = FakeReminderScheduler()
    private val saveRule = SaveReminderRuleUseCase(ruleRepository)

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
        assertFalse(component.state.value.isSaving)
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
        assertEquals(0, scheduler.syncCalls)
        assertEquals(0, scheduler.immediateChecks)
    }

    @Test
    fun `blank editor save surfaces the validation error and keeps the editor open`() = runTest(dispatcher) {
        val component = createComponent()
        runCurrent()

        component.accept(RemindersSettingsIntent.EditClicked(categories[0].id))
        component.accept(RemindersSettingsIntent.SaveClicked)
        runCurrent()

        val editor = component.state.value.editor
        assertNotNull(editor)
        assertEquals(ReminderRuleError.AtLeastOneIntervalRequired, editor.error)
        assertTrue(ruleRepository.categoryCalls.isEmpty())
    }

    @Test
    fun `editor save trims parses and enables the rule`() = runTest(dispatcher) {
        val component = createComponent()
        runCurrent()

        component.accept(RemindersSettingsIntent.EditClicked(categories[0].id))
        component.accept(RemindersSettingsIntent.IntervalKmChanged(" 12000 "))
        component.accept(RemindersSettingsIntent.IntervalMonthsChanged(" 8 "))
        component.accept(RemindersSettingsIntent.SaveClicked)
        runCurrent()

        assertEquals(
            listOf(CategoryRuleCall(categories[0].id, 12_000L, 8, enabled = true)),
            ruleRepository.categoryCalls
        )
        assertEquals(1, scheduler.syncCalls)
        assertEquals(1, scheduler.immediateChecks)
        assertEquals(null, component.state.value.editor)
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
        assertFalse(component.state.value.isSaving)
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
        assertFalse(component.state.value.isSaving)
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
    fun `notification permission result requests an immediate check`() {
        val component = createComponent()

        component.accept(RemindersSettingsIntent.NotificationPermissionResult)

        assertEquals(1, scheduler.immediateChecks)
    }

    private fun createComponent() = DefaultRemindersSettingsComponent(
        componentContext = DefaultComponentContext(LifecycleRegistry()),
        saveRule = saveRule,
        ruleRepository = ruleRepository,
        categoryRepository = categoryRepository,
        scheduler = scheduler
    )
}
