package ru.haykor.carmanager.feature.reminders.component

import org.junit.Test
import ru.haykor.carmanager.core.domain.error.ReminderRuleError
import ru.haykor.carmanager.core.domain.fixtures.aCategory
import ru.haykor.carmanager.core.domain.model.DistanceUnit
import ru.haykor.carmanager.core.domain.model.ReminderRule
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class RemindersSettingsReducerTest {

    private val category = aCategory(name = "Brakes")
    private val rule = ReminderRule(
        categoryId = category.id,
        carId = null,
        intervalKm = 10_000L,
        intervalMonths = 12,
        enabled = true
    )

    @Test
    fun `toggle off saves disabled with the same intervals`() {
        val plan = RemindersSettingsReducer.togglePlan(
            row = CategoryRuleRow(category, rule),
            enabled = false
        )

        assertEquals(ReminderTogglePlan.Save(category.id, 10_000L, 12, false), plan)
    }

    @Test
    fun `toggle on without intervals opens the editor`() {
        val plan = RemindersSettingsReducer.togglePlan(
            row = CategoryRuleRow(
                category,
                ReminderRule(category.id, null, null, null, enabled = false)
            ),
            enabled = true
        )

        assertEquals(ReminderTogglePlan.Edit(category.id), plan)
    }

    @Test
    fun `editor with blank km and months shows AtLeastOneIntervalRequired`() {
        val state = RemindersSettingsState(
            isLoading = false,
            rows = listOf(CategoryRuleRow(category, rule)),
            editor = ReminderRuleEditorState(
                categoryId = category.id,
                categoryName = category.name,
                enabledOnSave = true
            )
        )

        val next = RemindersSettingsReducer.reduce(
            state,
            RemindersSettingsMutation.SaveFailed(category.id, ReminderRuleError.AtLeastOneIntervalRequired)
        )

        assertEquals(ReminderRuleError.AtLeastOneIntervalRequired, next.editor?.error)
        assertEquals(category.id, next.editor?.categoryId)
        assertEquals(state.rows, next.rows)
    }

    @Test
    fun `a matching Room emission cannot finish a save before the write returns`() {
        val original = rule.copy(enabled = false)
        val updated = original.copy(intervalKm = 12_000L)
        val state = RemindersSettingsState(isLoading = false, rows = listOf(CategoryRuleRow(category, original)))
        val started = RemindersSettingsReducer.reduce(state, RemindersSettingsMutation.SaveStarted(updated))

        val observed = RemindersSettingsReducer.reduce(
            started,
            RemindersSettingsMutation.RowsLoaded(listOf(CategoryRuleRow(category, updated)))
        )
        assertNotNull(observed.rows.single().pendingSave)

        val finished = RemindersSettingsReducer.reduce(observed, RemindersSettingsMutation.SaveSucceeded(category.id))
        assertNull(finished.rows.single().pendingSave)
        assertEquals(updated, finished.rows.single().rule)
    }

    @Test
    fun `editor save trims and parses km and months`() {
        val editor = ReminderRuleEditorState(
            categoryId = category.id,
            categoryName = category.name,
            enabledOnSave = true,
            intervalKm = " 10000 ",
            intervalMonths = " 6 "
        )

        assertEquals(ReminderIntervalInputs(km = 10_000L, months = 6), editor.toIntervalInputs())
    }

    @Test
    fun `unparseable km yields InvalidInterval while blank months stays null`() {
        val editor = ReminderRuleEditorState(
            categoryId = category.id,
            categoryName = category.name,
            enabledOnSave = true,
            intervalKm = "abc",
            intervalMonths = ""
        )

        assertEquals(
            ReminderIntervalInputs(km = null, months = null, parseError = ReminderRuleError.InvalidInterval),
            editor.toIntervalInputs()
        )
    }

    @Test
    fun `blank fields stay null without a parse error`() {
        val editor = ReminderRuleEditorState(
            categoryId = category.id,
            categoryName = category.name,
            enabledOnSave = true,
            intervalKm = " ",
            intervalMonths = ""
        )

        assertEquals(ReminderIntervalInputs(km = null, months = null), editor.toIntervalInputs())
    }

    @Test
    fun `distance unit changed updates distanceUnit`() {
        val state = RemindersSettingsReducer.reduce(
            RemindersSettingsState(),
            RemindersSettingsMutation.DistanceUnitChanged(DistanceUnit.MILES)
        )

        assertEquals(DistanceUnit.MILES, state.distanceUnit)
    }
}
