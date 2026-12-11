package ru.haykor.carmanager.core.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import ru.haykor.carmanager.Res
import ru.haykor.carmanager.build
import ru.haykor.carmanager.core.designsystem.CmNavRow
import ru.haykor.carmanager.core.domain.model.ServiceRecordDetails
import ru.haykor.carmanager.selection_select_record

@Composable
fun ServiceRecordRow(
    record: ServiceRecordDetails,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shapes: ListItemShapes = ListItemDefaults.shapes()
) {
    CmNavRow(
        onClick = onClick,
        modifier = modifier,
        shapes = shapes,
        leadingContent = { ServiceAvatar(selected = false) },
        supportingContent = { ServiceRecordSupportingContent(record) },
        trailingContent = serviceRecordTrailingContent(record)
    ) {
        ServiceRecordTitle(record)
    }
}

@Composable
fun ServiceRecordRow(
    record: ServiceRecordDetails,
    selected: Boolean,
    isSelectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    shapes: ListItemShapes = ListItemDefaults.shapes()
) {
    val avatar = remember {
        movableContentOf<Boolean> { isSelected ->
            ServiceAvatar(selected = isSelected)
        }
    }
    val selectLabel = stringResource(Res.string.selection_select_record)

    if (isSelectionMode) {
        CmNavRow(
            selected = selected,
            onClick = onClick,
            onLongClick = onLongClick.takeUnless { selected },
            onLongClickLabel = selectLabel.takeUnless { selected },
            showChevron = false,
            modifier = modifier,
            shapes = shapes,
            leadingContent = { avatar(selected) },
            supportingContent = { ServiceRecordSupportingContent(record) },
            trailingContent = serviceRecordTrailingContent(record)
        ) {
            ServiceRecordTitle(record)
        }
    } else {
        CmNavRow(
            onClick = onClick,
            onLongClick = onLongClick,
            onLongClickLabel = selectLabel,
            showChevron = true,
            modifier = modifier,
            shapes = shapes,
            leadingContent = { avatar(false) },
            supportingContent = { ServiceRecordSupportingContent(record) },
            trailingContent = serviceRecordTrailingContent(record)
        ) {
            ServiceRecordTitle(record)
        }
    }
}

@Composable
private fun ServiceRecordTitle(record: ServiceRecordDetails) {
    Text(record.category.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun ServiceRecordSupportingContent(record: ServiceRecordDetails) {
    val formatSettings = LocalFormatSettings.current
    val mileage = stringResource(formatSettings.distanceUnit.mileageRes(), formatNumber(record.record.atMileage))
    val date = formatDate(record.record.date)
    val note = record.record.note?.takeIf { it.isNotBlank() }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("$date · $mileage")
        if (note != null) Text(note, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun serviceRecordTrailingContent(record: ServiceRecordDetails): (@Composable () -> Unit)? {
    val currency = LocalFormatSettings.current.currency
    return record.record.price?.let { price ->
        {
            Text(
                formatPrice(price, currency),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ServiceAvatar(selected: Boolean, modifier: Modifier = Modifier) {
    CmFlippableAvatar(
        selected = selected,
        icon = Res.drawable.build,
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
        label = "ServiceAvatarFlip",
        modifier = modifier
    )
}
