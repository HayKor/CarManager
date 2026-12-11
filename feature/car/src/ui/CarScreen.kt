package ru.haykor.carmanager.feature.car.ui

import android.content.res.Configuration
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import ru.haykor.carmanager.*
import ru.haykor.carmanager.core.designsystem.CmNavRow
import ru.haykor.carmanager.core.designsystem.CmSectionHeader
import ru.haykor.carmanager.core.designsystem.CmSegmentedColumn
import ru.haykor.carmanager.core.designsystem.CmSegmentedGap
import ru.haykor.carmanager.core.designsystem.FormTextField
import ru.haykor.carmanager.core.designsystem.LicensePlate
import ru.haykor.carmanager.core.designsystem.LocalSpacing
import ru.haykor.carmanager.core.designsystem.cmAnimateItem
import ru.haykor.carmanager.core.designsystem.cmSegmentShape
import ru.haykor.carmanager.core.designsystem.cmSegmentedShape
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.PlateCountry
import ru.haykor.carmanager.core.domain.ServiceBundleId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.model.Car
import ru.haykor.carmanager.core.domain.model.ReminderLevel
import ru.haykor.carmanager.core.domain.model.ReminderRule
import ru.haykor.carmanager.core.domain.model.ReminderStatus
import ru.haykor.carmanager.core.domain.model.ServiceBundle
import ru.haykor.carmanager.core.domain.model.ServiceBundleDetails
import ru.haykor.carmanager.core.domain.model.ServiceCategory
import ru.haykor.carmanager.core.domain.model.ServiceRecord
import ru.haykor.carmanager.core.domain.model.ServiceRecordDetails
import ru.haykor.carmanager.core.domain.model.ServiceTimelineItem
import ru.haykor.carmanager.core.presentation.coroutines.ObserveAsEvents
import ru.haykor.carmanager.core.ui.*
import ru.haykor.carmanager.core.ui.theme.AppTheme
import ru.haykor.carmanager.core.ui.theme.reminderLevelColors
import ru.haykor.carmanager.feature.car.component.*
import ru.haykor.carmanager.feature.car.component.selection.DeleteRecordsState
import ru.haykor.carmanager.feature.car.component.selection.RecordSelectionEvent
import ru.haykor.carmanager.feature.car.component.selection.RecordSelectionIntent
import ru.haykor.carmanager.feature.car.component.selection.RecordSelectionState
import ru.haykor.carmanager.feature.car.component.selection.TimelineSelectionKey
import kotlin.math.absoluteValue

// region composables
@Composable
fun CarScreen(component: CarComponent, modifier: Modifier = Modifier) {
    val state by component.state.subscribeAsState()
    val selectionState by component.recordSelection.state.subscribeAsState()

    val context = LocalContext.current
    ObserveAsEvents(component.events) { event ->
        val error = when (event) {
            is CarEvent.DeleteFailed -> event.error
            is CarEvent.SnoozeFailed -> event.error
        }
        Toast.makeText(context, getString(error.toUiText()), Toast.LENGTH_LONG).show()
    }
    ObserveAsEvents(component.recordSelection.events) { event ->
        when (event) {
            is RecordSelectionEvent.DeleteFailed -> {
                Toast.makeText(context, getString(event.error.toUiText()), Toast.LENGTH_LONG).show()
            }
        }
    }
    CarContent(
        carId = component.id,
        state = state,
        selectionState = selectionState,
        onIntent = component::accept,
        onSelectionIntent = component.recordSelection::accept,
        modifier = modifier
    )
}

@Composable
internal fun CarContent(
    carId: CarId,
    state: CarState,
    onIntent: (CarIntent) -> Unit,
    modifier: Modifier = Modifier,
    selectionState: RecordSelectionState = RecordSelectionState(),
    onSelectionIntent: (RecordSelectionIntent) -> Unit = {}
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var showAddSheet by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            CarTopBar(
                carSection = state.carSection,
                selectionState = selectionState,
                scrollBehavior = scrollBehavior,
                onIntent = onIntent,
                onSelectionIntent = onSelectionIntent
            )
        },
        floatingActionButton = {
            if (!selectionState.isSelectionMode && !selectionState.isDeleting) {
                ExtendedFloatingActionButton(
                    onClick = { showAddSheet = true },
                    text = { Text(stringResource(Res.string.car_fab_add)) },
                    icon = {
                        Icon(
                            painterResource(Res.drawable.plus),
                            contentDescription = null
                        )
                    },
                    modifier = Modifier
                        .aboveSharedElements(CmZIndex.FAB)
                        .transitionAnimation()
                )
            }
        },
        modifier = modifier
            .sharedBounds(key = carId.value)
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection)
    ) { innerPadding ->
        when (val carSection = state.carSection) {
            // Room answers in milliseconds, a spinner would only flicker
            CarSection.Loading -> Unit

            CarSection.NotFound -> CarNotFound(
                onBackClick = { onIntent(CarIntent.BackClicked) },
                modifier = Modifier.padding(innerPadding)
            )

            is CarSection.Loaded -> CarDetails(
                car = carSection.car,
                state = state,
                selectionState = selectionState,
                onIntent = onIntent,
                onSelectionIntent = onSelectionIntent,
                modifier = Modifier.padding(innerPadding)
            )
        }
    }

    if (showAddSheet) {
        AddServiceModalSheet(
            onDismiss = { showAddSheet = false },
            onAddRecord = {
                showAddSheet = false
                onIntent(CarIntent.CreateRecordClicked)
            },
            onAddBundle = {
                showAddSheet = false
                onIntent(CarIntent.CreateBundleClicked)
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddServiceModalSheet(onDismiss: () -> Unit, onAddRecord: () -> Unit, onAddBundle: () -> Unit) {
    val spacing = LocalSpacing.current
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.md)
                .padding(bottom = spacing.xl),
            verticalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            Text(
                text = stringResource(Res.string.car_add_sheet_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = spacing.xs)
            )
            CmSegmentedColumn(
                items = listOf<@Composable (ListItemShapes) -> Unit>(
                    { shapes ->
                        CmNavRow(
                            onClick = onAddRecord,
                            shapes = shapes,
                            leadingContent = {
                                Icon(painterResource(Res.drawable.build), contentDescription = null)
                            },
                            supportingContent = {
                                Text(stringResource(Res.string.car_add_record_description))
                            }
                        ) {
                            Text(stringResource(Res.string.car_add_record_title))
                        }
                    },
                    { shapes ->
                        CmNavRow(
                            onClick = onAddBundle,
                            shapes = shapes,
                            leadingContent = {
                                Icon(painterResource(Res.drawable.layers), contentDescription = null)
                            },
                            supportingContent = {
                                Text(stringResource(Res.string.car_add_bundle_description))
                            }
                        ) {
                            Text(stringResource(Res.string.car_add_bundle_title))
                        }
                    }
                )
            ) { render, shapes -> render(shapes) }
        }
    }
}

@Composable
private fun CarTopBar(
    carSection: CarSection,
    selectionState: RecordSelectionState,
    scrollBehavior: TopAppBarScrollBehavior,
    onIntent: (CarIntent) -> Unit,
    onSelectionIntent: (RecordSelectionIntent) -> Unit
) {
    val showSelectionBar = selectionState.isSelectionMode || selectionState.isDeleting
    val defaultTopBarColors = TopAppBarDefaults.topAppBarColors()
    val containerColor by animateColorAsState(
        targetValue = if (showSelectionBar) {
            MaterialTheme.colorScheme.surfaceContainerHighest
        } else {
            defaultTopBarColors.containerColor
        },
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "CarTopBarContainerColor"
    )
    val scrolledContainerColor by animateColorAsState(
        targetValue = if (showSelectionBar) {
            MaterialTheme.colorScheme.surfaceContainerHighest
        } else {
            defaultTopBarColors.scrolledContainerColor
        },
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "CarTopBarScrolledContainerColor"
    )

    MediumTopAppBar(
        colors = defaultTopBarColors.copy(
            containerColor = containerColor,
            scrolledContainerColor = scrolledContainerColor
        ),
        title = {
            val titleText = if (showSelectionBar) {
                stringResource(Res.string.selection_count, selectionState.selectedCount)
            } else {
                (carSection as? CarSection.Loaded)?.car?.title
                    ?: stringResource(Res.string.car_info_title)
            }
            Text(
                text = titleText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        navigationIcon = {
            if (showSelectionBar) {
                IconButton(
                    onClick = { onSelectionIntent(RecordSelectionIntent.ClearSelectionClicked) },
                    enabled = !selectionState.isDeleting
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.close),
                        contentDescription = stringResource(Res.string.selection_clear)
                    )
                }
            } else {
                IconButton(onClick = { onIntent(CarIntent.BackClicked) }) {
                    Icon(
                        painter = painterResource(Res.drawable.chevron_left),
                        contentDescription = stringResource(Res.string.go_back)
                    )
                }
            }
        },
        actions = {
            if (showSelectionBar) {
                IconButton(
                    onClick = { onSelectionIntent(RecordSelectionIntent.DeleteClicked) },
                    enabled = !selectionState.isDeleting
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.delete),
                        contentDescription = stringResource(Res.string.delete)
                    )
                }
            } else if (carSection is CarSection.Loaded) {
                IconButton(onClick = { onIntent(CarIntent.EditCarClicked) }) {
                    Icon(
                        painter = painterResource(Res.drawable.edit),
                        contentDescription = stringResource(Res.string.description_edit)
                    )
                }
                var expanded by remember { mutableStateOf(false) }
                IconButton(onClick = { expanded = true }) {
                    Icon(
                        painter = painterResource(Res.drawable.more_vert),
                        contentDescription = "Show more options"
                    )
                }
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    DropdownMenuItem(
                        onClick = {
                            expanded = false
                            onIntent(CarIntent.ReminderRulesClicked)
                        },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(Res.drawable.calendar_month),
                                contentDescription = null
                            )
                        },
                        text = {
                            Text(stringResource(Res.string.settings_section_reminders))
                        }
                    )
                    DropdownMenuItem(
                        onClick = {
                            expanded = false
                            onIntent(CarIntent.DeleteClicked)
                        },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(Res.drawable.delete),
                                tint = MaterialTheme.colorScheme.error,
                                contentDescription = null
                            )
                        },
                        text = {
                            Text(
                                text = stringResource(Res.string.delete),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    )
                }
            }
        },
        scrollBehavior = scrollBehavior
    )
}

@Composable
private fun CarDetails(
    car: Car,
    state: CarState,
    selectionState: RecordSelectionState,
    onIntent: (CarIntent) -> Unit,
    onSelectionIntent: (RecordSelectionIntent) -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = LocalSpacing.current
    DeleteDialog(
        isShow = state.isShowDialog,
        onDismiss = { onIntent(CarIntent.DeleteDismissed) },
        onConfirm = { onIntent(CarIntent.DeleteConfirmed) }
    )
    if (selectionState.isConfirmingDelete && selectionState.selectedCount > 0) {
        DeleteRecordsDialog(
            selectedCount = selectionState.selectedCount,
            onDismiss = { onSelectionIntent(RecordSelectionIntent.DeleteDismissed) },
            onConfirm = { onSelectionIntent(RecordSelectionIntent.DeleteConfirmed) }
        )
    }
    MileageEditDialog(
        dialog = state.mileageDialog,
        onValueChange = { onIntent(CarIntent.MileageChanged(it)) },
        onSave = { onIntent(CarIntent.MileageSaveClicked) },
        onDismiss = { onIntent(CarIntent.MileageDialogDismissed) }
    )
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = spacing.md, end = spacing.md, top = spacing.xs, bottom = 88.dp)
    ) {
        item(key = "summary") {
            val summaryCards = buildList<@Composable (Shape) -> Unit> {
                add { shape ->
                    CarSummaryCard(
                        car = car,
                        shape = shape,
                        mileageEditEnabled = !selectionState.isDeleting,
                        onEditMileage = { onIntent(CarIntent.UpdateMileageClicked) }
                    )
                }
                car.note?.let { note ->
                    add { shape -> CarNoteCard(note, shape) }
                }
            }
            CmSegmentedColumn(
                items = summaryCards,
                modifier = Modifier.padding(bottom = spacing.sm)
            )
        }

        car.vin?.let {
            item(key = "details_header") { CmSectionHeader(stringResource(Res.string.car_section_details)) }
            item(key = "details") { CarDetailsCard(car) }
        }

        remindersDetails(state, isDeleting = selectionState.isDeleting, onIntent = onIntent)

        recordsDetails(
            recordsSection = state.recordsSection,
            selectedKeys = selectionState.selectedKeys,
            isSelectionMode = selectionState.isSelectionMode,
            onItemClick = { onSelectionIntent(RecordSelectionIntent.ItemClicked(it)) },
            onItemLongClick = { onSelectionIntent(RecordSelectionIntent.ItemLongClicked(it)) }
        )
    }
}

private fun LazyListScope.remindersDetails(state: CarState, isDeleting: Boolean, onIntent: (CarIntent) -> Unit) {
    val loaded = state.remindersSection as? RemindersSection.Loaded ?: return
    if (loaded.items.isEmpty()) return

    item(key = "reminders_header") {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            CmSectionHeader(
                text = stringResource(Res.string.settings_section_reminders),
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = { onIntent(CarIntent.ReminderRulesClicked) },
                enabled = !isDeleting
            ) {
                Text(stringResource(Res.string.reminders_edit_rules))
            }
        }
    }

    itemsIndexed(loaded.items, key = { _, status -> status.category.id.value }) { index, status ->
        ReminderRow(
            status = status,
            shape = cmSegmentShape(index, loaded.items.size),
            modifier = Modifier.padding(bottom = CmSegmentedGap)
        )
    }

    val snoozedUntil = state.snoozedUntil
    if (snoozedUntil != null || loaded.items.any { it.level != ReminderLevel.OK }) {
        item(key = "reminders_snooze") {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                if (snoozedUntil != null) {
                    val spacing = LocalSpacing.current
                    Text(
                        text = stringResource(Res.string.reminders_snoozed_until, formatDate(snoozedUntil)),
                        modifier = Modifier.padding(horizontal = spacing.md, vertical = spacing.sm),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelLarge
                    )
                } else {
                    TextButton(
                        onClick = { onIntent(CarIntent.SnoozeClicked) },
                        enabled = !state.isSnoozing && !isDeleting
                    ) {
                        Text(stringResource(Res.string.reminders_snooze))
                    }
                }
            }
        }
    }
}

@Composable
private fun ReminderRow(status: ReminderStatus, shape: Shape, modifier: Modifier = Modifier) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth()
    ) {
        val spacing = LocalSpacing.current
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.md, vertical = spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(status.category.name, style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = reminderSummary(status),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            ReminderStatusChip(status.level)
        }
    }
}

@Composable
private fun ReminderStatusChip(level: ReminderLevel) {
    val spacing = LocalSpacing.current
    val colors = reminderLevelColors(level)
    Surface(
        shape = MaterialTheme.shapes.small,
        color = colors?.container ?: MaterialTheme.colorScheme.secondaryContainer,
        contentColor = colors?.content ?: MaterialTheme.colorScheme.onSecondaryContainer
    ) {
        Row(
            modifier = Modifier.padding(horizontal = spacing.xs, vertical = spacing.xxs),
            horizontalArrangement = Arrangement.spacedBy(spacing.xxs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val icon = when (level) {
                ReminderLevel.OK -> Res.drawable.check
                ReminderLevel.SOON -> Res.drawable.schedule
                ReminderLevel.OVERDUE -> Res.drawable.reminder_warning
            }
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(16.dp))
            Text(reminderLevelLabel(level), style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun reminderSummary(status: ReminderStatus): String {
    val distanceUnit = LocalFormatSettings.current.distanceUnit
    val parts = buildList {
        status.remainingKm?.let { remaining ->
            add(
                stringResource(
                    if (remaining < 0) distanceUnit.reminderOverdueRes() else distanceUnit.reminderLeftRes(),
                    formatNumber(remaining.absoluteValue)
                )
            )
        }
        status.remainingDays?.let { remaining ->
            add(
                stringResource(
                    if (remaining < 0) Res.string.reminders_days_overdue else Res.string.reminders_days_left,
                    formatNumber(remaining.absoluteValue)
                )
            )
        }
        if (status.isMileageEstimated) {
            add(stringResource(Res.string.reminders_estimated_marker))
        }
    }
    return parts.joinToString(" · ")
}

@Composable
private fun reminderLevelLabel(level: ReminderLevel): String = stringResource(
    when (level) {
        ReminderLevel.OK -> Res.string.reminders_status_ok
        ReminderLevel.SOON -> Res.string.reminders_status_soon
        ReminderLevel.OVERDUE -> Res.string.reminders_status_overdue
    }
)

fun LazyListScope.recordsDetails(
    recordsSection: RecordsSection,
    selectedKeys: Set<TimelineSelectionKey>,
    isSelectionMode: Boolean,
    onItemClick: (TimelineSelectionKey) -> Unit,
    onItemLongClick: (TimelineSelectionKey) -> Unit
) {
    item(key = "history_header") { CmSectionHeader(stringResource(Res.string.car_section_service_history)) }

    when (recordsSection) {
        is RecordsSection.Loaded -> {
            if (recordsSection.items.isEmpty()) {
                item(key = "history_empty") { ServiceHistoryEmpty() }
            } else {
                itemsIndexed(
                    recordsSection.items,
                    key = { _, item ->
                        when (item) {
                            is ServiceTimelineItem.SingleRecord -> "record_${item.details.record.id.value}"
                            is ServiceTimelineItem.Bundle -> "bundle_${item.details.bundle.id.value}"
                        }
                    }
                ) { index, item ->
                    val shapes = cmSegmentedShape(index, recordsSection.items.size)
                    when (item) {
                        is ServiceTimelineItem.SingleRecord -> {
                            val recordId = item.details.record.id
                            val key = TimelineSelectionKey.Record(recordId)
                            ServiceRecordRow(
                                record = item.details,
                                shapes = shapes,
                                selected = key in selectedKeys,
                                isSelectionMode = isSelectionMode,
                                onClick = { onItemClick(key) },
                                onLongClick = { onItemLongClick(key) },
                                modifier = Modifier
                                    .sharedBounds(key = recordId.value)
                                    .padding(bottom = CmSegmentedGap)
                                    .cmAnimateItem()
                            )
                        }

                        is ServiceTimelineItem.Bundle -> {
                            val bundleId = item.details.bundle.id
                            val key = TimelineSelectionKey.Bundle(bundleId)
                            ServiceBundleCard(
                                bundle = item.details,
                                shapes = shapes,
                                selected = key in selectedKeys,
                                isSelectionMode = isSelectionMode,
                                onClick = { onItemClick(key) },
                                onLongClick = { onItemLongClick(key) },
                                modifier = Modifier
                                    .sharedBounds(key = bundleId.value)
                                    .padding(bottom = CmSegmentedGap)
                                    .cmAnimateItem()
                            )
                        }
                    }
                }
            }
        }

        RecordsSection.Loading -> {
            // TODO: shimmer ?
        }
    }
}

@Composable
private fun DeleteDialog(isShow: Boolean, onDismiss: () -> Unit, onConfirm: () -> Unit, modifier: Modifier = Modifier) {
    if (isShow) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = {
                Text(stringResource(Res.string.delete_car_title))
            },
            text = {
                Text(stringResource(Res.string.delete_car_text))
            },
            confirmButton = {
                TextButton(
                    onClick = onConfirm
                ) {
                    Text(stringResource(Res.string.delete), color = MaterialTheme.colorScheme.error)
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
}

@Composable
private fun MileageEditDialog(
    dialog: MileageDialog,
    onValueChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    val distanceUnit = LocalFormatSettings.current.distanceUnit
    when (dialog) {
        MileageDialog.Hidden -> Unit

        is MileageDialog.Editing -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(Res.string.reminders_update_mileage_title)) },
            text = {
                FormTextField(
                    value = dialog.value,
                    onValueChange = { onValueChange(it.filter(Char::isDigit)) },
                    onFocusLost = {},
                    label = stringResource(Res.string.field_mileage),
                    suffix = stringResource(distanceUnit.unitRes()),
                    error = if (dialog.error) stringResource(distanceUnit.invalidMileageErrorRes()) else null,
                    keyboardOptions = MileageKeyboard,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = onSave) {
                    Text(stringResource(Res.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(Res.string.cancel))
                }
            }
        )

        MileageDialog.Saving -> AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(Res.string.reminders_update_mileage_title)) },
            text = { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) },
            confirmButton = {}
        )
    }
}

private val MileageKeyboard = KeyboardOptions(
    keyboardType = KeyboardType.Number,
    imeAction = ImeAction.Done
)

@Composable
private fun CarSummaryCard(
    car: Car,
    shape: Shape,
    onEditMileage: () -> Unit,
    modifier: Modifier = Modifier,
    mileageEditEnabled: Boolean = true
) {
    val spacing = LocalSpacing.current
    val distanceUnit = LocalFormatSettings.current.distanceUnit
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        shape = shape,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(spacing.lg),
            verticalArrangement = Arrangement.spacedBy(spacing.md)
        ) {
            car.plate?.let { LicensePlate(it) }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(Res.string.field_mileage),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                    )
                    Text(
                        text = stringResource(distanceUnit.mileageRes(), formatNumber(car.mileage)),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                IconButton(
                    onClick = onEditMileage,
                    enabled = mileageEditEnabled
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.edit),
                        contentDescription = stringResource(Res.string.reminders_update_mileage_title)
                    )
                }
            }
        }
    }
}

@Composable
private fun CarDetailsCard(car: Car, modifier: Modifier = Modifier) {
    val spacing = LocalSpacing.current
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = spacing.sm)
    ) {
        ListItem(
            leadingContent = {
                Icon(
                    painter = painterResource(Res.drawable.pin),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            overlineContent = { Text(stringResource(Res.string.field_vin)) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent)
        ) {
            Text(car.vin ?: stringResource(Res.string.not_specified))
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CarNoteCard(note: String, shape: Shape, modifier: Modifier = Modifier) {
    val spacing = LocalSpacing.current
    var expanded by remember { mutableStateOf(false) }
    var overflows by remember { mutableStateOf(false) }

    Card(
        onClick = { expanded = !expanded },
        shape = shape,
        enabled = overflows || expanded,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            disabledContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
            disabledContentColor = MaterialTheme.colorScheme.onTertiaryContainer
        ),
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.lg)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(MaterialShapes.Cookie6Sided.toShape())
                        .background(MaterialTheme.colorScheme.tertiary)
                ) {
                    Icon(
                        painterResource(Res.drawable.notes),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    text = "Note",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            Text(
                text = note,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = if (expanded) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { overflows = it.hasVisualOverflow }
            )
            if (overflows || expanded) {
                Text(
                    text = stringResource(if (expanded) Res.string.show_less else Res.string.show_more),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.align(Alignment.End)
                )
            }
        }
    }
}

@Composable
private fun ServiceHistoryEmpty() {
    val spacing = LocalSpacing.current
    Text(
        text = stringResource(Res.string.car_service_history_empty),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = spacing.xl)
    )
}

@Composable
private fun CarNotFound(onBackClick: () -> Unit, modifier: Modifier = Modifier) {
    val spacing = LocalSpacing.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(spacing.xxl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(Res.string.car_not_found),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(spacing.xs))
        Text(
            text = stringResource(Res.string.car_not_found_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(spacing.xl))
        OutlinedButton(onClick = onBackClick) {
            Text(stringResource(Res.string.go_back))
        }
    }
}

// endregion

// region Previews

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

private val previewRecord = ServiceRecordDetails(
    record = ServiceRecord(
        id = ServiceRecordId.random(),
        carId = previewCar.id,
        atMileage = 120_000,
        price = 1500,
        categoryId = ServiceCategoryId.random(),
        note = "Replaced oil and oil filter",
        date = 0L,
        createdAt = 0L,
        updatedAt = 0L
    ),
    category = ServiceCategory(
        id = ServiceCategoryId.random(),
        name = "Oil Change"
    )
)
private val previewReminder = ReminderStatus(
    category = previewRecord.category,
    rule = ReminderRule(
        categoryId = previewRecord.category.id,
        carId = previewCar.id,
        intervalKm = 10_000,
        intervalMonths = null,
        enabled = true
    ),
    anchor = previewRecord.record,
    level = ReminderLevel.SOON,
    dueKm = 130_000,
    remainingKm = 2_000,
    dueDate = null,
    remainingDays = null,
    currentMileage = 128_000,
    isMileageEstimated = false
)

private val previewRecordOther = ServiceRecordDetails(
    record = ServiceRecord(
        id = ServiceRecordId.random(),
        carId = previewCar.id,
        atMileage = 100_000,
        price = 2500,
        categoryId = ServiceCategoryId.random(),
        note = "Some scheduled maintenance",
        date = 50_000L,
        createdAt = 1L,
        updatedAt = 1L
    ),
    category = ServiceCategory(
        id = ServiceCategoryId.random(),
        name = "Scheduled Maintenance"
    )
)

private val previewBundle = ServiceTimelineItem.Bundle(
    ServiceBundleDetails(
        bundle = ServiceBundle(
            id = ServiceBundleId.random(),
            carId = previewCar.id,
            title = "60,000 km TO",
            date = 60_000L,
            atMileage = 125_000,
            note = "Dealer visit",
            totalPriceOverride = 12_000,
            createdAt = 2L,
            updatedAt = 2L
        ),
        items = listOf(previewRecord, previewRecordOther)
    )
)

@Preview(name = "Content", showBackground = true)
@Preview(name = "Content · dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CarContentPreview() = AppTheme {
    CarContent(
        carId = previewCar.id,
        state = CarState(
            carSection = CarSection.Loaded(previewCar),
            recordsSection = RecordsSection.Loaded(
                listOf(
                    previewBundle,
                    ServiceTimelineItem.SingleRecord(previewRecord),
                    ServiceTimelineItem.SingleRecord(previewRecordOther)
                )
            )
        ),
        onIntent = {}
    )
}

@Preview(name = "Delete dialog", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CarContentDeleteDialogPreview() = AppTheme {
    CarContent(
        carId = previewCar.id,
        state = CarState(carSection = CarSection.Loaded(previewCar), isShowDialog = true),
        onIntent = {}
    )
}

@Preview(name = "Optional fields missing", showBackground = true)
@Composable
private fun CarContentMinimalPreview() = AppTheme {
    CarContent(
        carId = previewCar.id,
        state = CarState(carSection = CarSection.Loaded(previewCar.copy(vin = null, plate = null))),
        onIntent = {}
    )
}

@Preview(name = "Not found", showBackground = true)
@Composable
private fun CarNotFoundPreview() = AppTheme {
    CarContent(carId = previewCar.id, state = CarState(carSection = CarSection.NotFound), onIntent = {})
}

@Preview(name = "Reminders", showBackground = true)
@Composable
private fun CarContentRemindersPreview() = AppTheme {
    CarContent(
        carId = previewCar.id,
        state = CarState(
            carSection = CarSection.Loaded(previewCar),
            recordsSection = RecordsSection.Loaded(listOf(ServiceTimelineItem.SingleRecord(previewRecord))),
            remindersSection = RemindersSection.Loaded(listOf(previewReminder))
        ),
        onIntent = {}
    )
}

@Preview(name = "Mileage dialog", showBackground = true)
@Composable
private fun CarContentMileageDialogPreview() = AppTheme {
    CarContent(
        carId = previewCar.id,
        state = CarState(
            carSection = CarSection.Loaded(previewCar),
            mileageDialog = MileageDialog.Editing(previewCar.mileage.toString(), error = true)
        ),
        onIntent = {}
    )
}

@Preview(name = "Selection mode", showBackground = true)
@Preview(name = "Selection mode · dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CarContentSelectionPreview() = AppTheme {
    CarContent(
        carId = previewCar.id,
        state = CarState(
            carSection = CarSection.Loaded(previewCar),
            recordsSection = RecordsSection.Loaded(
                listOf(
                    ServiceTimelineItem.SingleRecord(previewRecord),
                    ServiceTimelineItem.SingleRecord(previewRecordOther)
                )
            )
        ),
        selectionState = RecordSelectionState(
            selectedKeys = setOf(TimelineSelectionKey.Record(previewRecord.record.id))
        ),
        onIntent = {}
    )
}

@Preview(name = "Delete records dialog", showBackground = true)
@Composable
private fun CarContentDeleteRecordsDialogPreview() = AppTheme {
    CarContent(
        carId = previewCar.id,
        state = CarState(
            carSection = CarSection.Loaded(previewCar),
            recordsSection = RecordsSection.Loaded(
                listOf(
                    ServiceTimelineItem.SingleRecord(previewRecord),
                    ServiceTimelineItem.SingleRecord(previewRecordOther)
                )
            )
        ),
        selectionState = RecordSelectionState(
            selectedKeys = setOf(
                TimelineSelectionKey.Record(previewRecord.record.id),
                TimelineSelectionKey.Record(previewRecordOther.record.id)
            ),
            deleteState = DeleteRecordsState.Confirming
        ),
        onIntent = {}
    )
}

// endregion
