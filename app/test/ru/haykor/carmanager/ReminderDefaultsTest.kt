package ru.haykor.carmanager

import org.junit.Test
import kotlin.test.assertEquals

class ReminderDefaultsTest {

    @Test
    fun exactlyThreeCategoriesHaveDefaultIntervals() {
        assertEquals(
            setOf("Oil Change", "Scheduled Maintenance", "Brake Service"),
            ReminderDefaults.categoryRules.keys
        )
    }

    @Test
    fun intervalsMatchProductDefaults() {
        val oilChange = ReminderDefaults.categoryRules.getValue("Oil Change")
        assertEquals(10_000L, oilChange.intervalKm)
        assertEquals(6, oilChange.intervalMonths)

        val maintenance = ReminderDefaults.categoryRules.getValue("Scheduled Maintenance")
        assertEquals(15_000L, maintenance.intervalKm)
        assertEquals(12, maintenance.intervalMonths)

        val brakes = ReminderDefaults.categoryRules.getValue("Brake Service")
        assertEquals(30_000L, brakes.intervalKm)
        assertEquals(24, brakes.intervalMonths)
    }
}
