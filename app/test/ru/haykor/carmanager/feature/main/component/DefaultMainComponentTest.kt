package ru.haykor.carmanager.feature.main.component

import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.Test
import ru.haykor.carmanager.core.domain.fixtures.FakeCarRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeReminderRuleRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeServiceCategoryRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeServiceRecordRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeUserPreferencesRepository
import ru.haykor.carmanager.core.domain.fixtures.aCategory
import ru.haykor.carmanager.core.domain.fixtures.clock
import ru.haykor.carmanager.core.domain.usecase.ObserveGarageReminderLevelsUseCase
import ru.haykor.carmanager.core.domain.usecase.SearchCarsUseCase
import ru.haykor.carmanager.feature.garage.component.DefaultGarageComponent
import ru.haykor.carmanager.feature.garage.component.GarageIntent
import ru.haykor.carmanager.feature.search.component.SearchComponent
import ru.haykor.carmanager.feature.search.component.SearchIntent
import ru.haykor.carmanager.feature.search.component.SearchState
import ru.haykor.carmanager.feature.settings.component.SettingsComponent
import ru.haykor.carmanager.feature.settings.component.SettingsEvent
import ru.haykor.carmanager.feature.settings.component.SettingsIntent
import ru.haykor.carmanager.feature.settings.component.SettingsState
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultMainComponentTest {

    @Test
    fun `returning from Settings retains the Garage instance and its query`() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val lifecycle = LifecycleRegistry().apply { resume() }
        try {
            var garageCreations = 0
            val repository = FakeCarRepository(emptyList())
            val main = DefaultMainComponent(
                componentContext = DefaultComponentContext(lifecycle),
                garage = { ctx ->
                    garageCreations++
                    DefaultGarageComponent(
                        componentContext = ctx,
                        observeReminderLevels = ObserveGarageReminderLevelsUseCase(
                            repository,
                            FakeServiceRecordRepository(emptyList(), aCategory()),
                            FakeServiceCategoryRepository(emptyList()),
                            FakeReminderRuleRepository(),
                            clock
                        ),
                        searchCars = SearchCarsUseCase(repository),
                        userPreferencesRepository = FakeUserPreferencesRepository(),
                        onOpenCar = {},
                        onAddCar = {}
                    )
                },
                search = {
                    object : SearchComponent {
                        override val state = MutableValue(SearchState())
                        override val events = emptyFlow<Nothing>()
                        override fun accept(intent: SearchIntent) = Unit
                    }
                },
                settings = {
                    object : SettingsComponent {
                        override val state = MutableValue(SettingsState())
                        override val events = emptyFlow<SettingsEvent>()
                        override fun accept(intent: SettingsIntent) = Unit
                    }
                }
            )
            val garage = assertIs<MainComponent.Child.Garage>(main.pages.value.items.first().instance).component
            garage.accept(GarageIntent.QueryChanged("Nissan"))

            main.onTabSelected(MainTab.Settings)
            assertEquals(MainTab.Settings.ordinal, main.pages.value.selectedIndex)
            main.onTabSelected(MainTab.Garage)

            val returned = assertIs<MainComponent.Child.Garage>(main.pages.value.items.first().instance).component
            assertSame(garage, returned)
            assertEquals("Nissan", returned.state.value.query)
            assertEquals(1, garageCreations)
        } finally {
            lifecycle.destroy()
            Dispatchers.resetMain()
        }
    }
}
