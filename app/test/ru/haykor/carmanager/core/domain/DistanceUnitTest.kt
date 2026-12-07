package ru.haykor.carmanager.core.domain

import org.junit.Test
import ru.haykor.carmanager.core.domain.model.DistanceUnit
import kotlin.test.assertEquals

class DistanceUnitTest {

    @Test
    fun `default distance unit is KILOMETERS`() {
        assertEquals(DistanceUnit.KILOMETERS, DistanceUnit.DEFAULT)
    }

    @Test
    fun `fromNameOrDefault resolves valid names`() {
        DistanceUnit.entries.forEach { unit ->
            assertEquals(unit, DistanceUnit.fromNameOrDefault(unit.name))
        }
    }

    @Test
    fun `fromNameOrDefault falls back to DEFAULT for null or unknown values`() {
        assertEquals(DistanceUnit.DEFAULT, DistanceUnit.fromNameOrDefault(null))
        assertEquals(DistanceUnit.DEFAULT, DistanceUnit.fromNameOrDefault(""))
        assertEquals(DistanceUnit.DEFAULT, DistanceUnit.fromNameOrDefault("METERS"))
    }
}
