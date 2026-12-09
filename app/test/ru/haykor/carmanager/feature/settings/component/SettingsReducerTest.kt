package ru.haykor.carmanager.feature.settings.component

import org.junit.Test
import ru.haykor.carmanager.core.domain.model.Currency
import ru.haykor.carmanager.core.domain.model.DistanceUnit
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SettingsReducerTest {

    @Test
    fun `currency loaded updates currency`() {
        val state = SettingsReducer.reduce(
            SettingsState(),
            SettingsMutation.CurrencyLoaded(Currency.EUR)
        )

        assertEquals(Currency.EUR, state.currency)
    }

    @Test
    fun `set currency dialog visible toggles dialog visibility`() {
        val shown = SettingsReducer.reduce(
            SettingsState(isCurrencyDialogVisible = false),
            SettingsMutation.SetCurrencyDialogVisible(true)
        )
        assertTrue(shown.isCurrencyDialogVisible)

        val hidden = SettingsReducer.reduce(
            shown,
            SettingsMutation.SetCurrencyDialogVisible(false)
        )
        assertFalse(hidden.isCurrencyDialogVisible)
    }

    @Test
    fun `distance unit loaded updates distanceUnit`() {
        val state = SettingsReducer.reduce(
            SettingsState(),
            SettingsMutation.DistanceUnitLoaded(DistanceUnit.MILES)
        )

        assertEquals(DistanceUnit.MILES, state.distanceUnit)
    }
}
