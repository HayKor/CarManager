package ru.haykor.carmanager.feature.settings.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import ru.haykor.carmanager.Res
import ru.haykor.carmanager.cancel
import ru.haykor.carmanager.category
import ru.haykor.carmanager.core.designsystem.CmChoiceRow
import ru.haykor.carmanager.core.designsystem.CmNavRow
import ru.haykor.carmanager.core.designsystem.CmSectionHeader
import ru.haykor.carmanager.core.designsystem.CmSegmentedColumn
import ru.haykor.carmanager.core.designsystem.LocalSpacing
import ru.haykor.carmanager.core.domain.model.Currency
import ru.haykor.carmanager.core.domain.model.DistanceUnit
import ru.haykor.carmanager.core.domain.model.FormatSettings
import ru.haykor.carmanager.core.presentation.coroutines.ObserveAsEvents
import ru.haykor.carmanager.core.ui.LocalFormatSettings
import ru.haykor.carmanager.core.ui.theme.AppTheme
import ru.haykor.carmanager.core.ui.toUiText
import ru.haykor.carmanager.currency_eur
import ru.haykor.carmanager.currency_option
import ru.haykor.carmanager.currency_rub
import ru.haykor.carmanager.currency_uah
import ru.haykor.carmanager.currency_usd
import ru.haykor.carmanager.distance_unit_km
import ru.haykor.carmanager.distance_unit_mi
import ru.haykor.carmanager.feature.settings.component.SettingsComponent
import ru.haykor.carmanager.feature.settings.component.SettingsEvent
import ru.haykor.carmanager.feature.settings.component.SettingsIntent
import ru.haykor.carmanager.feature.settings.component.SettingsState
import ru.haykor.carmanager.schedule
import ru.haykor.carmanager.settings_categories
import ru.haykor.carmanager.settings_categories_description
import ru.haykor.carmanager.settings_currency
import ru.haykor.carmanager.settings_currency_dialog_title
import ru.haykor.carmanager.settings_distance_unit
import ru.haykor.carmanager.settings_distance_unit_description
import ru.haykor.carmanager.settings_reminder_rules
import ru.haykor.carmanager.settings_reminder_rules_description
import ru.haykor.carmanager.settings_section_categories
import ru.haykor.carmanager.settings_section_reminders
import ru.haykor.carmanager.settings_section_values

private data class SettingsSection(val title: StringResource, val items: List<SettingsItem>)

private sealed interface SettingsItem {
    data class Nav(
        val title: StringResource,
        val description: StringResource? = null,
        val icon: DrawableResource? = null,
        val intent: SettingsIntent
    ) : SettingsItem

    data class Value(val title: StringResource, val value: String, val symbol: String, val intent: SettingsIntent) :
        SettingsItem

    data class DistanceUnitChoice(
        val title: StringResource,
        val description: StringResource,
        val selected: DistanceUnit
    ) : SettingsItem
}

@Composable
fun SettingsScreen(component: SettingsComponent, modifier: Modifier = Modifier) {
    val state by component.state.subscribeAsState()
    val context = LocalContext.current

    ObserveAsEvents(component.events) { event ->
        when (event) {
            is SettingsEvent.SaveFailed -> {
                Toast.makeText(context, getString(event.error.toUiText()), Toast.LENGTH_SHORT).show()
            }
        }
    }

    SettingsContent(
        state = state,
        onIntent = component::accept,
        modifier = modifier
    )
}

@Composable
internal fun SettingsContent(state: SettingsState, onIntent: (SettingsIntent) -> Unit, modifier: Modifier = Modifier) {
    val spacing = LocalSpacing.current
    val formatSettings = LocalFormatSettings.current
    val currencyValue = currencyOptionLabel(formatSettings.currency)
    val sections = listOf(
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
        ),
        SettingsSection(
            title = Res.string.settings_section_values,
            items = listOf(
                SettingsItem.Value(
                    title = Res.string.settings_currency,
                    value = currencyValue,
                    symbol = formatSettings.currency.symbol,
                    intent = SettingsIntent.CurrencyClicked
                ),
                SettingsItem.DistanceUnitChoice(
                    title = Res.string.settings_distance_unit,
                    description = Res.string.settings_distance_unit_description,
                    selected = formatSettings.distanceUnit
                )
            )
        )
    )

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

    if (state.isCurrencyDialogVisible) {
        CurrencyPickerDialog(
            selected = formatSettings.currency,
            onSelect = { onIntent(SettingsIntent.CurrencySelected(it)) },
            onDismiss = { onIntent(SettingsIntent.CurrencyDialogDismissed) }
        )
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

    is SettingsItem.Value -> CmNavRow(
        onClick = { onIntent(item.intent) },
        shapes = shapes,
        showChevron = false,
        leadingContent = {
            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                Text(item.symbol, style = MaterialTheme.typography.titleMedium)
            }
        },
        supportingContent = { Text(item.value) }
    ) {
        Text(stringResource(item.title))
    }

    is SettingsItem.DistanceUnitChoice -> CmChoiceRow(
        title = stringResource(item.title),
        description = stringResource(item.description),
        options = DistanceUnit.entries,
        selected = item.selected,
        onSelect = { onIntent(SettingsIntent.DistanceUnitSelected(it)) },
        optionLabel = { stringResource(it.labelRes()) },
        shapes = shapes
    )
}

@Composable
private fun CurrencyPickerDialog(selected: Currency, onSelect: (Currency) -> Unit, onDismiss: () -> Unit) {
    val spacing = LocalSpacing.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.settings_currency_dialog_title)) },
        text = {
            Column(modifier = Modifier.selectableGroup()) {
                Currency.entries.forEach { currency ->
                    val isSelected = currency == selected
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .selectable(
                                selected = isSelected,
                                onClick = { onSelect(currency) },
                                role = Role.RadioButton
                            )
                            .padding(horizontal = spacing.xs, vertical = spacing.sm)
                    ) {
                        RadioButton(
                            selected = isSelected,
                            onClick = null
                        )
                        Spacer(Modifier.width(spacing.sm))
                        Text(
                            text = currencyOptionLabel(currency),
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.cancel))
            }
        }
    )
}

@Composable
private fun currencyOptionLabel(currency: Currency): String = stringResource(
    Res.string.currency_option,
    stringResource(currency.labelRes()),
    currency.symbol
)

private fun Currency.labelRes(): StringResource = when (this) {
    Currency.RUB -> Res.string.currency_rub
    Currency.USD -> Res.string.currency_usd
    Currency.EUR -> Res.string.currency_eur
    Currency.UAH -> Res.string.currency_uah
}

private fun DistanceUnit.labelRes(): StringResource = when (this) {
    DistanceUnit.KILOMETERS -> Res.string.distance_unit_km
    DistanceUnit.MILES -> Res.string.distance_unit_mi
}

@Preview(showBackground = true)
@Composable
private fun SettingsContentPreview() {
    AppTheme {
        SettingsContent(state = SettingsState(), onIntent = {})
    }
}

@Preview(showBackground = true)
@Composable
private fun SettingsContentCurrencyDialogPreview() {
    AppTheme {
        CompositionLocalProvider(LocalFormatSettings provides FormatSettings(currency = Currency.USD)) {
            SettingsContent(
                state = SettingsState(isCurrencyDialogVisible = true),
                onIntent = {}
            )
        }
    }
}
