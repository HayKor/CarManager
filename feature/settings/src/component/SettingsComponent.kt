package ru.haykor.carmanager.feature.settings.component

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import kotlinx.coroutines.flow.Flow

interface SettingsComponent {
    val state: Value<SettingsState>
    val events: Flow<SettingsEvent>

    fun accept(intent: SettingsIntent)

    fun interface Factory {
        fun create(
            ctx: ComponentContext,
            onOpenReminderRules: () -> Unit,
            onOpenCategories: () -> Unit
        ): SettingsComponent
    }
}
