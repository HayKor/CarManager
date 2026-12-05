package ru.haykor.carmanager.core.designsystem

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable

/** [onConfirm] receives the start of the selected day in the device's local time zone. */
@Composable
fun CmDatePickerDialog(
    initialDateMillis: Long,
    confirmLabel: String,
    dismissLabel: String,
    onConfirm: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialDateMillis.toPickerDateMillis())
    val selectedDate = pickerState.selectedDateMillis

    CmCalendarDialog(
        confirmLabel = confirmLabel,
        dismissLabel = dismissLabel,
        confirmEnabled = selectedDate != null,
        onConfirm = { selectedDate?.let { onConfirm(it.fromPickerDateMillis()) } },
        onDismiss = onDismiss
    ) { modifier ->
        DatePicker(state = pickerState, modifier = modifier.verticalScroll(rememberScrollState()))
    }
}
