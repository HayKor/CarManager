package ru.haykor.carmanager.core.designsystem

import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus

/**
 * Adaptive date range picker dialog.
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
    val pickerState = rememberDateRangePickerState(
        initialSelectedStartDateMillis = initialStartMillis?.toPickerDateMillis(),
        initialSelectedEndDateMillis = initialEndMillis?.toPickerDateMillis()
    )
    val start = pickerState.selectedStartDateMillis
    val end = pickerState.selectedEndDateMillis

    CmCalendarDialog(
        confirmLabel = confirmLabel,
        dismissLabel = dismissLabel,
        confirmEnabled = start != null && end != null,
        onConfirm = {
            if (start != null && end != null) {
                onConfirm(start.fromPickerDateMillis(), end.fromPickerDateEndMillis())
            }
        },
        onDismiss = onDismiss
    ) { modifier ->
        DateRangePicker(state = pickerState, modifier = modifier, showModeToggle = false)
    }
}

private fun Long.fromPickerDateEndMillis(): Long = pickerCalendarDate()
    .plus(1, DateTimeUnit.DAY)
    .atStartOfDayIn(TimeZone.currentSystemDefault())
    .toEpochMilliseconds() - 1
