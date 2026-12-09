package ru.haykor.carmanager.feature.settings.component

import org.junit.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SettingsReducerTest {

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
}
