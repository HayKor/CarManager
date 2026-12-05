package ru.haykor.carmanager.core.domain.model

import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.ServiceRecordId

data class ReminderLog(
    val carId: CarId,
    val categoryId: ServiceCategoryId,
    val anchorRecordId: ServiceRecordId,
    val lastLevel: ReminderLevel
)

data class ReminderSnooze(val carId: CarId, val until: Long)

data class ReminderNotificationItem(
    val categoryName: String,
    val level: ReminderLevel,
    val dueKm: Long?,
    val remainingKm: Long?,
    val dueDate: Long?,
    val remainingDays: Long?,
    val isMileageEstimated: Boolean
)

data class ReminderNotification(val car: Car, val items: List<ReminderNotificationItem>)

data class ReminderPlan(
    val notifications: List<ReminderNotification>,
    val cancelCarIds: List<CarId>,
    val logUpserts: List<ReminderLog>,
    val logDeletes: List<Pair<CarId, ServiceCategoryId>>,
    val snoozeClears: List<CarId>
)

data class ReminderSnapshot(
    val cars: List<Car>,
    val records: List<ServiceRecord>,
    val categories: List<ServiceCategory>,
    val rules: List<ReminderRule>,
    val logs: List<ReminderLog>,
    val snoozes: List<ReminderSnooze>
)
