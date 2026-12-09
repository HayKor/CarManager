package ru.haykor.carmanager.feature.reminders.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import org.jetbrains.compose.resources.stringResource
import ru.haykor.carmanager.Res
import ru.haykor.carmanager.cancel
import ru.haykor.carmanager.core.designsystem.FormTextField
import ru.haykor.carmanager.core.designsystem.LocalSpacing
import ru.haykor.carmanager.core.ui.LocalFormatSettings
import ru.haykor.carmanager.core.ui.reminderEditorLabelRes
import ru.haykor.carmanager.core.ui.unitRes
import ru.haykor.carmanager.reminder_editor_months
import ru.haykor.carmanager.save
import ru.haykor.carmanager.unit_months

/**
 * Shared reminder interval editor. UI-only state: the caller owns the values,
 * error text and saving flag so the dialog works for settings and car overrides.
 */
@Composable
fun ReminderRuleDialog(
    title: String,
    intervalKm: String,
    intervalMonths: String,
    error: String?,
    isSaving: Boolean,
    onIntervalKmChange: (String) -> Unit,
    onIntervalMonthsChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    fieldsEnabled: Boolean = true,
    header: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val spacing = LocalSpacing.current
    val distanceUnit = LocalFormatSettings.current.distanceUnit

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                header?.invoke()
                FormTextField(
                    value = intervalKm,
                    onValueChange = onIntervalKmChange,
                    onFocusLost = {},
                    label = stringResource(distanceUnit.reminderEditorLabelRes()),
                    error = error,
                    suffix = stringResource(distanceUnit.unitRes()),
                    enabled = !isSaving && fieldsEnabled,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                FormTextField(
                    value = intervalMonths,
                    onValueChange = onIntervalMonthsChange,
                    onFocusLost = {},
                    label = stringResource(Res.string.reminder_editor_months),
                    suffix = stringResource(Res.string.unit_months),
                    enabled = !isSaving && fieldsEnabled,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onSave, enabled = !isSaving) {
                Text(stringResource(Res.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) {
                Text(stringResource(Res.string.cancel))
            }
        },
        modifier = modifier
    )
}
