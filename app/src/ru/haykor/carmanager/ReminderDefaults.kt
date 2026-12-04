package ru.haykor.carmanager

/**
 * Default reminder intervals keyed by the fixed service category names.
 * Only these three categories get rules out of the box; the rest stay without reminders.
 */
object ReminderDefaults {

    data class Interval(val intervalKm: Long, val intervalMonths: Int)

    val categoryRules: Map<String, Interval> = mapOf(
        "Oil Change" to Interval(intervalKm = 10_000, intervalMonths = 6),
        "Scheduled Maintenance" to Interval(intervalKm = 15_000, intervalMonths = 12),
        "Brake Service" to Interval(intervalKm = 30_000, intervalMonths = 24)
    )
}
