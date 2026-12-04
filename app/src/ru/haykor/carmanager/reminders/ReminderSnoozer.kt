package ru.haykor.carmanager.reminders

import dev.zacsweers.metro.Inject
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.repository.ReminderRepository
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days

@Inject
class ReminderSnoozer(
    private val repo: ReminderRepository,
    private val notifier: ReminderNotifier,
    private val clock: Clock
) {

    suspend fun snooze(carId: CarId) {
        repo.snooze(carId, clock.now().toEpochMilliseconds() + 7.days.inWholeMilliseconds)
        notifier.cancel(carId)
    }
}
