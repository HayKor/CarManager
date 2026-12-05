package ru.haykor.carmanager.feature.settings.component

import com.arkivanov.decompose.ComponentContext

interface SettingsComponent {
    fun accept(intent: SettingsIntent)

    fun interface Factory {
        fun create(
            ctx: ComponentContext,
            onOpenReminderRules: () -> Unit,
            onOpenCategories: () -> Unit
        ): SettingsComponent
    }
}
