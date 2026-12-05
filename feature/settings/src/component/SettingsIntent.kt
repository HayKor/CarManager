package ru.haykor.carmanager.feature.settings.component

sealed interface SettingsIntent {
    data object ReminderRulesClicked : SettingsIntent
    data object CategoriesClicked : SettingsIntent
}
