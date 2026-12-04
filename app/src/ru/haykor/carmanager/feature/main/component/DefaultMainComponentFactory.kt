package ru.haykor.carmanager.feature.main.component

import com.arkivanov.decompose.ComponentContext
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import ru.haykor.carmanager.feature.garage.component.GarageComponent
import ru.haykor.carmanager.feature.reminders.component.RemindersSettingsComponent
import ru.haykor.carmanager.feature.search.component.SearchComponent

@ContributesBinding(AppScope::class)
@Inject
class DefaultMainComponentFactory : MainComponent.Factory {
    override fun create(
        ctx: ComponentContext,
        garage: (ComponentContext) -> GarageComponent,
        search: (ComponentContext) -> SearchComponent,
        settings: (ComponentContext) -> RemindersSettingsComponent
    ): MainComponent = DefaultMainComponent(
        componentContext = ctx,
        garage = garage,
        search = search,
        settings = settings
    )
}
