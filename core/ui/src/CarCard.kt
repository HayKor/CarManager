package ru.haykor.carmanager.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import ru.haykor.carmanager.Res
import ru.haykor.carmanager.core.designsystem.CmNavRow
import ru.haykor.carmanager.core.designsystem.LicensePlate
import ru.haykor.carmanager.core.designsystem.LocalSpacing
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.PlateCountry
import ru.haykor.carmanager.core.domain.model.Car
import ru.haykor.carmanager.core.domain.model.DistanceUnit
import ru.haykor.carmanager.core.domain.model.ReminderLevel
import ru.haykor.carmanager.core.ui.theme.AppTheme
import ru.haykor.carmanager.core.ui.theme.reminderLevelColors
import ru.haykor.carmanager.directions_car
import ru.haykor.carmanager.garage_reminder_overdue
import ru.haykor.carmanager.garage_reminder_soon
import ru.haykor.carmanager.reminder_warning

@Composable
fun CarCard(
    car: Car,
    distanceUnit: DistanceUnit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shapes: ListItemShapes = ListItemDefaults.shapes(),
    reminderLevel: ReminderLevel? = null
) {
    val spacing = LocalSpacing.current
    CmNavRow(
        onClick = onClick,
        modifier = modifier,
        shapes = shapes,
        leadingContent = { CarAvatar(reminderLevel) },
        supportingContent = {
            Column {
                Text(stringResource(distanceUnit.mileageRes(), formatNumber(car.mileage)))
                car.plate?.let {
                    Spacer(Modifier.height(spacing.xs))
                    LicensePlate(plate = it)
                }
            }
        }
    ) {
        Text(
            text = car.title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CarAvatar(reminderLevel: ReminderLevel?) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .background(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.shapes.large),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painterResource(Res.drawable.directions_car),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer
        )
        CarReminderBadge(reminderLevel, modifier = Modifier.align(Alignment.TopEnd))
    }
}

@Composable
private fun CarReminderBadge(level: ReminderLevel?, modifier: Modifier = Modifier) {
    val colors = reminderLevelColors(level) ?: return
    val isOverdue = level == ReminderLevel.OVERDUE
    val description = stringResource(
        if (isOverdue) Res.string.garage_reminder_overdue else Res.string.garage_reminder_soon
    )
    Box(
        modifier = modifier
            .size(16.dp)
            .background(colors.container, CircleShape)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        if (isOverdue) {
            Icon(
                painterResource(Res.drawable.reminder_warning),
                contentDescription = null,
                tint = colors.content,
                modifier = Modifier.size(12.dp)
            )
        }
    }
}

// region preview
private val previewCar = Car(
    id = CarId.random(),
    brand = "Nissan",
    model = "Qashqai",
    year = 2010,
    note = "My family car",
    vin = "SJNFAAJ10U1234567",
    plateCountry = PlateCountry.RU,
    plate = "С123ОМ77",
    mileage = 128_400,
    photoUri = null,
    createdAt = 0L,
    updatedAt = 0L
)

@Preview(showBackground = true)
@Composable
private fun CarCardPreview() = AppTheme {
    CarCard(
        car = previewCar,
        distanceUnit = DistanceUnit.DEFAULT,
        onClick = {}
    )
}
