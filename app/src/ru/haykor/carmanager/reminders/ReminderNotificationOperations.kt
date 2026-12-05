package ru.haykor.carmanager.reminders

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.sync.Mutex

@Inject
@SingleIn(AppScope::class)
class ReminderNotificationOperations {
    // Hold through the database operation and its corresponding Android notification changes.
    internal val mutex = Mutex()
}
