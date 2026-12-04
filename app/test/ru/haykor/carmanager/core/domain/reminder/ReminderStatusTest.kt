package ru.haykor.carmanager.core.domain.reminder

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import org.junit.Test
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.model.Car
import ru.haykor.carmanager.core.domain.model.ReminderLevel
import ru.haykor.carmanager.core.domain.model.ReminderRule
import ru.haykor.carmanager.core.domain.model.ServiceCategory
import ru.haykor.carmanager.core.domain.model.ServiceRecord
import ru.haykor.carmanager.core.domain.reminder.ReminderCalculator.anchorOf
import ru.haykor.carmanager.core.domain.reminder.ReminderCalculator.calculate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReminderStatusTest {

    private val zone = TimeZone.UTC
    private val carId = CarId.random()
    private val category = ServiceCategory(ServiceCategoryId.random(), "Oil change")

    private fun car(mileage: Long = 100_000, mileageUpdatedAt: LocalDate? = null): Car = Car(
        id = carId,
        brand = "Nissan",
        model = "Qashqai",
        year = 2010,
        note = null,
        vin = null,
        plateCountry = null,
        plate = null,
        mileage = mileage,
        photoUri = null,
        createdAt = 0,
        updatedAt = 0,
        mileageUpdatedAt = mileageUpdatedAt?.atStartOfDayIn(zone)?.toEpochMilliseconds()
    )

    private fun record(
        date: LocalDate,
        atMileage: Long = 100_000,
        createdAt: Long = 0,
        categoryId: ServiceCategoryId = category.id,
        nextDueKm: Long? = null,
        nextDueDate: LocalDate? = null
    ): ServiceRecord = ServiceRecord(
        id = ServiceRecordId.random(),
        carId = carId,
        atMileage = atMileage,
        price = null,
        categoryId = categoryId,
        note = null,
        photoUri = null,
        date = date.atStartOfDayIn(zone).toEpochMilliseconds(),
        createdAt = createdAt,
        updatedAt = 0,
        nextDueKm = nextDueKm,
        nextDueDate = nextDueDate?.atStartOfDayIn(zone)?.toEpochMilliseconds()
    )

    private fun rule(intervalKm: Long? = null, intervalMonths: Int? = null, enabled: Boolean = true): ReminderRule =
        ReminderRule(
            categoryId = category.id,
            carId = carId,
            intervalKm = intervalKm,
            intervalMonths = intervalMonths,
            enabled = enabled
        )

    @Test
    fun `mileage only - exactly ten percent left is Soon`() {
        val anchor = record(LocalDate(2026, 1, 1), atMileage = 100_000)

        val status = calculate(
            category = category,
            rule = rule(intervalKm = 10_000),
            anchor = anchor,
            car = car(mileage = 109_000),
            records = listOf(anchor),
            today = LocalDate(2026, 6, 1),
            zone = zone
        )

        assertNotNull(status)
        assertEquals(110_000, status.dueKm)
        assertEquals(1_000, status.remainingKm)
        assertNull(status.dueDate)
        assertNull(status.remainingDays)
        assertEquals(109_000, status.currentMileage)
        assertFalse(status.isMileageEstimated)
        assertEquals(ReminderLevel.SOON, status.level)
    }

    @Test
    fun `mileage only - exactly zero left is Overdue`() {
        val anchor = record(LocalDate(2026, 1, 1), atMileage = 100_000)

        val status = calculate(
            category = category,
            rule = rule(intervalKm = 10_000),
            anchor = anchor,
            car = car(mileage = 110_000),
            records = listOf(anchor),
            today = LocalDate(2026, 6, 1),
            zone = zone
        )

        assertNotNull(status)
        assertEquals(0, status.remainingKm)
        assertEquals(ReminderLevel.OVERDUE, status.level)
    }

    @Test
    fun `date only - six months and eighteen days`() {
        val anchor = record(LocalDate(2026, 1, 31), atMileage = 100_000)

        val status = calculate(
            category = category,
            rule = rule(intervalMonths = 6),
            anchor = anchor,
            car = car(),
            records = listOf(anchor),
            today = LocalDate(2026, 8, 18),
            zone = zone
        )

        assertNotNull(status)
        assertNull(status.dueKm)
        assertNull(status.remainingKm)
        assertEquals(LocalDate(2026, 7, 31).atStartOfDayIn(zone).toEpochMilliseconds(), status.dueDate)
        assertEquals(-18, status.remainingDays)
        assertEquals(ReminderLevel.OVERDUE, status.level)
    }

    @Test
    fun `both dimensions - worst level wins`() {
        val anchor = record(LocalDate(2026, 1, 1), atMileage = 100_000)
        val rule = rule(intervalKm = 10_000, intervalMonths = 6)

        val soonByDate = calculate(
            category = category,
            rule = rule,
            anchor = anchor,
            car = car(mileage = 105_000),
            records = listOf(anchor),
            today = LocalDate(2026, 6, 25),
            zone = zone
        )
        val overdueByDate = calculate(
            category = category,
            rule = rule,
            anchor = anchor,
            car = car(mileage = 105_000),
            records = listOf(anchor),
            today = LocalDate(2026, 7, 5),
            zone = zone
        )

        assertNotNull(soonByDate)
        assertEquals(ReminderLevel.SOON, soonByDate.level)
        assertNotNull(overdueByDate)
        assertEquals(ReminderLevel.OVERDUE, overdueByDate.level)
    }

    @Test
    fun `nextDueKm overrides only the mileage dimension`() {
        val anchor = record(LocalDate(2026, 1, 1), atMileage = 100_000, nextDueKm = 111_000)

        val status = calculate(
            category = category,
            rule = rule(intervalKm = 10_000, intervalMonths = 6),
            anchor = anchor,
            car = car(mileage = 110_000),
            records = listOf(anchor),
            today = LocalDate(2026, 1, 10),
            zone = zone
        )

        assertNotNull(status)
        assertEquals(111_000, status.dueKm)
        assertEquals(1_000, status.remainingKm)
        assertEquals(LocalDate(2026, 7, 1).atStartOfDayIn(zone).toEpochMilliseconds(), status.dueDate)
        assertEquals(ReminderLevel.SOON, status.level)
    }

    @Test
    fun `nextDueDate overrides only the date dimension`() {
        val anchor = record(LocalDate(2026, 1, 1), atMileage = 100_000, nextDueDate = LocalDate(2026, 9, 1))

        val status = calculate(
            category = category,
            rule = rule(intervalKm = 10_000, intervalMonths = 6),
            anchor = anchor,
            car = car(mileage = 100_000),
            records = listOf(anchor),
            today = LocalDate(2026, 7, 10),
            zone = zone
        )

        assertNotNull(status)
        assertEquals(110_000, status.dueKm)
        assertEquals(LocalDate(2026, 9, 1).atStartOfDayIn(zone).toEpochMilliseconds(), status.dueDate)
        assertEquals(53, status.remainingDays)
        assertEquals(ReminderLevel.OK, status.level)
    }

    @Test
    fun `override threshold uses the effective gap`() {
        val anchor = record(LocalDate(2026, 1, 1), atMileage = 100_000, nextDueKm = 120_000)

        val status = calculate(
            category = category,
            rule = rule(intervalKm = 10_000),
            anchor = anchor,
            car = car(mileage = 118_000),
            records = listOf(anchor),
            today = LocalDate(2026, 1, 10),
            zone = zone
        )

        assertNotNull(status)
        assertEquals(120_000, status.dueKm)
        assertEquals(2_000, status.remainingKm)
        assertEquals(ReminderLevel.SOON, status.level)
    }

    @Test
    fun `month end plus six months clamps to the last day`() {
        val anchor = record(LocalDate(2026, 8, 31), atMileage = 100_000)

        val status = calculate(
            category = category,
            rule = rule(intervalMonths = 6),
            anchor = anchor,
            car = car(),
            records = listOf(anchor),
            today = LocalDate(2026, 8, 31),
            zone = zone
        )

        assertNotNull(status)
        assertEquals(LocalDate(2027, 2, 28).atStartOfDayIn(zone).toEpochMilliseconds(), status.dueDate)
        assertEquals(181, status.remainingDays)
        assertEquals(ReminderLevel.OK, status.level)
    }

    @Test
    fun `null mileageUpdatedAt uses the actual mileage`() {
        val anchor = record(LocalDate(2026, 1, 1), atMileage = 100_000)

        val status = calculate(
            category = category,
            rule = rule(intervalKm = 10_000),
            anchor = anchor,
            car = car(mileage = 109_500),
            records = listOf(anchor),
            today = LocalDate(2026, 6, 1),
            zone = zone
        )

        assertNotNull(status)
        assertEquals(109_500, status.currentMileage)
        assertFalse(status.isMileageEstimated)
        assertEquals(500, status.remainingKm)
        assertEquals(ReminderLevel.SOON, status.level)
    }

    @Test
    fun `estimated mileage is used and flagged`() {
        val anchor = record(LocalDate(2026, 1, 10), atMileage = 90_000)

        val status = calculate(
            category = category,
            rule = rule(intervalKm = 20_000),
            anchor = anchor,
            car = car(mileage = 100_000, mileageUpdatedAt = LocalDate(2026, 4, 10)),
            records = listOf(anchor),
            today = LocalDate(2026, 5, 10),
            zone = zone
        )

        assertNotNull(status)
        assertEquals(103_333, status.currentMileage)
        assertTrue(status.isMileageEstimated)
        assertEquals(6_667, status.remainingKm)
        assertEquals(ReminderLevel.OK, status.level)
    }

    @Test
    fun `fewer than two rate points disables estimation`() {
        val anchor = record(LocalDate(2026, 4, 10), atMileage = 100_000)

        val status = calculate(
            category = category,
            rule = rule(intervalKm = 10_000),
            anchor = anchor,
            car = car(mileage = 100_000, mileageUpdatedAt = LocalDate(2026, 4, 10)),
            records = listOf(anchor),
            today = LocalDate(2026, 5, 10),
            zone = zone
        )

        assertNotNull(status)
        assertEquals(100_000, status.currentMileage)
        assertFalse(status.isMileageEstimated)
    }

    @Test
    fun `manually lowered mileage does not produce a negative rate`() {
        val anchor = record(LocalDate(2026, 1, 10), atMileage = 120_000)

        val status = calculate(
            category = category,
            rule = rule(intervalKm = 10_000),
            anchor = anchor,
            car = car(mileage = 100_000, mileageUpdatedAt = LocalDate(2026, 4, 10)),
            records = listOf(anchor),
            today = LocalDate(2026, 5, 10),
            zone = zone
        )

        assertNotNull(status)
        assertEquals(100_000, status.currentMileage)
        assertFalse(status.isMileageEstimated)
    }

    @Test
    fun `same-date record and car point use the car point`() {
        val first = record(LocalDate(2026, 1, 10), atMileage = 100_000)
        val latestRecord = record(LocalDate(2026, 4, 10), atMileage = 130_000)

        val status = calculate(
            category = category,
            rule = rule(intervalKm = 10_000),
            anchor = first,
            car = car(mileage = 110_000, mileageUpdatedAt = LocalDate(2026, 4, 10)),
            records = listOf(first, latestRecord),
            today = LocalDate(2026, 5, 10),
            zone = zone
        )

        assertNotNull(status)
        assertEquals(113_333, status.currentMileage)
        assertTrue(status.isMileageEstimated)
    }

    @Test
    fun `disabled rule returns null`() {
        val anchor = record(LocalDate(2026, 1, 1), atMileage = 100_000)

        val status = calculate(
            category = category,
            rule = rule(intervalKm = 10_000, intervalMonths = 6, enabled = false),
            anchor = anchor,
            car = car(),
            records = listOf(anchor),
            today = LocalDate(2026, 6, 1),
            zone = zone
        )

        assertNull(status)
    }

    @Test
    fun `rule without intervals returns null`() {
        val anchor = record(LocalDate(2026, 1, 1), atMileage = 100_000)

        val status = calculate(
            category = category,
            rule = rule(),
            anchor = anchor,
            car = car(),
            records = listOf(anchor),
            today = LocalDate(2026, 6, 1),
            zone = zone
        )

        assertNull(status)
    }

    @Test
    fun `anchor selection prefers the latest date then createdAt`() {
        val otherCategory = ServiceCategoryId.random()
        val latest = record(LocalDate(2026, 2, 1), atMileage = 105_000, createdAt = 10)
        val laterCreated = record(LocalDate(2026, 2, 1), atMileage = 106_000, createdAt = 20)
        val earlierDate = record(LocalDate(2026, 1, 1), atMileage = 100_000, createdAt = 100)
        val other = record(LocalDate(2026, 3, 1), atMileage = 200_000, categoryId = otherCategory)

        val anchor = anchorOf(listOf(latest, earlierDate, other, laterCreated), category.id)

        assertEquals(laterCreated, anchor)
    }
}
