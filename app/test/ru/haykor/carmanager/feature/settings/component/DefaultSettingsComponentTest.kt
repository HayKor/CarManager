package ru.haykor.carmanager.feature.settings.component

import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.Lifecycle
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.create
import com.arkivanov.essenty.lifecycle.destroy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.fixtures.FakeUserPreferencesRepository
import ru.haykor.carmanager.core.domain.model.Currency
import ru.haykor.carmanager.core.domain.model.DistanceUnit
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultSettingsComponentTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val lifecycle = LifecycleRegistry().apply { create() }
    private lateinit var preferencesRepository: FakeUserPreferencesRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        preferencesRepository = FakeUserPreferencesRepository()
    }

    @After
    fun tearDown() {
        if (lifecycle.state != Lifecycle.State.DESTROYED) {
            lifecycle.destroy()
        }
        Dispatchers.resetMain()
    }

    @Test
    fun `navigation intents invoke matching callbacks`() = runTest(dispatcher) {
        var reminderClicks = 0
        var categoryClicks = 0
        val component = createComponent(
            onOpenReminderRules = { reminderClicks++ },
            onOpenCategories = { categoryClicks++ }
        )

        component.accept(SettingsIntent.ReminderRulesClicked)
        component.accept(SettingsIntent.CategoriesClicked)

        assertEquals(1, reminderClicks)
        assertEquals(1, categoryClicks)
    }

    @Test
    fun `destroyed component ignores intents`() = runTest(dispatcher) {
        var reminderClicks = 0
        var categoryClicks = 0
        val destroyedLifecycle = LifecycleRegistry().apply {
            create()
            destroy()
        }
        val component = DefaultSettingsComponentFactory(preferencesRepository).create(
            ctx = DefaultComponentContext(destroyedLifecycle),
            onOpenReminderRules = { reminderClicks++ },
            onOpenCategories = { categoryClicks++ }
        )

        component.accept(SettingsIntent.ReminderRulesClicked)
        component.accept(SettingsIntent.CategoriesClicked)
        component.accept(SettingsIntent.CurrencyClicked)
        component.accept(SettingsIntent.CurrencySelected(Currency.USD))

        assertEquals(0, reminderClicks)
        assertEquals(0, categoryClicks)
        assertFalse(component.state.value.isCurrencyDialogVisible)
        assertTrue(preferencesRepository.savedCurrencies.isEmpty())
        component.accept(SettingsIntent.DistanceUnitSelected(DistanceUnit.MILES))
        assertTrue(preferencesRepository.savedDistanceUnits.isEmpty())
    }

    @Test
    fun `observes initial currency and reactive updates`() = runTest(dispatcher) {
        preferencesRepository = FakeUserPreferencesRepository(initialCurrency = Currency.EUR)
        val component = createComponent()

        assertEquals(Currency.EUR, component.state.value.currency)

        preferencesRepository.emit(Currency.UAH)
        assertEquals(Currency.UAH, component.state.value.currency)
    }

    @Test
    fun `currency click opens dialog and dismiss closes it`() = runTest(dispatcher) {
        val component = createComponent()

        component.accept(SettingsIntent.CurrencyClicked)
        assertTrue(component.state.value.isCurrencyDialogVisible)

        component.accept(SettingsIntent.CurrencyDialogDismissed)
        assertFalse(component.state.value.isCurrencyDialogVisible)
    }

    @Test
    fun `selecting new currency persists it and closes dialog`() = runTest(dispatcher) {
        val component = createComponent()
        component.accept(SettingsIntent.CurrencyClicked)

        component.accept(SettingsIntent.CurrencySelected(Currency.USD))
        runCurrent()

        assertFalse(component.state.value.isCurrencyDialogVisible)
        assertEquals(listOf(Currency.USD), preferencesRepository.savedCurrencies)
        assertEquals(Currency.USD, component.state.value.currency)
    }

    @Test
    fun `selecting active currency closes dialog without writing`() = runTest(dispatcher) {
        val component = createComponent()
        component.accept(SettingsIntent.CurrencyClicked)

        component.accept(SettingsIntent.CurrencySelected(Currency.RUB))
        runCurrent()

        assertFalse(component.state.value.isCurrencyDialogVisible)
        assertTrue(preferencesRepository.savedCurrencies.isEmpty())
    }

    @Test
    fun `write failure emits SaveFailed event`() = runTest(dispatcher) {
        preferencesRepository.writeError = DataError.Local.Unknown
        val component = createComponent()
        val events = mutableListOf<SettingsEvent>()
        backgroundScope.launch { component.events.toList(events) }

        component.accept(SettingsIntent.CurrencySelected(Currency.EUR))
        runCurrent()

        assertFalse(component.state.value.isCurrencyDialogVisible)
        assertEquals(Currency.RUB, component.state.value.currency)
        assertEquals(listOf<SettingsEvent>(SettingsEvent.SaveFailed(DataError.Local.Unknown)), events)
    }

    @Test
    fun `observes initial distance unit and reactive updates`() = runTest(dispatcher) {
        preferencesRepository = FakeUserPreferencesRepository(initialDistanceUnit = DistanceUnit.MILES)
        val component = createComponent()

        assertEquals(DistanceUnit.MILES, component.state.value.distanceUnit)

        preferencesRepository.emitDistanceUnit(DistanceUnit.KILOMETERS)
        assertEquals(DistanceUnit.KILOMETERS, component.state.value.distanceUnit)
    }

    @Test
    fun `selecting new distance unit persists it`() = runTest(dispatcher) {
        val component = createComponent()

        component.accept(SettingsIntent.DistanceUnitSelected(DistanceUnit.MILES))
        runCurrent()

        assertEquals(listOf(DistanceUnit.MILES), preferencesRepository.savedDistanceUnits)
        assertEquals(DistanceUnit.MILES, component.state.value.distanceUnit)
    }

    @Test
    fun `selecting active distance unit does not write`() = runTest(dispatcher) {
        val component = createComponent()

        component.accept(SettingsIntent.DistanceUnitSelected(DistanceUnit.KILOMETERS))
        runCurrent()

        assertTrue(preferencesRepository.savedDistanceUnits.isEmpty())
    }

    @Test
    fun `distance unit write failure emits SaveFailed event`() = runTest(dispatcher) {
        preferencesRepository.writeError = DataError.Local.Unknown
        val component = createComponent()
        val events = mutableListOf<SettingsEvent>()
        backgroundScope.launch { component.events.toList(events) }

        component.accept(SettingsIntent.DistanceUnitSelected(DistanceUnit.MILES))
        runCurrent()

        assertEquals(DistanceUnit.KILOMETERS, component.state.value.distanceUnit)
        assertEquals(listOf<SettingsEvent>(SettingsEvent.SaveFailed(DataError.Local.Unknown)), events)
    }

    private fun createComponent(
        onOpenReminderRules: () -> Unit = {},
        onOpenCategories: () -> Unit = {}
    ): SettingsComponent = DefaultSettingsComponentFactory(preferencesRepository).create(
        ctx = DefaultComponentContext(lifecycle),
        onOpenReminderRules = onOpenReminderRules,
        onOpenCategories = onOpenCategories
    )
}
