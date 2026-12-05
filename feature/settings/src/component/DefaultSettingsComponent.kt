package ru.haykor.carmanager.feature.settings.component

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.essenty.lifecycle.Lifecycle
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject

class DefaultSettingsComponent(
    componentContext: ComponentContext,
    private val onOpenReminderRules: () -> Unit,
    private val onOpenCategories: () -> Unit
) : SettingsComponent,
    ComponentContext by componentContext {

    override fun accept(intent: SettingsIntent) {
        if (lifecycle.state == Lifecycle.State.DESTROYED) return

        when (intent) {
            SettingsIntent.ReminderRulesClicked -> onOpenReminderRules()
            SettingsIntent.CategoriesClicked -> onOpenCategories()
        }
    }
}

@Inject
@ContributesBinding(AppScope::class)
class DefaultSettingsComponentFactory : SettingsComponent.Factory {
    override fun create(
        ctx: ComponentContext,
        onOpenReminderRules: () -> Unit,
        onOpenCategories: () -> Unit
    ): SettingsComponent = DefaultSettingsComponent(
        componentContext = ctx,
        onOpenReminderRules = onOpenReminderRules,
        onOpenCategories = onOpenCategories
    )
}
