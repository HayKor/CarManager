package ru.haykor.carmanager.core.domain.model

import kotlinx.datetime.LocalDate
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceCategoryId

data class ReminderRule(
    val categoryId: ServiceCategoryId,
    val carId: CarId?,
    val intervalKm: Long?,
    val intervalMonths: Int?,
    val enabled: Boolean
)

enum class ReminderLevel { OK, SOON, OVERDUE }

data class MileagePoint(val date: LocalDate, val mileage: Long)
