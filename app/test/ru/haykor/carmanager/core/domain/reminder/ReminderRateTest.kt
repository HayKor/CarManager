package ru.haykor.carmanager.core.domain.reminder

import kotlinx.datetime.LocalDate
import org.junit.Test
import ru.haykor.carmanager.core.domain.model.MileagePoint
import ru.haykor.carmanager.core.domain.reminder.ReminderCalculator.estimateRate
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ReminderRateTest {

    private val today = LocalDate(2026, 6, 15)

    @Test
    fun `rate uses oldest and newest points inside twelve months`() {
        val points = listOf(
            MileagePoint(LocalDate(2026, 1, 1), 100_000),
            MileagePoint(LocalDate(2026, 4, 11), 110_000)
        )

        assertEquals(100.0, estimateRate(points, today)!!, 0.001)
    }

    @Test
    fun `fewer than two points yields null`() {
        assertNull(estimateRate(listOf(MileagePoint(LocalDate(2026, 1, 1), 100_000)), today))
        assertNull(estimateRate(emptyList(), today))
    }

    @Test
    fun `points less than thirty days apart yield null`() {
        val points = listOf(
            MileagePoint(LocalDate(2026, 5, 25), 100_000),
            MileagePoint(LocalDate(2026, 6, 10), 105_000)
        )

        assertNull(estimateRate(points, today))
    }

    @Test
    fun `points exactly thirty days apart yield a rate`() {
        val points = listOf(
            MileagePoint(LocalDate(2026, 4, 16), 100_000),
            MileagePoint(LocalDate(2026, 5, 16), 103_000)
        )

        assertEquals(100.0, estimateRate(points, today)!!, 0.001)
    }

    @Test
    fun `negative rate yields null`() {
        val points = listOf(
            MileagePoint(LocalDate(2026, 1, 1), 110_000),
            MileagePoint(LocalDate(2026, 4, 11), 100_000)
        )

        assertNull(estimateRate(points, today))
    }

    @Test
    fun `future points are ignored`() {
        val points = listOf(
            MileagePoint(LocalDate(2026, 1, 1), 100_000),
            MileagePoint(LocalDate(2026, 4, 11), 110_000),
            MileagePoint(LocalDate(2026, 7, 1), 999_000)
        )

        assertEquals(100.0, estimateRate(points, today)!!, 0.001)
    }

    @Test
    fun `same-day duplicate keeps the maximum mileage`() {
        val points = listOf(
            MileagePoint(LocalDate(2026, 1, 1), 100_000),
            MileagePoint(LocalDate(2026, 1, 1), 90_000),
            MileagePoint(LocalDate(2026, 4, 11), 110_000)
        )

        assertEquals(100.0, estimateRate(points, today)!!, 0.001)
    }

    @Test
    fun `points older than twelve months are ignored`() {
        val points = listOf(
            MileagePoint(LocalDate(2024, 1, 1), 50_000),
            MileagePoint(LocalDate(2026, 1, 1), 100_000),
            MileagePoint(LocalDate(2026, 4, 11), 110_000)
        )

        assertEquals(100.0, estimateRate(points, today)!!, 0.001)
    }
}
