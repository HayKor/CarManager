package ru.haykor.carmanager.core.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import ru.haykor.carmanager.Res
import ru.haykor.carmanager.core.designsystem.CmSectionHeader
import ru.haykor.carmanager.core.designsystem.cmSegmentedShape
import ru.haykor.carmanager.core.domain.model.Car
import ru.haykor.carmanager.service_editor_section_car

/** Read-only car summary section displayed at the top of service and bundle editors. */
@Composable
fun CarContextSection(car: Car, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        CmSectionHeader(stringResource(Res.string.service_editor_section_car))
        CarCard(
            car = car,
            onClick = {},
            shapes = cmSegmentedShape(0, 1)
        )
    }
}
