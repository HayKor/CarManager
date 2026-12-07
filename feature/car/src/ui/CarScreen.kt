package ru.haykor.carmanager.feature.car.ui

import android.content.res.Configuration
import android.widget.Toast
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
import ru.haykor.carmanager.core.designsystem.CmSectionHeader
import ru.haykor.carmanager.core.designsystem.CmSegmentedColumn
import ru.haykor.carmanager.core.designsystem.CmSegmentedGap
import ru.haykor.carmanager.core.designsystem.FormTextField
import ru.haykor.carmanager.core.designsystem.LicensePlate
import ru.haykor.carmanager.core.designsystem.LocalSpacing
import ru.haykor.carmanager.core.designsystem.cmSegmentShape
import ru.haykor.carmanager.core.designsystem.cmSegmentedShape
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.PlateCountry
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.model.Car
import ru.haykor.carmanager.core.domain.model.Currency
import ru.haykor.carmanager.core.domain.model.DistanceUnit
import ru.haykor.carmanager.core.domain.model.ReminderLevel
import ru.haykor.carmanager.core.domain.model.ReminderRule
import ru.haykor.carmanager.core.domain.model.ReminderStatus
import ru.haykor.carmanager.core.domain.model.ServiceCategory
import ru.haykor.carmanager.core.domain.model.ServiceRecord
import ru.haykor.carmanager.core.domain.model.ServiceRecordDetails
import ru.haykor.carmanager.core.presentation.coroutines.ObserveAsEvents
import ru.haykor.carmanager.core.ui.*
import ru.haykor.carmanager.core.ui.theme.AppTheme
import ru.haykor.carmanager.core.ui.theme.reminderLevelColors
import ru.haykor.carmanager.feature.car.component.*
import kotlin.math.absoluteValue

// region composables
@Composable
fun CarScreen(component: CarComponent, modifier: Modifier = Modifier) {
    val state by component.state.subscribeAsState()

    val context = LocalContext.current
    ObserveAsEvents(component.events) { event ->
        val error = when (event) {
            is CarEvent.DeleteFailed -> event.error
            is CarEvent.SnoozeFailed -> event.error
        }
        Toast.makeText(context, getString(error.toUiText()), Toast.LENGTH_LONG).show()
    }
    CarContent(
        carId = component.id,
        state = state,
        onIntent = component::accept,
        modifier = modifier
    )
}

@Composable
internal fun CarContent(carId: CarId, state: CarState, onIntent: (CarIntent) -> Unit, modifier: Modifier = Modifier) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        topBar = {
            MediumTopAppBar(
                title = {
                    Text(
                        text =
                            (state.carSection as? CarSection.Loaded)?.car?.title
                                ?: stringResource(Res.string.car_info_title),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { onIntent(CarIntent.BackClicked) }) {
                        Icon(
                            painter = painterResource(Res.drawable.chevron_left),
                            contentDescription = stringResource(Res.string.go_back)
                        )
                    }
                },
                actions = {
                    if (state.carSection is CarSection.Loaded) {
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
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onIntent(CarIntent.CreateRecordClicked) },
                text = { Text("Record") },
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
                onIntent = onIntent,
                modifier = Modifier.padding(innerPadding)
            )
        }
    }
}

@Composable
private fun CarDetails(car: Car, state: CarState, onIntent: (CarIntent) -> Unit, modifier: Modifier = Modifier) {
    val spacing = LocalSpacing.current
    DeleteDialog(
        isShow = state.isShowDialog,
        onDismiss = { onIntent(CarIntent.DeleteDismissed) },
        onConfirm = { onIntent(CarIntent.DeleteConfirmed) }
    )
    MileageEditDialog(
        dialog = state.mileageDialog,
        distanceUnit = state.distanceUnit,
        onValueChange = { onIntent(CarIntent.MileageChanged(it)) },
        onSave = { onIntent(CarIntent.MileageSaveClicked) },
        onDismiss = { onIntent(CarIntent.MileageDialogDismissed) }
    )
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = spacing.md, vertical = spacing.xs)
    ) {
        item(key = "summary") {
            val summaryCards = buildList<@Composable (Shape) -> Unit> {
                add { shape ->
                    CarSummaryCard(
                        car = car,
                        distanceUnit = state.distanceUnit,
                        shape = shape,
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

        remindersDetails(state, onIntent)

        recordsDetails(
            recordsSection = state.recordsSection,
            currency = state.currency,
            distanceUnit = state.distanceUnit,
            onRecordClick = { onIntent(CarIntent.RecordClicked(it)) }
        )
    }
}

private fun LazyListScope.remindersDetails(state: CarState, onIntent: (CarIntent) -> Unit) {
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
            TextButton(onClick = { onIntent(CarIntent.ReminderRulesClicked) }) {
                Text(stringResource(Res.string.reminders_edit_rules))
            }
        }
    }

    itemsIndexed(loaded.items, key = { _, status -> status.category.id.value }) { index, status ->
        ReminderRow(
            status = status,
            distanceUnit = state.distanceUnit,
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
                        enabled = !state.isSnoozing
                    ) {
                        Text(stringResource(Res.string.reminders_snooze))
                    }
                }
            }
        }
    }
}

@Composable
private fun ReminderRow(
    status: ReminderStatus,
    distanceUnit: DistanceUnit,
    shape: Shape,
    modifier: Modifier = Modifier
) {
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
                    text = reminderSummary(status, distanceUnit),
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
private fun reminderSummary(status: ReminderStatus, distanceUnit: DistanceUnit): String {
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
    currency: Currency,
    distanceUnit: DistanceUnit,
    onRecordClick: (ServiceRecordId) -> Unit
) {
    item(key = "history_header") { CmSectionHeader(stringResource(Res.string.car_section_service_history)) }

    when (recordsSection) {
        is RecordsSection.Loaded -> {
            if (recordsSection.records.isEmpty()) {
                item(key = "history_empty") { ServiceHistoryEmpty() }
            } else {
                itemsIndexed(recordsSection.records, key = { _, record -> record.record.id.value }) { index, record ->
                    ServiceRecordRow(
                        record = record,
                        currency = currency,
                        distanceUnit = distanceUnit,
                        shapes = cmSegmentedShape(index, recordsSection.records.size),
                        onClick = { onRecordClick(record.record.id) },
                        modifier = Modifier
                            .sharedBounds(key = record.record.id.value)
                            .padding(bottom = CmSegmentedGap)
                    )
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
    distanceUnit: DistanceUnit,
    onValueChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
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
    distanceUnit: DistanceUnit,
    shape: Shape,
    onEditMileage: () -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = LocalSpacing.current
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
                IconButton(onClick = onEditMileage) {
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
        photoUri = null,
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
        photoUri = null,
        date = 50_000L,
        createdAt = 1L,
        updatedAt = 1L
    ),
    category = ServiceCategory(
        id = ServiceCategoryId.random(),
        name = "Scheduled Maintenance"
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
            recordsSection = RecordsSection.Loaded(listOf(previewRecord, previewRecordOther))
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
            recordsSection = RecordsSection.Loaded(listOf(previewRecord)),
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

// endregion
