package ru.haykor.carmanager.core.designsystem

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * Full-width date range picker dialog that never exceeds the screen width.
 *
 * The returned millis are normalized to inclusive local days: [onConfirm] receives the start of
 * the first selected day and the end of the last selected day.
 */
@Composable
fun CmDateRangePickerDialog(
    initialStartMillis: Long?,
    initialEndMillis: Long?,
    confirmLabel: String,
    dismissLabel: String,
    onConfirm: (startMillis: Long, endMillis: Long) -> Unit,
    onDismiss: () -> Unit
) {
    val spacing = LocalSpacing.current
    val pickerState = rememberDateRangePickerState(
        initialSelectedStartDateMillis = initialStartMillis?.toPickerDateMillis(),
        initialSelectedEndDateMillis = initialEndMillis?.toPickerDateMillis()
    )
    val start = pickerState.selectedStartDateMillis
    val end = pickerState.selectedEndDateMillis

    BasicAlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            // DatePickerDialog forces requiredWidth(360.dp); constrain the range picker to the
            // actual screen instead so it never overflows on narrow devices.
            val dialogWidth = if (maxWidth > 360.dp) 360.dp else maxWidth
            val dialogHeight = if (maxHeight > 560.dp) 560.dp else maxHeight

            Surface(
                modifier = Modifier
                    .width(dialogWidth)
                    .height(dialogHeight),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 3.dp
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    DateRangePicker(
                        state = pickerState,
                        modifier = Modifier.weight(1f),
                        showModeToggle = false
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = spacing.xs, end = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs, Alignment.End)
                    ) {
                        TextButton(onClick = onDismiss) {
                            Text(dismissLabel)
                        }
                        TextButton(
                            onClick = {
                                if (start != null && end != null) {
                                    onConfirm(
                                        start.fromPickerDateMillis(),
                                        end.fromPickerDateEndMillis()
                                    )
                                }
                            },
                            enabled = start != null && end != null
                        ) {
                            Text(confirmLabel)
                        }
                    }
                }
            }
        }
    }
}

private fun Long.toPickerDateMillis(): Long = Instant.fromEpochMilliseconds(this)
    .toLocalDateTime(TimeZone.currentSystemDefault())
    .date
    .atStartOfDayIn(TimeZone.UTC)
    .toEpochMilliseconds()

private fun Long.fromPickerDateMillis(): Long = Instant.fromEpochMilliseconds(this)
    .toLocalDateTime(TimeZone.UTC)
    .date
    .atStartOfDayIn(TimeZone.currentSystemDefault())
    .toEpochMilliseconds()

private fun Long.fromPickerDateEndMillis(): Long {
    val date = Instant.fromEpochMilliseconds(this)
        .toLocalDateTime(TimeZone.UTC)
        .date
    return date.plus(1, DateTimeUnit.DAY)
        .atStartOfDayIn(TimeZone.currentSystemDefault())
        .toEpochMilliseconds() - 1
}
