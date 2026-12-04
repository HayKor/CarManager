package ru.haykor.carmanager.core.domain.reminder

import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.model.Car
import ru.haykor.carmanager.core.domain.model.ReminderLevel
import ru.haykor.carmanager.core.domain.model.ReminderLog
import ru.haykor.carmanager.core.domain.model.ReminderNotification
import ru.haykor.carmanager.core.domain.model.ReminderNotificationItem
import ru.haykor.carmanager.core.domain.model.ReminderPlan
import ru.haykor.carmanager.core.domain.model.ReminderSnooze
import ru.haykor.carmanager.core.domain.model.ReminderStatus

object ReminderNotificationPlanner {

    fun plan(
        cars: List<Car>,
        statuses: List<ReminderStatus>,
        logs: List<ReminderLog>,
        snoozes: List<ReminderSnooze>,
        now: Long,
        notificationsEnabled: Boolean
    ): ReminderPlan {
        if (!notificationsEnabled) return emptyPlan()

        val statusesByCar = statuses.groupBy { it.anchor.carId }
        val logsByPair = logs.associateBy { it.carId to it.categoryId }
        val snoozeByCar = snoozes.associateBy { it.carId }
        val currentPairs = statuses.map { it.anchor.carId to it.category.id }.toSet()

        val notifications = mutableListOf<ReminderNotification>()
        val cancelCarIds = mutableListOf<CarId>()
        val logUpserts = mutableListOf<ReminderLog>()
        val snoozeClears = mutableListOf<CarId>()
        val logDeletes = logs
            .filter { (it.carId to it.categoryId) !in currentPairs }
            .map { it.carId to it.categoryId }

        cars.forEach { car ->
            val carStatuses = statusesByCar[car.id].orEmpty()
            val active = carStatuses.filter { it.level != ReminderLevel.OK }
            val snooze = snoozeByCar[car.id]

            when {
                snooze != null && snooze.until > now -> {
                    if (active.isEmpty()) {
                        cancelCarIds += car.id
                        snoozeClears += car.id
                    }
                }

                snooze != null -> {
                    snoozeClears += car.id
                    if (active.isEmpty()) {
                        cancelCarIds += car.id
                    } else {
                        notifications += car.summary(active)
                    }
                    logUpserts += carStatuses.map { it.toLog() }
                }

                else -> {
                    val notify = carStatuses.any { status ->
                        val previous = logsByPair[car.id to status.category.id]
                        val firstEvaluation = previous == null || previous.anchorRecordId != status.anchor.id
                        if (firstEvaluation) status.level != ReminderLevel.OK else status.level > previous.lastLevel
                    }
                    if (notify) {
                        notifications += car.summary(active)
                    }
                    if (active.isEmpty()) {
                        cancelCarIds += car.id
                    }
                    logUpserts += carStatuses.map { it.toLog() }
                }
            }
        }

        return ReminderPlan(
            notifications = notifications,
            cancelCarIds = cancelCarIds,
            logUpserts = logUpserts,
            logDeletes = logDeletes,
            snoozeClears = snoozeClears
        )
    }

    private fun emptyPlan() = ReminderPlan(
        notifications = emptyList(),
        cancelCarIds = emptyList(),
        logUpserts = emptyList(),
        logDeletes = emptyList(),
        snoozeClears = emptyList()
    )

    private fun Car.summary(active: List<ReminderStatus>) =
        ReminderNotification(car = this, items = sortReminderStatuses(active).map { it.toItem() })

    private fun ReminderStatus.toItem() = ReminderNotificationItem(
        categoryName = category.name,
        level = level,
        dueKm = dueKm,
        remainingKm = remainingKm,
        dueDate = dueDate,
        remainingDays = remainingDays,
        isMileageEstimated = isMileageEstimated
    )

    private fun ReminderStatus.toLog() = ReminderLog(
        carId = anchor.carId,
        categoryId = category.id,
        anchorRecordId = anchor.id,
        lastLevel = level
    )
}

internal fun sortReminderStatuses(statuses: List<ReminderStatus>): List<ReminderStatus> = statuses.sortedWith(
    compareByDescending<ReminderStatus> { it.level }
        .thenBy { it.remainingRank() }
        .thenBy { it.category.id.value }
)

internal fun ReminderStatus.remainingRank(): Long =
    listOfNotNull(remainingKm, remainingDays).minOrNull() ?: Long.MAX_VALUE
