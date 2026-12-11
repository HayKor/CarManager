package ru.haykor.carmanager.core.domain.reminder

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.model.Car
import ru.haykor.carmanager.core.domain.model.MileagePoint
import ru.haykor.carmanager.core.domain.model.ReminderLevel
import ru.haykor.carmanager.core.domain.model.ReminderRule
import ru.haykor.carmanager.core.domain.model.ReminderStatus
import ru.haykor.carmanager.core.domain.model.ServiceCategory
import ru.haykor.carmanager.core.domain.model.ServiceRecord
import kotlin.math.roundToLong
import kotlin.time.Instant

data class NextDuePrefill(val kmText: String, val date: Long?)

val ReminderRule.isActive: Boolean
    get() = enabled && (intervalKm != null || intervalMonths != null)

object ReminderCalculator {

    fun resolveRule(categoryId: ServiceCategoryId, carId: CarId, rules: List<ReminderRule>): ReminderRule? =
        rules.firstOrNull { it.categoryId == categoryId && it.carId == carId }
            ?: rules.firstOrNull { it.categoryId == categoryId && it.carId == null }

    fun resolveActiveRule(categoryId: ServiceCategoryId, carId: CarId, rules: List<ReminderRule>): ReminderRule? =
        resolveRule(categoryId, carId, rules)?.takeIf { it.isActive }

    fun prefillNextDue(
        rule: ReminderRule?,
        atMileage: String,
        recordDateMillis: Long,
        zone: TimeZone = TimeZone.currentSystemDefault()
    ): NextDuePrefill {
        val prefillKm = rule?.intervalKm?.let { interval ->
            atMileage.toLongOrNull()?.let { (it + interval).toString() }
        }.orEmpty()
        val prefillDate = rule?.intervalMonths?.let { months ->
            recordDateMillis.toLocalDate(zone)
                .plus(months, DateTimeUnit.MONTH)
                .atStartOfDayIn(zone)
                .toEpochMilliseconds()
        }
        return NextDuePrefill(kmText = prefillKm, date = prefillDate)
    }

    fun estimateRate(points: List<MileagePoint>, today: LocalDate): Double? {
        val windowStart = today.minus(12, DateTimeUnit.MONTH)
        val byDate = points
            .filter { it.date in windowStart..today }
            .groupBy { it.date }
            .mapValues { (_, sameDayPoints) -> sameDayPoints.maxOf { it.mileage } }
        if (byDate.size < 2) return null

        val oldest = byDate.minBy { it.key }
        val newest = byDate.maxBy { it.key }
        val days = oldest.key.daysUntil(newest.key)
        if (days < 30) return null

        val rate = (newest.value.toDouble() - oldest.value.toDouble()) / days
        return rate.takeIf { it > 0 }
    }

    fun anchorOf(records: List<ServiceRecord>, categoryId: ServiceCategoryId): ServiceRecord? = records
        .filter { it.categoryId == categoryId }
        .maxWithOrNull(
            compareBy<ServiceRecord> { it.date }
                .thenBy { it.createdAt }
                .thenBy { it.id.value }
        )

    fun calculate(
        category: ServiceCategory,
        rule: ReminderRule,
        anchor: ServiceRecord,
        car: Car,
        records: List<ServiceRecord>,
        today: LocalDate,
        zone: TimeZone
    ): ReminderStatus? {
        if (!rule.isActive) return null

        val anchorDate = anchor.date.toLocalDate(zone)
        val dueKm = rule.intervalKm?.let { anchor.nextDueKm ?: anchor.atMileage + it }
        val dueDate = rule.intervalMonths?.let {
            anchor.nextDueDate ?: anchorDate.plus(it, DateTimeUnit.MONTH).atStartOfDayIn(zone).toEpochMilliseconds()
        }
        if (dueKm == null && dueDate == null) return null

        val (currentMileage, isMileageEstimated) = currentMileage(car, records, today, zone)
        val dueDateLocal = dueDate?.toLocalDate(zone)
        val remainingKm = dueKm?.minus(currentMileage)
        val remainingDays = dueDateLocal?.let { today.daysUntil(it).toLong() }

        val mileageLevel = dueKm?.let { levelOf(it - currentMileage, (it - anchor.atMileage).coerceAtLeast(0)) }
        val dateLevel = dueDateLocal?.let {
            levelOf(today.daysUntil(it).toLong(), anchorDate.daysUntil(it).toLong().coerceAtLeast(0))
        }
        val level = when {
            mileageLevel == ReminderLevel.OVERDUE || dateLevel == ReminderLevel.OVERDUE -> ReminderLevel.OVERDUE
            mileageLevel == ReminderLevel.SOON || dateLevel == ReminderLevel.SOON -> ReminderLevel.SOON
            else -> ReminderLevel.OK
        }

        return ReminderStatus(
            category = category,
            rule = rule,
            anchor = anchor,
            level = level,
            dueKm = dueKm,
            remainingKm = remainingKm,
            dueDate = dueDate,
            remainingDays = remainingDays,
            currentMileage = currentMileage,
            isMileageEstimated = isMileageEstimated
        )
    }

    private fun levelOf(remaining: Long, interval: Long): ReminderLevel = when {
        remaining <= 0 -> ReminderLevel.OVERDUE
        remaining <= interval / 10 -> ReminderLevel.SOON
        else -> ReminderLevel.OK
    }

    private fun currentMileage(
        car: Car,
        records: List<ServiceRecord>,
        today: LocalDate,
        zone: TimeZone
    ): Pair<Long, Boolean> {
        val updatedAt = car.mileageUpdatedAt ?: return car.mileage to false
        val updatedDate = updatedAt.toLocalDate(zone)
        if (today <= updatedDate) return car.mileage to false

        val points = records
            .map { MileagePoint(it.date.toLocalDate(zone), it.atMileage) }
            .filter { it.date != updatedDate } + MileagePoint(updatedDate, car.mileage)
        val rate = estimateRate(points, today) ?: return car.mileage to false
        val days = updatedDate.daysUntil(today)
        return (car.mileage + rate * days).roundToLong() to true
    }

    private fun Long.toLocalDate(zone: TimeZone): LocalDate =
        Instant.fromEpochMilliseconds(this).toLocalDateTime(zone).date
}
