package ru.haykor.carmanager.core.domain.usecase

import dev.zacsweers.metro.Inject
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.model.ReminderNotification
import ru.haykor.carmanager.core.domain.reminder.ReminderNotificationPlanner
import ru.haykor.carmanager.core.domain.repository.ReminderRepository
import ru.haykor.carmanager.core.result.DataResult
import kotlin.time.Clock

data class ReminderCheckResult(val notifications: List<ReminderNotification>, val cancelCarIds: List<CarId>)

@Inject
class CheckRemindersUseCase(private val repo: ReminderRepository, private val clock: Clock) {

    suspend operator fun invoke(notificationsEnabled: Boolean): DataResult<ReminderCheckResult, DataError> {
        val snapshot = when (val result = repo.loadSnapshot()) {
            is DataResult.Success -> result.data
            is DataResult.Failure -> return result
        }

        val now = clock.now()
        val zone = TimeZone.currentSystemDefault()
        val today = now.toLocalDateTime(zone).date
        val statuses = snapshot.cars.flatMap { car ->
            buildReminderStatuses(
                car = car,
                records = snapshot.records.filter { it.carId == car.id },
                categories = snapshot.categories,
                rules = snapshot.rules,
                today = today,
                zone = zone
            )
        }
        val plan = ReminderNotificationPlanner.plan(
            cars = snapshot.cars,
            statuses = statuses,
            logs = snapshot.logs,
            snoozes = snapshot.snoozes,
            now = now.toEpochMilliseconds(),
            notificationsEnabled = notificationsEnabled
        )

        if (notificationsEnabled) {
            when (val applied = repo.apply(plan)) {
                is DataResult.Success -> Unit
                is DataResult.Failure -> return applied
            }
        }

        return DataResult.Success(ReminderCheckResult(plan.notifications, plan.cancelCarIds))
    }
}
