package ru.haykor.carmanager.reminders

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.sync.withLock
import ru.haykor.carmanager.core.domain.usecase.CheckRemindersUseCase
import ru.haykor.carmanager.core.result.DataResult

@Inject
class ReminderRunner(
    private val checkReminders: CheckRemindersUseCase,
    private val notifier: ReminderNotifier,
    private val operations: ReminderNotificationOperations
) {

    suspend fun run(): Boolean = operations.mutex.withLock {
        notifier.ensureChannel()
        val enabled = notifier.areNotificationsEnabled()
        val data = when (val result = checkReminders(notificationsEnabled = enabled)) {
            is DataResult.Success -> result.data
            is DataResult.Failure -> return@withLock false
        }
        if (enabled) {
            data.notifications.forEach { notifier.post(it) }
            data.cancelCarIds.forEach(notifier::cancel)
        }
        true
    }
}
