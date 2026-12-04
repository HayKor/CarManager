package ru.haykor.carmanager.reminders

import kotlinx.datetime.TimeZone
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class DailyScheduleTest {

    @Test
    fun `before ten schedules today`() {
        val now = Instant.parse("2026-12-04T09:30:00Z")

        val delay = nextDailyRunDelayMillis(now, TimeZone.UTC)

        assertEquals(30.minutes.inWholeMilliseconds, delay)
    }

    @Test
    fun `at or after ten schedules tomorrow`() {
        val atTen = Instant.parse("2026-12-04T10:00:00Z")
        val afterTen = Instant.parse("2026-12-04T18:15:00Z")

        assertEquals(24.hours.inWholeMilliseconds, nextDailyRunDelayMillis(atTen, TimeZone.UTC))
        assertEquals((15.hours + 45.minutes).inWholeMilliseconds, nextDailyRunDelayMillis(afterTen, TimeZone.UTC))
    }

    @Test
    fun `handles a different zone`() {
        // 05:30 UTC is 08:30 in Moscow, so the next run is in 90 minutes.
        val now = Instant.parse("2026-12-04T05:30:00Z")

        val delay = nextDailyRunDelayMillis(now, TimeZone.of("Europe/Moscow"))

        assertEquals(90.minutes.inWholeMilliseconds, delay)
    }
}
