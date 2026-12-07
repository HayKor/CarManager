package ru.haykor.carmanager.feature.reminders.component

import kotlinx.coroutines.test.runTest
import org.junit.Test
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.error.ReminderRuleError
import ru.haykor.carmanager.core.domain.fixtures.FakeReminderRuleRepository
import ru.haykor.carmanager.core.domain.fixtures.aCategory
import ru.haykor.carmanager.core.domain.model.DistanceUnit
import ru.haykor.carmanager.core.domain.model.ReminderRule
import ru.haykor.carmanager.core.domain.usecase.ReminderRuleTarget
import ru.haykor.carmanager.core.domain.usecase.SaveReminderRuleUseCase
import ru.haykor.carmanager.core.result.DataResult
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CarRemindersReducerTest {

    private val carId = CarId.random()
    private val oil = aCategory(name = "Oil")
    private val brakes = aCategory(name = "Brakes")
    private val defaultOil = ReminderRule(oil.id, null, 10_000L, 12, enabled = true)
    private val defaultBrakes = ReminderRule(brakes.id, null, 20_000L, 24, enabled = true)
    private val customOil = ReminderRule(oil.id, carId, 8_000L, 6, enabled = true)
    private val offOil = ReminderRule(oil.id, carId, 8_000L, 6, enabled = false)

    @Test
    fun `car rule maps to custom with the car rule as effective`() {
        val rows = CarRemindersReducer.rows(
            categories = listOf(oil, brakes),
            rules = listOf(defaultOil, defaultBrakes, customOil),
            carId = carId
        )

        assertEquals(
            listOf(
                CarRuleRow(oil, RuleMode.CUSTOM, customOil),
                CarRuleRow(brakes, RuleMode.DEFAULT, defaultBrakes)
            ),
            rows
        )
    }

    @Test
    fun `no car rule maps to default with the category default as effective`() {
        val rows = CarRemindersReducer.rows(
            categories = listOf(oil),
            rules = listOf(defaultOil),
            carId = carId
        )

        assertEquals(listOf(CarRuleRow(oil, RuleMode.DEFAULT, defaultOil)), rows)
    }

    @Test
    fun `disabled car rule maps to off with no effective rule`() {
        val rows = CarRemindersReducer.rows(
            categories = listOf(oil),
            rules = listOf(defaultOil, offOil),
            carId = carId
        )

        assertEquals(listOf(CarRuleRow(oil, RuleMode.OFF, null)), rows)
    }

    @Test
    fun `editor opens with the default intervals for a default row`() {
        val editor = CarRemindersReducer.editorFor(
            row = CarRuleRow(oil, RuleMode.DEFAULT, defaultOil),
            carRule = null,
            defaultRule = defaultOil
        )

        assertEquals(RuleMode.DEFAULT, editor.mode)
        assertEquals("10000", editor.intervalKm)
        assertEquals("12", editor.intervalMonths)
        assertNull(editor.carRule)
        assertEquals(defaultOil, editor.defaultRule)
    }

    @Test
    fun `editor opens with the car intervals for a custom row`() {
        val editor = CarRemindersReducer.editorFor(
            row = CarRuleRow(oil, RuleMode.CUSTOM, customOil),
            carRule = customOil,
            defaultRule = defaultOil
        )

        assertEquals(RuleMode.CUSTOM, editor.mode)
        assertEquals("8000", editor.intervalKm)
        assertEquals("6", editor.intervalMonths)
        assertEquals(customOil, editor.carRule)
    }

    @Test
    fun `switching to custom without a car rule prefills the category default`() {
        val editor = CarRuleEditorState(
            categoryId = oil.id,
            categoryName = oil.name,
            mode = RuleMode.DEFAULT,
            carRule = null,
            defaultRule = defaultOil
        )
        val state = CarRemindersState(editor = editor)

        val next = CarRemindersReducer.reduce(state, CarRemindersMutation.ModeChanged(RuleMode.CUSTOM))

        assertEquals(RuleMode.CUSTOM, next.editor?.mode)
        assertEquals("10000", next.editor?.intervalKm)
        assertEquals("12", next.editor?.intervalMonths)
        assertNull(next.editor?.error)
    }

    @Test
    fun `custom save parses trimmed intervals and enables the rule`() {
        val editor = CarRuleEditorState(
            categoryId = oil.id,
            categoryName = oil.name,
            mode = RuleMode.CUSTOM,
            intervalKm = " 12000 ",
            intervalMonths = " 8 "
        )

        assertEquals(
            CarRuleSavePlan.Save(oil.id, 12_000L, 8, enabled = true),
            CarRemindersReducer.savePlan(editor)
        )
    }

    @Test
    fun `custom with both intervals blank stays invalid for the use case`() = runTest {
        val editor = CarRuleEditorState(
            categoryId = oil.id,
            categoryName = oil.name,
            mode = RuleMode.CUSTOM
        )
        val plan = CarRemindersReducer.savePlan(editor) as CarRuleSavePlan.Save

        val result = SaveReminderRuleUseCase(FakeReminderRuleRepository()).invoke(
            target = ReminderRuleTarget.Car(carId, oil.id),
            intervalKm = plan.intervalKm,
            intervalMonths = plan.intervalMonths,
            enabled = plan.enabled
        )

        assertEquals(DataResult.Failure(ReminderRuleError.AtLeastOneIntervalRequired), result)
    }

    @Test
    fun `off save keeps the existing car intervals`() {
        val editor = CarRuleEditorState(
            categoryId = oil.id,
            categoryName = oil.name,
            mode = RuleMode.OFF,
            carRule = offOil
        )

        assertEquals(
            CarRuleSavePlan.Save(oil.id, 8_000L, 6, enabled = false),
            CarRemindersReducer.savePlan(editor)
        )
    }

    @Test
    fun `default save clears the car rule`() {
        val editor = CarRuleEditorState(
            categoryId = oil.id,
            categoryName = oil.name,
            mode = RuleMode.DEFAULT,
            carRule = customOil,
            defaultRule = defaultOil
        )

        assertEquals(CarRuleSavePlan.Clear(oil.id), CarRemindersReducer.savePlan(editor))
    }

    @Test
    fun `distance unit changed updates distanceUnit`() {
        val state = CarRemindersReducer.reduce(
            CarRemindersState(),
            CarRemindersMutation.DistanceUnitChanged(DistanceUnit.MILES)
        )

        assertEquals(DistanceUnit.MILES, state.distanceUnit)
    }
}
