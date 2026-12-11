package ru.haykor.carmanager.core.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import ru.haykor.carmanager.Res
import ru.haykor.carmanager.core.designsystem.CmDatePickerField
import ru.haykor.carmanager.core.designsystem.CmExpandableSection
import ru.haykor.carmanager.core.designsystem.CmKeyboardOptions
import ru.haykor.carmanager.core.designsystem.FormTextField
import ru.haykor.carmanager.core.designsystem.digitsOnly
import ru.haykor.carmanager.service_editor_next_due_date
import ru.haykor.carmanager.service_editor_next_due_reset
import ru.haykor.carmanager.service_editor_next_due_summary

/** Expandable next-due override panel shared by service record and bundle item editors. */
@Composable
fun NextDuePanel(
    kmText: String,
    date: Long?,
    fallbackDate: Long,
    expanded: Boolean,
    canReset: Boolean,
    kmError: String?,
    enabled: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onKmChange: (String) -> Unit,
    onKmBlur: () -> Unit,
    onDatePicked: (Long) -> Unit,
    onResetClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val distanceUnit = LocalFormatSettings.current.distanceUnit
    val summary = listOfNotNull(
        kmText.toLongOrNull()?.let { stringResource(distanceUnit.mileageRes(), formatNumber(it)) },
        date?.let { formatShortDate(it) }
    ).joinToString(" / ")

    CmExpandableSection(
        summary = stringResource(Res.string.service_editor_next_due_summary, summary),
        expanded = expanded,
        onExpandedChange = onExpandedChange,
        modifier = modifier
    ) {
        FormTextField(
            value = kmText,
            onValueChange = { onKmChange(it.digitsOnly()) },
            onFocusLost = {
                if (expanded) {
                    onKmBlur()
                }
            },
            label = stringResource(distanceUnit.nextDueLabelRes()),
            error = kmError,
            suffix = stringResource(distanceUnit.unitRes()),
            enabled = enabled,
            keyboardOptions = CmKeyboardOptions.Number,
            modifier = Modifier.fillMaxWidth()
        )
        CmDatePickerField(
            date = date ?: fallbackDate,
            enabled = enabled,
            label = stringResource(Res.string.service_editor_next_due_date),
            onDatePicked = onDatePicked
        )
        TextButton(
            onClick = onResetClick,
            enabled = enabled && canReset
        ) {
            Text(stringResource(Res.string.service_editor_next_due_reset))
        }
    }
}
