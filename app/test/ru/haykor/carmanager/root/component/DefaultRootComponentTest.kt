package ru.haykor.carmanager.root.component

import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.decompose.router.pages.ChildPages
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import ru.haykor.carmanager.core.domain.fixtures.FakeUserPreferencesRepository
import ru.haykor.carmanager.core.domain.model.Currency
import ru.haykor.carmanager.core.domain.model.DistanceUnit
import ru.haykor.carmanager.core.domain.model.FormatSettings
import ru.haykor.carmanager.feature.bundleEditor.component.BundleEditorComponent
import ru.haykor.carmanager.feature.car.component.CarComponent
import ru.haykor.carmanager.feature.carEditor.component.CarEditorComponent
import ru.haykor.carmanager.feature.categories.component.CategoriesComponent
import ru.haykor.carmanager.feature.garage.component.GarageComponent
import ru.haykor.carmanager.feature.main.component.MainComponent
import ru.haykor.carmanager.feature.main.component.MainTab
import ru.haykor.carmanager.feature.reminders.component.CarRemindersComponent
import ru.haykor.carmanager.feature.reminders.component.RemindersSettingsComponent
import ru.haykor.carmanager.feature.search.component.SearchComponent
import ru.haykor.carmanager.feature.serviceEditor.component.ServiceEditorComponent
import ru.haykor.carmanager.feature.settings.component.SettingsComponent
import ru.haykor.carmanager.photoviewer.component.PhotoViewerComponent
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultRootComponentTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val lifecycle = LifecycleRegistry().apply { resume() }

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        if (lifecycle.state != com.arkivanov.essenty.lifecycle.Lifecycle.State.DESTROYED) {
            lifecycle.destroy()
        }
        Dispatchers.resetMain()
    }

    @Test
    fun `formatSettings reflects initial preferences`() = runTest(dispatcher) {
        val repository = FakeUserPreferencesRepository(
            initialCurrency = Currency.EUR,
            initialDistanceUnit = DistanceUnit.MILES
        )
        val component = createComponent(repository)

        assertEquals(FormatSettings(DistanceUnit.MILES, Currency.EUR), component.formatSettings.value)
    }

    @Test
    fun `formatSettings updates reactively from preferences`() = runTest(dispatcher) {
        val repository = FakeUserPreferencesRepository()
        val component = createComponent(repository)

        assertEquals(FormatSettings(DistanceUnit.KILOMETERS, Currency.RUB), component.formatSettings.value)

        repository.emit(Currency.USD)
        assertEquals(FormatSettings(DistanceUnit.KILOMETERS, Currency.USD), component.formatSettings.value)

        repository.emitDistanceUnit(DistanceUnit.MILES)
        assertEquals(FormatSettings(DistanceUnit.MILES, Currency.USD), component.formatSettings.value)
    }

    @Test
    fun `stops observing preferences after destroy`() = runTest(dispatcher) {
        val repository = FakeUserPreferencesRepository()
        val component = createComponent(repository)

        lifecycle.destroy()
        repository.emit(Currency.UAH)
        repository.emitDistanceUnit(DistanceUnit.MILES)

        assertEquals(FormatSettings(DistanceUnit.KILOMETERS, Currency.RUB), component.formatSettings.value)
    }

    private fun createComponent(repository: FakeUserPreferencesRepository): RootComponent = DefaultRootComponent(
        componentContext = DefaultComponentContext(lifecycle),
        mainFactory = MainComponent.Factory { _, _, _, _ ->
            object : MainComponent {
                override val pages = MutableValue(ChildPages<Unit, MainComponent.Child>(emptyList(), 0))
                override fun onTabSelected(tab: MainTab) = Unit
                override fun onPageSelected(index: Int) = Unit
            }
        },
        garageFactory = GarageComponent.Factory { _, _, _ -> error("Unused in test") },
        searchFactory = SearchComponent.Factory { _, _, _, _ -> error("Unused in test") },
        settingsFactory = SettingsComponent.Factory { _, _, _ -> error("Unused in test") },
        remindersSettingsFactory = RemindersSettingsComponent.Factory { _, _ -> error("Unused in test") },
        categoriesFactory = CategoriesComponent.Factory { _, _ -> error("Unused in test") },
        carRemindersFactory = CarRemindersComponent.Factory { _, _, _ -> error("Unused in test") },
        carFactory = CarComponent.Factory { _, _, _, _, _, _, _, _, _ -> error("Unused in test") },
        carEditorFactory = CarEditorComponent.Factory { _, _, _ -> error("Unused in test") },
        serviceEditorFactory = ServiceEditorComponent.Factory { _, _, _, _, _ -> error("Unused in test") },
        bundleEditorFactory = BundleEditorComponent.Factory { _, _, _, _, _ -> error("Unused in test") },
        photoViewerFactory = PhotoViewerComponent.Factory { _, _, _, _ -> error("Unused in test") },
        onOpenPdf = { false },
        userPreferencesRepository = repository
    )
}
