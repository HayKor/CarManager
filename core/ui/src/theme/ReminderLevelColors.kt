package ru.haykor.carmanager.core.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import ru.haykor.carmanager.core.domain.model.ReminderLevel

@Immutable
data class ReminderLevelColors(val container: Color, val content: Color)

internal val LocalReminderDarkTheme = staticCompositionLocalOf { false }

private val soonLightColors = ReminderLevelColors(reminderSoonLight, onReminderSoonLight)
private val soonDarkColors = ReminderLevelColors(reminderSoonDark, onReminderSoonDark)
private val overdueLightColors = ReminderLevelColors(errorLight, onErrorLight)
private val overdueDarkColors = ReminderLevelColors(errorDark, onErrorDark)

/** Colors shared by reminder badges and chips. OK and absent reminders have no severity accent. */
@Composable
fun reminderLevelColors(level: ReminderLevel?): ReminderLevelColors? = when (level) {
    ReminderLevel.SOON -> if (LocalReminderDarkTheme.current) soonDarkColors else soonLightColors
    ReminderLevel.OVERDUE -> if (LocalReminderDarkTheme.current) overdueDarkColors else overdueLightColors
    ReminderLevel.OK, null -> null
}
