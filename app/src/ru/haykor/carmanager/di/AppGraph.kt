package ru.haykor.carmanager.di

import ru.haykor.carmanager.core.common.StartupTask
import ru.haykor.carmanager.core.domain.repository.CarReminderSnoozer
import ru.haykor.carmanager.reminders.ReminderRunner
import ru.haykor.carmanager.root.component.RootComponent

interface AppGraph {
    val rootComponentFactory: RootComponent.Factory
    val startupTasks: Set<StartupTask>
    val reminderRunner: ReminderRunner
    val reminderSnoozer: CarReminderSnoozer
}
