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
import ru.haykor.carmanager.core.domain.fixtures.CarRuleCall
import ru.haykor.carmanager.core.domain.fixtures.ClearCarRuleCall
import ru.haykor.carmanager.core.domain.fixtures.FakeCarRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeReminderRuleRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeReminderScheduler
import ru.haykor.carmanager.core.domain.fixtures.FakeServiceCategoryRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeUserPreferencesRepository
import ru.haykor.carmanager.core.domain.fixtures.aCar
import ru.haykor.carmanager.core.domain.fixtures.aCategory
import ru.haykor.carmanager.core.domain.model.DistanceUnit
import ru.haykor.carmanager.core.domain.model.ReminderRule
import ru.haykor.carmanager.core.domain.usecase.ClearCarReminderRuleUseCase
import ru.haykor.carmanager.core.domain.usecase.SaveReminderRuleUseCase
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultCarRemindersComponentTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val car = aCar(brand = "Nissan", model = "Qashqai", year = 2010)
    private val carId = car.id
    private val categories = listOf(aCategory(name = "Oil"), aCategory(name = "Brakes"))
    private val carRepository = FakeCarRepository(listOf(car))
    private val categoryRepository = FakeServiceCategoryRepository(categories)
    private val ruleRepository = FakeReminderRuleRepository()
    private val scheduler = FakeReminderScheduler()
    private val preferencesRepository = FakeUserPreferencesRepository()
    private val saveRule = SaveReminderRuleUseCase(ruleRepository)
    private val clearCarRule = ClearCarReminderRuleUseCase(ruleRepository)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `observes car title categories and car rules`() = runTest(dispatcher) {
        val categoryRule = ReminderRule(categories[0].id, null, 5_000L, 6, enabled = true)
        val carRule = ReminderRule(categories[0].id, carId, 1_000L, 2, enabled = true)
        ruleRepository.emit(listOf(categoryRule, carRule))

        val component = createComponent()
        runCurrent()

        assertEquals("Nissan Qashqai, 2010", component.state.value.carTitle)
        assertEquals(
            listOf(
                CarRuleRow(categories[0], RuleMode.CUSTOM, carRule),
                CarRuleRow(categories[1], RuleMode.DEFAULT, null)
            ),
            component.state.value.rows
        )
    }

    @Test
    fun `saving custom saves an enabled car rule and schedules a sync`() = runTest(dispatcher) {
        ruleRepository.emit(listOf(ReminderRule(categories[0].id, null, 5_000L, 6, enabled = true)))
        val component = createComponent()
        runCurrent()

        component.accept(CarRemindersIntent.RowClicked(categories[0].id))
        component.accept(CarRemindersIntent.ModeChanged(RuleMode.CUSTOM))
        component.accept(CarRemindersIntent.SaveClicked)
        runCurrent()

        assertEquals(
            listOf(CarRuleCall(carId, categories[0].id, 5_000L, 6, enabled = true)),
            ruleRepository.carCalls
        )
        assertEquals(1, scheduler.syncCalls)
        assertEquals(1, scheduler.immediateChecks)
        assertNull(component.state.value.editor)
        assertFalse(component.state.value.isSaving)
    }

    @Test
    fun `saving off keeps the existing car intervals`() = runTest(dispatcher) {
        ruleRepository.emit(listOf(ReminderRule(categories[0].id, carId, 8_000L, 12, enabled = true)))
        val component = createComponent()
        runCurrent()

        component.accept(CarRemindersIntent.RowClicked(categories[0].id))
        component.accept(CarRemindersIntent.ModeChanged(RuleMode.OFF))
        component.accept(CarRemindersIntent.SaveClicked)
        runCurrent()

        assertEquals(
            listOf(CarRuleCall(carId, categories[0].id, 8_000L, 12, enabled = false)),
            ruleRepository.carCalls
        )
        assertEquals(1, scheduler.syncCalls)
        assertEquals(1, scheduler.immediateChecks)
    }

    @Test
    fun `saving default clears the car rule`() = runTest(dispatcher) {
        ruleRepository.emit(listOf(ReminderRule(categories[0].id, carId, 8_000L, 12, enabled = true)))
        val component = createComponent()
        runCurrent()

        component.accept(CarRemindersIntent.RowClicked(categories[0].id))
        component.accept(CarRemindersIntent.ModeChanged(RuleMode.DEFAULT))
        component.accept(CarRemindersIntent.SaveClicked)
        runCurrent()

        assertEquals(listOf(ClearCarRuleCall(carId, categories[0].id)), ruleRepository.clearCalls)
        assertTrue(ruleRepository.carCalls.isEmpty())
        assertEquals(1, scheduler.syncCalls)
        assertEquals(1, scheduler.immediateChecks)
    }

    @Test
    fun `blank custom save surfaces the validation error and keeps the editor open`() = runTest(dispatcher) {
        val component = createComponent()
        runCurrent()

        component.accept(CarRemindersIntent.RowClicked(categories[0].id))
        component.accept(CarRemindersIntent.ModeChanged(RuleMode.CUSTOM))
        component.accept(CarRemindersIntent.SaveClicked)
        runCurrent()

        val editor = component.state.value.editor
        assertNotNull(editor)
        assertEquals(ReminderRuleError.AtLeastOneIntervalRequired, editor.error)
        assertTrue(ruleRepository.carCalls.isEmpty())
        assertEquals(0, scheduler.syncCalls)
        assertFalse(component.state.value.isSaving)
    }

    @Test
    fun `non numeric custom interval surfaces InvalidInterval and does not save`() = runTest(dispatcher) {
        val component = createComponent()
        runCurrent()

        component.accept(CarRemindersIntent.RowClicked(categories[0].id))
        component.accept(CarRemindersIntent.ModeChanged(RuleMode.CUSTOM))
        component.accept(CarRemindersIntent.IntervalKmChanged("abc"))
        component.accept(CarRemindersIntent.SaveClicked)
        runCurrent()

        val editor = component.state.value.editor
        assertNotNull(editor)
        assertEquals(ReminderRuleError.InvalidInterval, editor.error)
        assertTrue(ruleRepository.carCalls.isEmpty())
        assertFalse(component.state.value.isSaving)
        assertEquals(0, scheduler.syncCalls)
    }

    @Test
    fun `scheduler failure still closes the editor after a successful save`() = runTest(dispatcher) {
        scheduler.syncError = IllegalStateException("sync failed")
        ruleRepository.emit(listOf(ReminderRule(categories[0].id, null, 5_000L, 6, enabled = true)))
        val component = createComponent()
        runCurrent()

        component.accept(CarRemindersIntent.RowClicked(categories[0].id))
        component.accept(CarRemindersIntent.ModeChanged(RuleMode.CUSTOM))
        component.accept(CarRemindersIntent.SaveClicked)
        runCurrent()

        assertEquals(
            listOf(CarRuleCall(carId, categories[0].id, 5_000L, 6, enabled = true)),
            ruleRepository.carCalls
        )
        assertNull(component.state.value.editor)
        assertFalse(component.state.value.isSaving)
        assertEquals(1, scheduler.immediateChecks)
    }

    @Test
    fun `a repository failure emits SaveFailed`() = runTest(dispatcher) {
        ruleRepository.writeError = DataError.Local.Unknown
        ruleRepository.emit(listOf(ReminderRule(categories[0].id, carId, 8_000L, 12, enabled = true)))
        val component = createComponent()
        runCurrent()

        val event = async { component.events.first() }
        component.accept(CarRemindersIntent.RowClicked(categories[0].id))
        component.accept(CarRemindersIntent.ModeChanged(RuleMode.OFF))
        component.accept(CarRemindersIntent.SaveClicked)
        runCurrent()

        assertEquals(
            CarRemindersEvent.SaveFailed(ReminderRuleError.Data(DataError.Local.Unknown)),
            event.await()
        )
        assertEquals(0, scheduler.syncCalls)
        assertEquals(0, scheduler.immediateChecks)
    }

    @Test
    fun `notification permission result requests an immediate check`() {
        val component = createComponent()

        component.accept(CarRemindersIntent.NotificationPermissionResult)

        assertEquals(1, scheduler.immediateChecks)
    }

    @Test
    fun `back intent calls onBack`() {
        var backs = 0
        val component = createComponent(onBack = { backs++ })

        component.accept(CarRemindersIntent.BackClicked)

        assertEquals(1, backs)
    }

    @Test
    fun `dismissing the editor closes it`() = runTest(dispatcher) {
        val component = createComponent()
        runCurrent()

        component.accept(CarRemindersIntent.RowClicked(categories[0].id))
        component.accept(CarRemindersIntent.EditorDismissed)

        assertNull(component.state.value.editor)
    }

    @Test
    fun `distance unit updates reactively from preferences`() = runTest(dispatcher) {
        val component = createComponent()
        assertEquals(DistanceUnit.KILOMETERS, component.state.value.distanceUnit)

        preferencesRepository.emitDistanceUnit(DistanceUnit.MILES)
        assertEquals(DistanceUnit.MILES, component.state.value.distanceUnit)
    }

    private fun createComponent(onBack: () -> Unit = {}): CarRemindersComponent = DefaultCarRemindersComponent(
        componentContext = DefaultComponentContext(LifecycleRegistry()),
        carId = carId,
        saveRule = saveRule,
        clearCarRule = clearCarRule,
        ruleRepository = ruleRepository,
        categoryRepository = categoryRepository,
        carRepository = carRepository,
        userPreferencesRepository = preferencesRepository,
        scheduler = scheduler,
        onBack = onBack
    )
}
