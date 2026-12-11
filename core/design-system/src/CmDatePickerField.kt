package ru.haykor.carmanager.core.designsystem

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import ru.haykor.carmanager.Res
import ru.haykor.carmanager.calendar_month
import ru.haykor.carmanager.cancel
import ru.haykor.carmanager.confirm
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Read-only date field that opens [CmDatePickerDialog] on tap or trailing icon click. */
@Composable
fun CmDatePickerField(
    date: Long,
    label: String,
    onDatePicked: (Long) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    var showDatePicker by remember { mutableStateOf(false) }
    val locale = Locale.getDefault()
    val zone = TimeZone.getDefault()
    val formattedDate = remember(date, locale, zone) {
        DateFormat.getDateInstance(DateFormat.MEDIUM, locale).apply { timeZone = zone }.format(Date(date))
    }

    OutlinedTextField(
        value = formattedDate,
        onValueChange = {},
        readOnly = true,
        singleLine = true,
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        label = { Text(label) },
        trailingIcon = {
            IconButton(onClick = { showDatePicker = true }, enabled = enabled) {
                Icon(
                    painter = painterResource(Res.drawable.calendar_month),
                    contentDescription = label
                )
            }
        },
        modifier = modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { showDatePicker = true }
    )

    if (showDatePicker) {
        CmDatePickerDialog(
            initialDateMillis = date,
            confirmLabel = stringResource(Res.string.confirm),
            dismissLabel = stringResource(Res.string.cancel),
            onConfirm = {
                onDatePicked(it)
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false }
        )
    }
}
