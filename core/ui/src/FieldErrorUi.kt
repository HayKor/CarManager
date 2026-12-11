package ru.haykor.carmanager.core.ui

import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.stringResource
import ru.haykor.carmanager.Res
import ru.haykor.carmanager.core.domain.model.MileageOutOfSequence
import ru.haykor.carmanager.error_mileage_invalid

/** Formats a [MileageOutOfSequence] validation error using the active distance unit and locale. */
@Composable
fun MileageOutOfSequence.toUiMessage(): String {
    val distanceUnit = LocalFormatSettings.current.distanceUnit
    return when {
        min != null && max != null ->
            stringResource(distanceUnit.mileageBetweenErrorRes(), formatNumber(min!!), formatNumber(max!!))

        min != null -> stringResource(distanceUnit.mileageMinErrorRes(), formatNumber(min!!))

        max != null -> stringResource(distanceUnit.mileageMaxErrorRes(), formatNumber(max!!))

        else -> stringResource(Res.string.error_mileage_invalid)
    }
}
