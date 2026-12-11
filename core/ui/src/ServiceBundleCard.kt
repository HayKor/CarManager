package ru.haykor.carmanager.core.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import ru.haykor.carmanager.*
import ru.haykor.carmanager.core.designsystem.LocalSpacing
import ru.haykor.carmanager.core.designsystem.cmSegmentedShape
import ru.haykor.carmanager.core.domain.AttachmentId
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceBundleId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.model.*
import ru.haykor.carmanager.core.ui.theme.AppTheme

@Composable
fun ServiceBundleCard(
    bundle: ServiceBundleDetails,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shapes: ListItemShapes = ListItemDefaults.shapes()
) {
    ServiceBundleCardImpl(
        bundle = bundle,
        selected = false,
        isSelectionMode = false,
        onClick = onClick,
        onLongClick = null,
        shapes = shapes,
        modifier = modifier
    )
}

@Composable
fun ServiceBundleCard(
    bundle: ServiceBundleDetails,
    selected: Boolean,
    isSelectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    shapes: ListItemShapes = ListItemDefaults.shapes()
) {
    ServiceBundleCardImpl(
        bundle = bundle,
        selected = selected,
        isSelectionMode = isSelectionMode,
        onClick = onClick,
        onLongClick = onLongClick,
        shapes = shapes,
        modifier = modifier
    )
}

@Composable
private fun ServiceBundleCardImpl(
    bundle: ServiceBundleDetails,
    selected: Boolean,
    isSelectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    shapes: ListItemShapes,
    modifier: Modifier = Modifier
) {
    var expanded by remember(bundle.bundle.id) { mutableStateOf(false) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "BundleChevronRotation"
    )
    val avatar = remember {
        movableContentOf<Boolean> { isSelected ->
            BundleAvatar(selected = isSelected)
        }
    }
    val selectLabel = stringResource(Res.string.selection_select_item)

    if (isSelectionMode) {
        SegmentedListItem(
            checked = selected,
            onCheckedChange = { onClick() },
            shapes = shapes,
            colors = bundleCardColors(),
            verticalAlignment = Alignment.CenterVertically,
            onLongClick = onLongClick?.takeUnless { selected },
            onLongClickLabel = selectLabel.takeUnless { selected },
            modifier = modifier.fillMaxWidth()
        ) {
            BundleCardBody(
                bundle = bundle,
                selected = selected,
                isSelectionMode = true,
                expanded = expanded,
                chevronRotation = chevronRotation,
                onToggleExpand = { expanded = !expanded },
                avatar = avatar
            )
        }
    } else {
        SegmentedListItem(
            onClick = onClick,
            shapes = shapes,
            colors = bundleCardColors(),
            verticalAlignment = Alignment.CenterVertically,
            onLongClick = onLongClick,
            onLongClickLabel = selectLabel.takeIf { onLongClick != null },
            modifier = modifier.fillMaxWidth()
        ) {
            BundleCardBody(
                bundle = bundle,
                selected = false,
                isSelectionMode = false,
                expanded = expanded,
                chevronRotation = chevronRotation,
                onToggleExpand = { expanded = !expanded },
                avatar = avatar
            )
        }
    }
}

@Composable
private fun bundleCardColors(): ListItemColors = ListItemDefaults.segmentedColors(
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
)

@Composable
private fun BundleCardBody(
    bundle: ServiceBundleDetails,
    selected: Boolean,
    isSelectionMode: Boolean,
    expanded: Boolean,
    chevronRotation: Float,
    onToggleExpand: () -> Unit,
    avatar: @Composable (Boolean) -> Unit
) {
    val spacing = LocalSpacing.current
    val formatSettings = LocalFormatSettings.current

    val displayTitle = bundle.bundle.title?.takeIf { it.isNotBlank() }
        ?: bundle.items.map { it.category.name }.distinct().joinToString(", ")
            .ifBlank { stringResource(Res.string.bundle_default_title) }
    val date = formatDate(bundle.bundle.date)
    val mileage = stringResource(formatSettings.distanceUnit.mileageRes(), formatNumber(bundle.bundle.atMileage))
    val itemCountLabel = pluralStringResource(Res.plurals.bundle_items_count, bundle.items.size, bundle.items.size)
    val metadataParts = buildList {
        add("$date · $mileage")
        add(itemCountLabel)
        if (bundle.attachments.isNotEmpty()) {
            add(stringResource(Res.string.attachments_count, bundle.attachments.size))
        }
    }.joinToString(" · ")

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            avatar(if (isSelectionMode) selected else false)

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = metadataParts,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                bundle.bundle.note?.takeIf { it.isNotBlank() }?.let { note ->
                    Text(
                        text = note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(spacing.xxs)
            ) {
                bundle.totalPrice?.let { price ->
                    Text(
                        text = formatPrice(price, formatSettings.currency),
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1
                    )
                }
                if (!isSelectionMode && bundle.items.isNotEmpty()) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(MaterialTheme.shapes.small)
                            .clickable(role = Role.Button, onClick = onToggleExpand)
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.keyboard_arrow_right),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.graphicsLayer { rotationZ = chevronRotation }
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = expanded && !isSelectionMode && bundle.items.isNotEmpty(),
            enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
            exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = spacing.sm, start = 60.dp),
                verticalArrangement = Arrangement.spacedBy(spacing.xxs)
            ) {
                bundle.items.forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(horizontal = spacing.sm, vertical = spacing.xs),
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.category.name,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            item.record.note?.takeIf { it.isNotBlank() }?.let { note ->
                                Text(
                                    text = note,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        item.record.price?.let { itemPrice ->
                            Text(
                                text = formatPrice(itemPrice, formatSettings.currency),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BundleAvatar(selected: Boolean, modifier: Modifier = Modifier) {
    val rotationState = animateFloatAsState(
        targetValue = if (selected) 180f else 0f,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "BundleAvatarFlip"
    )
    val showCheckmark by remember { derivedStateOf { rotationState.value > 90f } }
    val backgroundColor = if (showCheckmark) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.tertiaryContainer
    }

    Box(
        modifier = modifier
            .size(48.dp)
            .graphicsLayer {
                rotationY = rotationState.value
                cameraDistance = 12f * density
            }
            .clip(MaterialTheme.shapes.large)
            .background(backgroundColor),
        contentAlignment = Alignment.Center
    ) {
        if (showCheckmark) {
            Icon(
                painter = painterResource(Res.drawable.check),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.graphicsLayer { rotationY = 180f }
            )
        } else {
            Icon(
                painter = painterResource(Res.drawable.layers),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onTertiaryContainer
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ServiceBundleCardPreview() = AppTheme {
    val carId = CarId("car-1")
    val bundleId = ServiceBundleId("bundle-1")
    Surface(modifier = Modifier.padding(16.dp)) {
        ServiceBundleCard(
            bundle = ServiceBundleDetails(
                bundle = ServiceBundle(
                    id = bundleId,
                    carId = carId,
                    title = "60,000 km TO",
                    date = 0L,
                    atMileage = 60_000,
                    note = "Dealer visit",
                    totalPriceOverride = 15_000,
                    createdAt = 0L,
                    updatedAt = 0L
                ),
                items = listOf(
                    ServiceRecordDetails(
                        record = ServiceRecord(
                            id = ServiceRecordId("r1"),
                            carId = carId,
                            atMileage = 60_000,
                            price = 5_000,
                            categoryId = ServiceCategoryId("c1"),
                            note = "Synthetic 5W-30",
                            date = 0L,
                            createdAt = 0L,
                            updatedAt = 0L,
                            bundleId = bundleId
                        ),
                        category = ServiceCategory(ServiceCategoryId("c1"), "Oil Change")
                    ),
                    ServiceRecordDetails(
                        record = ServiceRecord(
                            id = ServiceRecordId("r2"),
                            carId = carId,
                            atMileage = 60_000,
                            price = null,
                            categoryId = ServiceCategoryId("c2"),
                            note = null,
                            date = 0L,
                            createdAt = 1L,
                            updatedAt = 1L,
                            bundleId = bundleId
                        ),
                        category = ServiceCategory(ServiceCategoryId("c2"), "Brake Service")
                    )
                ),
                attachments = listOf(
                    Attachment(
                        id = AttachmentId("a1"),
                        kind = AttachmentKind.PDF,
                        mimeType = "application/pdf",
                        displayName = "invoice.pdf",
                        sizeBytes = 2048L,
                        relativePath = "attachments/invoice.pdf",
                        sortOrder = 0,
                        createdAt = 0L
                    )
                )
            ),
            onClick = {},
            shapes = cmSegmentedShape(0, 1)
        )
    }
}
