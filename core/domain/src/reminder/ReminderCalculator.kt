package ru.haykor.carmanager.core.domain.reminder

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.model.MileagePoint
import ru.haykor.carmanager.core.domain.model.ReminderRule
import ru.haykor.carmanager.core.domain.model.ServiceRecord

object ReminderCalculator {

    fun resolveRule(categoryId: ServiceCategoryId, carId: CarId, rules: List<ReminderRule>): ReminderRule? =
        rules.firstOrNull { it.categoryId == categoryId && it.carId == carId }
            ?: rules.firstOrNull { it.categoryId == categoryId && it.carId == null }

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
}
