package ru.haykor.carmanager.feature.settings.component

import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.create
import com.arkivanov.essenty.lifecycle.destroy
import org.junit.Test
import kotlin.test.assertEquals

class DefaultSettingsComponentTest {

    @Test
    fun `navigation intents invoke matching callbacks`() {
        var reminderClicks = 0
        var categoryClicks = 0
        val lifecycle = LifecycleRegistry().apply { create() }
        val component = DefaultSettingsComponentFactory().create(
            ctx = DefaultComponentContext(lifecycle),
            onOpenReminderRules = { reminderClicks++ },
            onOpenCategories = { categoryClicks++ }
        )

        component.accept(SettingsIntent.ReminderRulesClicked)
        component.accept(SettingsIntent.CategoriesClicked)

        assertEquals(1, reminderClicks)
        assertEquals(1, categoryClicks)
        lifecycle.destroy()
    }

    @Test
    fun `destroyed component ignores intents`() {
        var reminderClicks = 0
        var categoryClicks = 0
        val lifecycle = LifecycleRegistry().apply {
            create()
            destroy()
        }
        val component = DefaultSettingsComponentFactory().create(
            ctx = DefaultComponentContext(lifecycle),
            onOpenReminderRules = { reminderClicks++ },
            onOpenCategories = { categoryClicks++ }
        )

        component.accept(SettingsIntent.ReminderRulesClicked)
        component.accept(SettingsIntent.CategoriesClicked)

        assertEquals(0, reminderClicks)
        assertEquals(0, categoryClicks)
    }
}
