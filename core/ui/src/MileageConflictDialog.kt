package ru.haykor.carmanager.core.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import ru.haykor.carmanager.Res
import ru.haykor.carmanager.cancel
import ru.haykor.carmanager.keep
import ru.haykor.carmanager.mileage_conflict_text
import ru.haykor.carmanager.mileage_conflict_title
import ru.haykor.carmanager.update

/** Confirmation shown when saving a service mileage lower than the car's current mileage. */
@Composable
fun MileageConflictDialog(
    carMileage: Long,
    recordMileage: Long,
    onConfirmUpdate: () -> Unit,
    onConfirmKeep: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(Res.string.mileage_conflict_title))
        },
        text = {
            Text(
                stringResource(
                    Res.string.mileage_conflict_text,
                    formatNumber(carMileage),
                    formatNumber(recordMileage)
                )
            )
        },
        confirmButton = {
            Row {
                TextButton(onClick = onConfirmKeep) {
                    Text(stringResource(Res.string.keep), color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onConfirmUpdate) {
                    Text(stringResource(Res.string.update), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.cancel))
            }
        },
        modifier = modifier
    )
}
