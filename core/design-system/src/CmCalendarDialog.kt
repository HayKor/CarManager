package ru.haykor.carmanager.core.designsystem

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

private val CalendarWidth = 360.dp

@Composable
internal fun CmCalendarDialog(
    confirmLabel: String,
    dismissLabel: String,
    confirmEnabled: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    picker: @Composable (Modifier) -> Unit
) {
    val spacing = LocalSpacing.current
    BasicAlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(Modifier.widthIn(max = CalendarWidth).fillMaxWidth()) {
            // Material's range highlight assumes the standard 360 dp grid. On narrow screens,
            // fit that grid without clipping its last column or scaling the dialog actions.
            val density = LocalDensity.current
            val scale = maxWidth / CalendarWidth
            val pickerDensity = remember(density, scale) {
                if (scale < 1f) Density(density.density * scale, density.fontScale) else density
            }
            Surface(
                modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 3.dp
            ) {
                Column {
                    CompositionLocalProvider(LocalDensity provides pickerDensity) {
                        picker(Modifier.weight(1f, fill = false))
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = spacing.xs, end = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs, Alignment.End)
                    ) {
                        TextButton(onClick = onDismiss) {
                            Text(dismissLabel)
                        }
                        TextButton(onClick = onConfirm, enabled = confirmEnabled) {
                            Text(confirmLabel)
                        }
                    }
                }
            }
        }
    }
}

// Material pickers represent calendar days as midnight UTC, independent of the device zone.
internal fun Long.toPickerDateMillis(): Long = Instant.fromEpochMilliseconds(this)
    .toLocalDateTime(TimeZone.currentSystemDefault())
    .date
    .atStartOfDayIn(TimeZone.UTC)
    .toEpochMilliseconds()

internal fun Long.pickerCalendarDate(): LocalDate = Instant.fromEpochMilliseconds(this)
    .toLocalDateTime(TimeZone.UTC)
    .date

internal fun Long.fromPickerDateMillis(): Long = pickerCalendarDate()
    .atStartOfDayIn(TimeZone.currentSystemDefault())
    .toEpochMilliseconds()
