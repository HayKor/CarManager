package ru.haykor.carmanager.feature.settings.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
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
import ru.haykor.carmanager.feature.settings.component.SettingsComponent
import ru.haykor.carmanager.feature.settings.component.SettingsIntent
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
        val intent: SettingsIntent
    ) : SettingsItem
}

@Composable
fun SettingsScreen(component: SettingsComponent, modifier: Modifier = Modifier) {
    SettingsContent(
        onIntent = component::accept,
        modifier = modifier
    )
}

@Composable
internal fun SettingsContent(onIntent: (SettingsIntent) -> Unit, modifier: Modifier = Modifier) {
    val spacing = LocalSpacing.current
    val sections = remember {
        listOf(
            SettingsSection(
                title = Res.string.settings_section_reminders,
                items = listOf(
                    SettingsItem.Nav(
                        title = Res.string.settings_reminder_rules,
                        description = Res.string.settings_reminder_rules_description,
                        icon = Res.drawable.schedule,
                        intent = SettingsIntent.ReminderRulesClicked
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
                        intent = SettingsIntent.CategoriesClicked
                    )
                )
            )
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = spacing.md)
    ) {
        sections.forEach { section ->
            CmSectionHeader(stringResource(section.title))
            CmSegmentedColumn(section.items) { item, shapes ->
                SettingsRow(item = item, shapes = shapes, onIntent = onIntent)
            }
        }

        Spacer(Modifier.height(spacing.md))
    }
}

@Composable
private fun SettingsRow(item: SettingsItem, shapes: ListItemShapes, onIntent: (SettingsIntent) -> Unit) = when (item) {
    is SettingsItem.Nav -> CmNavRow(
        onClick = { onIntent(item.intent) },
        shapes = shapes,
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
private fun SettingsContentPreview() {
    AppTheme {
        SettingsContent(onIntent = {})
    }
}
