package ru.haykor.carmanager.reminders

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.repository.CarReminderSnoozer
import ru.haykor.carmanager.core.domain.repository.ReminderRepository
import ru.haykor.carmanager.core.result.DataResult
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days

@Inject
@ContributesBinding(AppScope::class)
class ReminderSnoozer(
    private val repo: ReminderRepository,
    private val notifier: ReminderNotifier,
    private val clock: Clock,
    private val operations: ReminderNotificationOperations
) : CarReminderSnoozer {

    override suspend fun snooze(carId: CarId): DataResult<Long, DataError> = operations.mutex.withLock {
        // A screen can close after Room commits; the saved snooze must still cancel its notification.
        withContext(NonCancellable) {
            val until = (clock.now() + 7.days).toEpochMilliseconds()
            when (val result = repo.snooze(carId, until)) {
                is DataResult.Success -> {
                    notifier.cancel(carId)
                    DataResult.Success(until)
                }

                is DataResult.Failure -> result
            }
        }
    }
}
