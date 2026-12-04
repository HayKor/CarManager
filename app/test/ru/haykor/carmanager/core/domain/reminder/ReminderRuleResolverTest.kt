package ru.haykor.carmanager.core.domain.reminder

import org.junit.Test
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.model.ReminderRule
import ru.haykor.carmanager.core.domain.reminder.ReminderCalculator.resolveRule
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class ReminderRuleResolverTest {

    private val carId = CarId.random()
    private val categoryId = ServiceCategoryId.random()

    private val categoryRule = ReminderRule(
        categoryId = categoryId,
        carId = null,
        intervalKm = 10_000,
        intervalMonths = 12,
        enabled = true
    )

    private val carRule = ReminderRule(
        categoryId = categoryId,
        carId = carId,
        intervalKm = 15_000,
        intervalMonths = 6,
        enabled = true
    )

    @Test
    fun `car rule wins over category rule`() {
        val rule = resolveRule(categoryId, carId, listOf(categoryRule, carRule))

        assertEquals(carRule, rule)
    }

    @Test
    fun `disabled car rule does not fall back to category`() {
        val disabledCarRule = carRule.copy(enabled = false)

        val rule = resolveRule(categoryId, carId, listOf(categoryRule, disabledCarRule))

        assertEquals(disabledCarRule, rule)
        assertFalse(rule!!.enabled)
    }

    @Test
    fun `disabled category rule is returned for the caller to reject`() {
        val disabledCategoryRule = categoryRule.copy(enabled = false)

        val rule = resolveRule(categoryId, carId, listOf(disabledCategoryRule))

        assertEquals(disabledCategoryRule, rule)
        assertFalse(rule!!.enabled)
    }

    @Test
    fun `no rule returns null`() {
        val otherCategoryRule = categoryRule.copy(categoryId = ServiceCategoryId.random())

        assertNull(resolveRule(categoryId, carId, listOf(otherCategoryRule)))
    }
}
