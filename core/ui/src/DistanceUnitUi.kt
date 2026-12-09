package ru.haykor.carmanager.core.ui

import org.jetbrains.compose.resources.StringResource
import ru.haykor.carmanager.Res
import ru.haykor.carmanager.core.domain.model.DistanceUnit
import ru.haykor.carmanager.error_invalid_mileage
import ru.haykor.carmanager.error_invalid_mileage_mi
import ru.haykor.carmanager.error_mileage_between
import ru.haykor.carmanager.error_mileage_between_mi
import ru.haykor.carmanager.error_mileage_max
import ru.haykor.carmanager.error_mileage_max_mi
import ru.haykor.carmanager.error_mileage_min
import ru.haykor.carmanager.error_mileage_min_mi
import ru.haykor.carmanager.mileage_km
import ru.haykor.carmanager.mileage_mi
import ru.haykor.carmanager.reminder_editor_km
import ru.haykor.carmanager.reminder_editor_mi
import ru.haykor.carmanager.reminders_km_left
import ru.haykor.carmanager.reminders_km_overdue
import ru.haykor.carmanager.reminders_mi_left
import ru.haykor.carmanager.reminders_mi_overdue
import ru.haykor.carmanager.service_editor_next_due_km
import ru.haykor.carmanager.service_editor_next_due_mi
import ru.haykor.carmanager.settings_interval_km
import ru.haykor.carmanager.settings_interval_mi
import ru.haykor.carmanager.unit_km
import ru.haykor.carmanager.unit_mi

fun DistanceUnit.unitRes(): StringResource = when (this) {
    DistanceUnit.KILOMETERS -> Res.string.unit_km
    DistanceUnit.MILES -> Res.string.unit_mi
}

fun DistanceUnit.mileageRes(): StringResource = when (this) {
    DistanceUnit.KILOMETERS -> Res.string.mileage_km
    DistanceUnit.MILES -> Res.string.mileage_mi
}

fun DistanceUnit.invalidMileageErrorRes(): StringResource = when (this) {
    DistanceUnit.KILOMETERS -> Res.string.error_invalid_mileage
    DistanceUnit.MILES -> Res.string.error_invalid_mileage_mi
}

fun DistanceUnit.reminderLeftRes(): StringResource = when (this) {
    DistanceUnit.KILOMETERS -> Res.string.reminders_km_left
    DistanceUnit.MILES -> Res.string.reminders_mi_left
}

fun DistanceUnit.reminderOverdueRes(): StringResource = when (this) {
    DistanceUnit.KILOMETERS -> Res.string.reminders_km_overdue
    DistanceUnit.MILES -> Res.string.reminders_mi_overdue
}

fun DistanceUnit.intervalRes(): StringResource = when (this) {
    DistanceUnit.KILOMETERS -> Res.string.settings_interval_km
    DistanceUnit.MILES -> Res.string.settings_interval_mi
}

fun DistanceUnit.reminderEditorLabelRes(): StringResource = when (this) {
    DistanceUnit.KILOMETERS -> Res.string.reminder_editor_km
    DistanceUnit.MILES -> Res.string.reminder_editor_mi
}

fun DistanceUnit.nextDueLabelRes(): StringResource = when (this) {
    DistanceUnit.KILOMETERS -> Res.string.service_editor_next_due_km
    DistanceUnit.MILES -> Res.string.service_editor_next_due_mi
}

fun DistanceUnit.mileageBetweenErrorRes(): StringResource = when (this) {
    DistanceUnit.KILOMETERS -> Res.string.error_mileage_between
    DistanceUnit.MILES -> Res.string.error_mileage_between_mi
}

fun DistanceUnit.mileageMinErrorRes(): StringResource = when (this) {
    DistanceUnit.KILOMETERS -> Res.string.error_mileage_min
    DistanceUnit.MILES -> Res.string.error_mileage_min_mi
}

fun DistanceUnit.mileageMaxErrorRes(): StringResource = when (this) {
    DistanceUnit.KILOMETERS -> Res.string.error_mileage_max
    DistanceUnit.MILES -> Res.string.error_mileage_max_mi
}
