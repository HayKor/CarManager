package ru.haykor.carmanager.feature.main.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.tooling.preview.Preview
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import ru.haykor.carmanager.Res
import ru.haykor.carmanager.category
import ru.haykor.carmanager.core.designsystem.CmNavRow
import ru.haykor.carmanager.core.designsystem.CmSectionHeader
import ru.haykor.carmanager.core.designsystem.CmSegmentedColumn
import ru.haykor.carmanager.core.designsystem.LocalSpacing
import ru.haykor.carmanager.core.ui.theme.AppTheme
import ru.haykor.carmanager.schedule
import ru.haykor.carmanager.settings_categories
import ru.haykor.carmanager.settings_categories_description
import ru.haykor.carmanager.settings_reminder_rules
import ru.haykor.carmanager.settings_reminder_rules_description
import ru.haykor.carmanager.settings_section_categories
import ru.haykor.carmanager.settings_section_reminders

private data class SettingsSection(val title: StringResource, val items: List<SettingsItem>)

private sealed interface SettingsItem {
    data class Nav(
        val title: StringResource,
        val description: StringResource? = null,
        val icon: DrawableResource? = null,
        val onClick: () -> Unit
    ) : SettingsItem
}

@Composable
fun SettingsTab(onOpenReminderRules: () -> Unit, onOpenCategories: () -> Unit, modifier: Modifier = Modifier) {
    val spacing = LocalSpacing.current
    val sections = remember(onOpenReminderRules, onOpenCategories) {
        listOf(
            SettingsSection(
                title = Res.string.settings_section_reminders,
                items = listOf(
                    SettingsItem.Nav(
                        title = Res.string.settings_reminder_rules,
                        description = Res.string.settings_reminder_rules_description,
                        icon = Res.drawable.schedule,
                        onClick = onOpenReminderRules
                    )
                )
            ),
            SettingsSection(
                title = Res.string.settings_section_categories,
                items = listOf(
                    SettingsItem.Nav(
                        title = Res.string.settings_categories,
                        description = Res.string.settings_categories_description,
                        icon = Res.drawable.category,
                        onClick = onOpenCategories
                    )
                )
            )
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = spacing.md)
    ) {
        sections.forEach { section ->
            CmSectionHeader(stringResource(section.title))
            CmSegmentedColumn(section.items) { item, shape ->
                SettingsRow(item = item, shape = shape)
            }
        }

        Spacer(Modifier.height(spacing.md))
    }
}

@Composable
private fun SettingsRow(item: SettingsItem, shape: Shape) = when (item) {
    is SettingsItem.Nav -> CmNavRow(
        onClick = item.onClick,
        shape = shape,
        leadingContent = item.icon?.let { icon ->
            { Icon(painterResource(icon), contentDescription = null) }
        },
        supportingContent = item.description?.let { description ->
            { Text(stringResource(description)) }
        }
    ) {
        Text(stringResource(item.title))
    }
}

@Preview(showBackground = true)
@Composable
private fun SettingsTabPreview() {
    AppTheme {
        SettingsTab(
            onOpenReminderRules = {},
            onOpenCategories = {}
        )
    }
}
