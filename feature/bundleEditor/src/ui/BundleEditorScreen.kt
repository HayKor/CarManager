package ru.haykor.carmanager.feature.bundleEditor.ui

import android.content.res.Configuration
import android.util.Log
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.path
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import ru.haykor.carmanager.*
import ru.haykor.carmanager.core.designsystem.*
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceBundleId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.model.*
import ru.haykor.carmanager.core.presentation.coroutines.ObserveAsEvents
import ru.haykor.carmanager.core.ui.*
import ru.haykor.carmanager.core.ui.theme.AppTheme
import ru.haykor.carmanager.feature.bundleEditor.component.*
import ru.haykor.carmanager.feature.bundleEditor.component.BundleEditorState.Form
import java.text.DateFormat
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun BundleEditorScreen(component: BundleEditorComponent, modifier: Modifier = Modifier) {
    val state by component.state.subscribeAsState()
    val context = LocalContext.current

    ObserveAsEvents(component.events) { event ->
        when (event) {
            is BundleEditorEvent.StorageError -> {
                Toast.makeText(context, getString(event.error.toUiText()), Toast.LENGTH_SHORT).show()
            }

            is BundleEditorEvent.DeleteFailed -> {
                Toast.makeText(context, getString(event.error.toUiText()), Toast.LENGTH_SHORT).show()
            }

            is BundleEditorEvent.AttachmentImportFailed -> {
                Toast.makeText(context, getString(event.error.toUiText()), Toast.LENGTH_SHORT).show()
            }

            BundleEditorEvent.PdfOpenFailed -> {
                Toast.makeText(context, getString(Res.string.attachments_open_pdf_no_app), Toast.LENGTH_SHORT).show()
            }
        }
    }

    BundleEditorContent(
        state = state,
        editorMode = component.editorMode,
        onIntent = component::accept,
        modifier = modifier
    )
}

@Composable
internal fun BundleEditorContent(
    state: BundleEditorState,
    editorMode: BundleEditorMode,
    onIntent: (BundleEditorIntent) -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val isNew = editorMode is BundleEditorMode.Create
    val sharedTransitionModifier = if (editorMode is BundleEditorMode.Edit) {
        Modifier.sharedBounds(key = editorMode.bundleId.value)
    } else {
        Modifier
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(
                            if (isNew) {
                                Res.string.create_service_bundle_title
                            } else {
                                Res.string.edit_service_bundle_title
                            }
                        )
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { onIntent(BundleEditorIntent.BackClicked) }) {
                        Icon(
                            painter = painterResource(Res.drawable.chevron_left),
                            contentDescription = stringResource(Res.string.go_back)
                        )
                    }
                },
                actions = {
                    if (editorMode is BundleEditorMode.Edit) {
                        IconButton(onClick = { onIntent(BundleEditorIntent.DeleteClicked) }) {
                            Icon(
                                painter = painterResource(Res.drawable.delete),
                                contentDescription = stringResource(Res.string.delete)
                            )
                        }
                    }
                },
                scrollBehavior = scrollBehavior
            )
        },
        bottomBar = {
            if (state is Form) {
                SaveBar(
                    isDirty = state.isDirty,
                    isBusy = state.isBusy,
                    onClick = { onIntent(BundleEditorIntent.SaveClicked) }
                )
            }
        },
        modifier = modifier
            .then(sharedTransitionModifier)
            .nestedScroll(scrollBehavior.nestedScrollConnection)
    ) { padding ->
        when (state) {
            BundleEditorState.Loading -> LoadingContent(Modifier.padding(padding))

            BundleEditorState.NotFound -> NotFoundContent(
                onBackClick = { onIntent(BundleEditorIntent.BackClicked) },
                modifier = Modifier.padding(padding)
            )

            is Form -> BundleEditorForm(
                form = state,
                onIntent = onIntent,
                modifier = Modifier.padding(padding)
            )
        }
    }
}

@Composable
private fun BundleEditorForm(form: Form, onIntent: (BundleEditorIntent) -> Unit, modifier: Modifier = Modifier) {
    val spacing = LocalSpacing.current
    val formatSettings = LocalFormatSettings.current
    val input = form.input

    val imageLauncher = rememberFilePickerLauncher(
        type = FileKitType.Image,
        onError = { failure -> Log.d("BundleAttachments", "Image picker failed: ${failure.message}") }
    ) { image ->
        onIntent(BundleEditorIntent.AttachmentPicked(image?.path, AttachmentKind.IMAGE))
    }

    val pdfLauncher = rememberFilePickerLauncher(
        type = FileKitType.File(extensions = listOf("pdf")),
        onError = { failure -> Log.d("BundleAttachments", "PDF picker failed: ${failure.message}") }
    ) { pdf ->
        onIntent(BundleEditorIntent.AttachmentPicked(pdf?.path, AttachmentKind.PDF))
    }

    ConfirmationDialog(
        conflict = form.mileageConflict,
        onConfirmUpdate = { onIntent(BundleEditorIntent.UpdateCarMileageClicked) },
        onConfirmKeep = { onIntent(BundleEditorIntent.KeepCarMileageClicked) },
        onDismiss = { onIntent(BundleEditorIntent.DismissSaveClicked) }
    )

    if (form.isExitDialogVisible) {
        UnsavedChangesDialog(
            onDismiss = { onIntent(BundleEditorIntent.DialogDismissed) },
            onSave = { onIntent(BundleEditorIntent.DialogConfirmClicked) },
            onDiscard = { onIntent(BundleEditorIntent.DialogIgnoreClicked) }
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(
            start = spacing.md,
            end = spacing.md,
            top = spacing.xs,
            bottom = spacing.lg
        ),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
        modifier = modifier.fillMaxSize()
    ) {
        item(key = "car") {
            Column(modifier = Modifier.cmAnimateItem()) {
                CmSectionHeader(stringResource(Res.string.service_editor_section_car))
                CarCard(
                    car = form.car,
                    onClick = {},
                    shapes = cmSegmentedShape(0, 1)
                )
            }
        }

        item(key = "visit") {
            FormSection(
                title = stringResource(Res.string.bundle_editor_section_visit),
                modifier = Modifier.cmAnimateItem()
            ) {
                FormTextField(
                    value = input.title,
                    onValueChange = { onIntent(BundleEditorIntent.FieldChanged(BundleField.TITLE, it)) },
                    onFocusLost = { onIntent(BundleEditorIntent.FieldBlurred(BundleField.TITLE)) },
                    label = stringResource(Res.string.bundle_editor_field_title),
                    hint = stringResource(Res.string.bundle_editor_title_hint),
                    error = form.errors[BundleField.TITLE]?.message(BundleField.TITLE),
                    enabled = !form.isBusy,
                    keyboardOptions = TextKeyboard,
                    modifier = Modifier.fillMaxWidth()
                )

                DatePickerField(
                    date = input.date,
                    enabled = !form.isBusy,
                    label = stringResource(Res.string.service_editor_date),
                    onDatePicked = { onIntent(BundleEditorIntent.DatePicked(it)) }
                )

                FormTextField(
                    value = input.atMileage,
                    onValueChange = {
                        onIntent(BundleEditorIntent.FieldChanged(BundleField.AT_MILEAGE, digitsOnly(it)))
                    },
                    onFocusLost = { onIntent(BundleEditorIntent.FieldBlurred(BundleField.AT_MILEAGE)) },
                    label = stringResource(Res.string.field_mileage),
                    error = form.errors[BundleField.AT_MILEAGE]?.message(BundleField.AT_MILEAGE),
                    suffix = stringResource(formatSettings.distanceUnit.unitRes()),
                    enabled = !form.isBusy,
                    keyboardOptions = NumberKeyboard,
                    modifier = Modifier.fillMaxWidth()
                )

                FormTextField(
                    value = input.note,
                    onValueChange = { onIntent(BundleEditorIntent.FieldChanged(BundleField.NOTE, it)) },
                    onFocusLost = { onIntent(BundleEditorIntent.FieldBlurred(BundleField.NOTE)) },
                    label = stringResource(Res.string.field_note),
                    hint = stringResource(Res.string.hint_optional),
                    error = form.errors[BundleField.NOTE]?.message(BundleField.NOTE),
                    singleLine = false,
                    minLines = 1,
                    maxLines = 4,
                    enabled = !form.isBusy,
                    keyboardOptions = NoteKeyboard,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        item(key = "pricing") {
            PricingSection(
                form = form,
                onIntent = onIntent,
                modifier = Modifier.cmAnimateItem()
            )
        }

        item(key = "items_header") {
            Column(modifier = Modifier.cmAnimateItem()) {
                CmSectionHeader(stringResource(Res.string.bundle_editor_section_items))

                val itemsError = form.errors[BundleField.ITEMS]
                AnimatedVisibility(
                    visible = itemsError != null,
                    enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                    exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut()
                ) {
                    if (itemsError != null) {
                        Text(
                            text = itemsError.message(BundleField.ITEMS),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = spacing.md, vertical = spacing.xxs)
                        )
                    }
                }
            }
        }

        itemsIndexed(
            items = form.input.items,
            key = { _, item -> item.key }
        ) { index, item ->
            BundleItemCard(
                index = index,
                item = item,
                canRemove = form.input.items.size > 1 && !form.isBusy,
                form = form,
                onIntent = onIntent,
                modifier = Modifier.cmAnimateItem()
            )
        }

        item(key = "add_item") {
            OutlinedButton(
                onClick = { onIntent(BundleEditorIntent.AddItemClicked) },
                enabled = !form.isBusy,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier
                    .fillMaxWidth()
                    .cmAnimateItem()
            ) {
                Icon(
                    painter = painterResource(Res.drawable.plus),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(spacing.xs))
                Text(stringResource(Res.string.bundle_editor_add_item))
            }
        }

        item(key = "attachments") {
            AttachmentsSection(
                form = form,
                onIntent = onIntent,
                onAddImageClick = { imageLauncher.launch() },
                onAddPdfClick = { pdfLauncher.launch() },
                modifier = Modifier.cmAnimateItem()
            )
        }
    }
}

@Composable
private fun PricingSection(form: Form, onIntent: (BundleEditorIntent) -> Unit, modifier: Modifier = Modifier) {
    val spacing = LocalSpacing.current
    val currency = LocalFormatSettings.current.currency

    FormSection(
        title = stringResource(Res.string.bundle_editor_section_pricing),
        modifier = modifier
    ) {
        CmChoiceRow(
            title = stringResource(Res.string.bundle_editor_section_pricing),
            options = listOf(false, true),
            selected = form.input.useLumpSumTotal,
            onSelect = { onIntent(BundleEditorIntent.PricingModeChanged(it)) },
            optionLabel = { lumpSum ->
                stringResource(
                    if (lumpSum) {
                        Res.string.bundle_editor_pricing_lump_sum
                    } else {
                        Res.string.bundle_editor_pricing_itemized
                    }
                )
            },
            shapes = cmSegmentedShape(0, 1)
        )

        AnimatedVisibility(
            visible = form.input.useLumpSumTotal,
            enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
            exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut()
        ) {
            FormTextField(
                value = form.input.totalPrice,
                onValueChange = {
                    onIntent(BundleEditorIntent.FieldChanged(BundleField.TOTAL_PRICE, digitsOnly(it)))
                },
                onFocusLost = { onIntent(BundleEditorIntent.FieldBlurred(BundleField.TOTAL_PRICE)) },
                label = stringResource(Res.string.bundle_editor_total_price),
                error = form.errors[BundleField.TOTAL_PRICE]?.message(BundleField.TOTAL_PRICE),
                suffix = currency.symbol,
                enabled = !form.isBusy,
                keyboardOptions = NumberKeyboard,
                modifier = Modifier.fillMaxWidth()
            )
        }

        AnimatedVisibility(
            visible = !form.input.useLumpSumTotal,
            enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
            exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut()
        ) {
            val calculated = form.calculatedItemizedTotal
            val formatted = calculated?.let { formatPrice(it, currency) } ?: stringResource(Res.string.not_specified)
            Text(
                text = stringResource(Res.string.bundle_editor_calculated_total, formatted),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = spacing.xxs)
            )
        }
    }
}

@Composable
private fun BundleItemCard(
    index: Int,
    item: ServiceBundleItemFormInput,
    canRemove: Boolean,
    form: Form,
    onIntent: (BundleEditorIntent) -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = LocalSpacing.current
    val formatSettings = LocalFormatSettings.current
    val errors = form.itemErrors[item.key].orEmpty()
    val nextDue = form.itemNextDue[item.key]

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(spacing.md),
            verticalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(Res.string.bundle_editor_item_title, index + 1),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f)
                )
                AnimatedVisibility(
                    visible = canRemove,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    IconButton(onClick = { onIntent(BundleEditorIntent.RemoveItemClicked(item.key)) }) {
                        Icon(
                            painter = painterResource(Res.drawable.delete),
                            contentDescription = stringResource(Res.string.bundle_editor_remove_item),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            CategoryPicker(
                selectedName = form.categories.firstOrNull { it.id == item.categoryId }?.name.orEmpty(),
                categories = form.categories,
                enabled = !form.isBusy,
                onSelect = { onIntent(BundleEditorIntent.ItemCategoryPicked(item.key, it)) },
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                FormTextField(
                    value = item.price,
                    onValueChange = {
                        onIntent(BundleEditorIntent.ItemFieldChanged(item.key, BundleItemField.PRICE, digitsOnly(it)))
                    },
                    onFocusLost = { onIntent(BundleEditorIntent.ItemFieldBlurred(item.key, BundleItemField.PRICE)) },
                    label = stringResource(Res.string.service_editor_price),
                    hint = stringResource(Res.string.hint_optional),
                    error = errors[BundleItemField.PRICE]?.itemMessage(BundleItemField.PRICE),
                    suffix = formatSettings.currency.symbol,
                    enabled = !form.isBusy,
                    keyboardOptions = NumberKeyboard,
                    modifier = Modifier.weight(1f)
                )
                FormTextField(
                    value = item.note,
                    onValueChange = {
                        onIntent(BundleEditorIntent.ItemFieldChanged(item.key, BundleItemField.NOTE, it))
                    },
                    onFocusLost = { onIntent(BundleEditorIntent.ItemFieldBlurred(item.key, BundleItemField.NOTE)) },
                    label = stringResource(Res.string.field_note),
                    hint = stringResource(Res.string.hint_optional),
                    error = errors[BundleItemField.NOTE]?.itemMessage(BundleItemField.NOTE),
                    enabled = !form.isBusy,
                    keyboardOptions = TextKeyboard,
                    modifier = Modifier.weight(1f)
                )
            }

            if (nextDue?.rule != null) {
                ItemNextDuePanel(
                    item = item,
                    nextDue = nextDue,
                    bundleDate = form.input.date,
                    errors = errors,
                    enabled = !form.isBusy,
                    onIntent = onIntent
                )
            }
        }
    }
}

@Composable
private fun ItemNextDuePanel(
    item: ServiceBundleItemFormInput,
    nextDue: BundleItemNextDueState,
    bundleDate: Long,
    errors: Map<BundleItemField, BundleFieldError>,
    enabled: Boolean,
    onIntent: (BundleEditorIntent) -> Unit
) {
    val spacing = LocalSpacing.current
    val distanceUnit = LocalFormatSettings.current.distanceUnit
    val locale = Locale.getDefault()
    val zone = TimeZone.getDefault()
    val numberFormat = remember(locale) { NumberFormat.getIntegerInstance(locale) }
    val dateFormat = remember(locale, zone) { SimpleDateFormat("d MMM", locale).apply { timeZone = zone } }
    val summary = listOfNotNull(
        nextDue.kmText.toLongOrNull()?.let { stringResource(distanceUnit.mileageRes(), numberFormat.format(it)) },
        nextDue.date?.let { dateFormat.format(Date(it)) }
    ).joinToString(" / ")
    val chevronRotation by animateFloatAsState(
        targetValue = if (nextDue.expanded) 90f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "BundleItemNextDueChevron"
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable(role = Role.Button) {
                    onIntent(BundleEditorIntent.ItemNextDueExpanded(item.key, !nextDue.expanded))
                }
                .heightIn(min = 44.dp)
                .padding(horizontal = spacing.sm)
        ) {
            Text(
                text = stringResource(Res.string.service_editor_next_due_summary, summary),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            Icon(
                painter = painterResource(Res.drawable.keyboard_arrow_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.graphicsLayer { rotationZ = chevronRotation }
            )
        }

        AnimatedVisibility(
            visible = nextDue.expanded,
            enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
            exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = spacing.sm),
                verticalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                FormTextField(
                    value = nextDue.kmText,
                    onValueChange = {
                        onIntent(
                            BundleEditorIntent.ItemFieldChanged(item.key, BundleItemField.NEXT_DUE_KM, digitsOnly(it))
                        )
                    },
                    onFocusLost = {
                        if (nextDue.expanded) {
                            onIntent(BundleEditorIntent.ItemFieldBlurred(item.key, BundleItemField.NEXT_DUE_KM))
                        }
                    },
                    label = stringResource(distanceUnit.nextDueLabelRes()),
                    error = errors[BundleItemField.NEXT_DUE_KM]?.itemMessage(BundleItemField.NEXT_DUE_KM),
                    suffix = stringResource(distanceUnit.unitRes()),
                    enabled = enabled,
                    keyboardOptions = NumberKeyboard,
                    modifier = Modifier.fillMaxWidth()
                )
                DatePickerField(
                    date = nextDue.date ?: bundleDate,
                    enabled = enabled,
                    label = stringResource(Res.string.service_editor_next_due_date),
                    onDatePicked = { onIntent(BundleEditorIntent.ItemNextDueDatePicked(item.key, it)) }
                )
                TextButton(
                    onClick = { onIntent(BundleEditorIntent.ItemResetNextDueClicked(item.key)) },
                    enabled = enabled && (nextDue.kmTouched || nextDue.dateTouched)
                ) {
                    Text(stringResource(Res.string.service_editor_next_due_reset))
                }
            }
        }
    }
}

@Composable
private fun AttachmentsSection(
    form: Form,
    onIntent: (BundleEditorIntent) -> Unit,
    onAddImageClick: () -> Unit,
    onAddPdfClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FormSection(
        title = stringResource(Res.string.attachments_section),
        modifier = modifier
    ) {
        AttachmentStrip(
            attachments = form.input.attachments,
            isImporting = form.isImporting,
            enabled = !form.isSaving && !form.isDeleting,
            canAddMore = form.canAddAttachment,
            allowedKinds = form.allowedAttachmentKinds,
            onAttachmentClick = { onIntent(BundleEditorIntent.AttachmentClicked(it)) },
            onRemoveClick = { onIntent(BundleEditorIntent.AttachmentRemoved(it)) },
            onAddImageClick = onAddImageClick,
            onAddPdfClick = onAddPdfClick
        )
    }
}

@Composable
private fun FormSection(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val spacing = LocalSpacing.current
    Column(modifier = modifier) {
        CmSectionHeader(title)
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Column(
                modifier = Modifier.padding(spacing.md),
                verticalArrangement = Arrangement.spacedBy(spacing.sm),
                content = content
            )
        }
    }
}

@Composable
private fun CategoryPicker(
    selectedName: String,
    categories: List<ServiceCategory>,
    enabled: Boolean,
    onSelect: (ServiceCategoryId) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = enabled && it },
        modifier = modifier
    ) {
        OutlinedTextField(
            value = selectedName,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            enabled = enabled,
            shape = MaterialTheme.shapes.medium,
            label = { Text(stringResource(Res.string.service_editor_category)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled)
                .fillMaxWidth()
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            categories.forEach { category ->
                DropdownMenuItem(
                    text = { Text(category.name) },
                    onClick = {
                        onSelect(category.id)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun DatePickerField(date: Long, enabled: Boolean, label: String, onDatePicked: (Long) -> Unit) {
    var showDatePicker by remember { mutableStateOf(false) }
    val locale = Locale.getDefault()
    val zone = TimeZone.getDefault()
    val formattedDate = remember(date, locale, zone) {
        DateFormat.getDateInstance(DateFormat.MEDIUM, locale).apply { timeZone = zone }.format(Date(date))
    }

    OutlinedTextField(
        value = formattedDate,
        onValueChange = {},
        readOnly = true,
        singleLine = true,
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        label = { Text(label) },
        trailingIcon = {
            IconButton(onClick = { showDatePicker = true }, enabled = enabled) {
                Icon(
                    painter = painterResource(Res.drawable.calendar_month),
                    contentDescription = label
                )
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { showDatePicker = true }
    )

    if (showDatePicker) {
        CmDatePickerDialog(
            initialDateMillis = date,
            confirmLabel = stringResource(Res.string.confirm),
            dismissLabel = stringResource(Res.string.cancel),
            onConfirm = {
                onDatePicked(it)
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false }
        )
    }
}

@Composable
private fun ConfirmationDialog(
    conflict: BundleMileageConflict?,
    onConfirmUpdate: () -> Unit,
    onConfirmKeep: () -> Unit,
    onDismiss: () -> Unit
) {
    conflict?.let {
        val numberFormat = remember { NumberFormat.getIntegerInstance() }
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(Res.string.mileage_conflict_title)) },
            text = {
                Text(
                    stringResource(
                        Res.string.mileage_conflict_text,
                        numberFormat.format(it.carMileage),
                        numberFormat.format(it.recordMileage)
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
            }
        )
    }
}

@Composable
private fun LoadingContent(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator()
    }
}

@Composable
private fun NotFoundContent(onBackClick: () -> Unit, modifier: Modifier = Modifier) {
    val spacing = LocalSpacing.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(spacing.xxl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(Res.string.bundle_editor_unavailable),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(spacing.xs))
        Text(
            text = stringResource(Res.string.bundle_editor_unavailable_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(spacing.xl))
        TextButton(onClick = onBackClick) {
            Text(stringResource(Res.string.go_back))
        }
    }
}

@Composable
private fun SaveBar(isDirty: Boolean, isBusy: Boolean, onClick: () -> Unit) {
    val spacing = LocalSpacing.current
    Surface(tonalElevation = 3.dp) {
        Button(
            onClick = onClick,
            enabled = !isBusy && isDirty,
            shapes = ButtonDefaults.shapes(),
            contentPadding = ButtonDefaults.contentPaddingFor(ButtonDefaults.MediumContainerHeight),
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = spacing.md, vertical = spacing.sm)
                .height(52.dp)
        ) {
            if (isBusy) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Text(stringResource(Res.string.save))
            }
        }
    }
}

private val TextKeyboard = KeyboardOptions(
    capitalization = KeyboardCapitalization.Sentences,
    imeAction = ImeAction.Next
)

private val NumberKeyboard = KeyboardOptions(
    keyboardType = KeyboardType.Number,
    imeAction = ImeAction.Next
)

private val NoteKeyboard = KeyboardOptions(
    capitalization = KeyboardCapitalization.Sentences,
    imeAction = ImeAction.Default
)

private fun digitsOnly(value: String): String = value.filter(Char::isDigit)

@Composable
private fun BundleFieldError.message(field: BundleField): String = when (this) {
    Required -> stringResource(Res.string.error_required)

    Invalid -> when (field) {
        BundleField.AT_MILEAGE -> stringResource(LocalFormatSettings.current.distanceUnit.invalidMileageErrorRes())
        BundleField.TOTAL_PRICE -> stringResource(Res.string.error_invalid_price)
        else -> stringResource(Res.string.error_invalid)
    }

    is TooLong -> stringResource(Res.string.error_too_long, maxLength)

    is MileageOutOfSequence -> toText()

    NextDueBeforeRecord -> stringResource(Res.string.error_next_due_before_record)

    AtLeastOneItemRequired -> stringResource(Res.string.error_at_least_one_item)
}

@Composable
private fun BundleFieldError.itemMessage(field: BundleItemField): String = when (this) {
    Required -> stringResource(Res.string.error_required)

    Invalid -> when (field) {
        BundleItemField.PRICE -> stringResource(Res.string.error_invalid_price)
        BundleItemField.NEXT_DUE_KM -> stringResource(LocalFormatSettings.current.distanceUnit.invalidMileageErrorRes())
        else -> stringResource(Res.string.error_invalid)
    }

    is TooLong -> stringResource(Res.string.error_too_long, maxLength)

    is MileageOutOfSequence -> toText()

    NextDueBeforeRecord -> stringResource(Res.string.error_next_due_before_record)

    AtLeastOneItemRequired -> stringResource(Res.string.error_at_least_one_item)
}

@Composable
private fun MileageOutOfSequence.toText(): String {
    val distanceUnit = LocalFormatSettings.current.distanceUnit
    val nf = remember { NumberFormat.getIntegerInstance() }
    return when {
        min != null && max != null ->
            stringResource(distanceUnit.mileageBetweenErrorRes(), nf.format(min), nf.format(max))

        min != null -> stringResource(distanceUnit.mileageMinErrorRes(), nf.format(min))

        max != null -> stringResource(distanceUnit.mileageMaxErrorRes(), nf.format(max))

        else -> stringResource(Res.string.error_mileage_invalid)
    }
}

@Preview(name = "Create bundle", showBackground = true)
@Preview(name = "Create bundle · dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun BundleEditorCreatePreview() = AppTheme {
    val carId = CarId("car-1")
    val cat1 = ServiceCategory(ServiceCategoryId("cat-1"), "Oil Change")
    val cat2 = ServiceCategory(ServiceCategoryId("cat-2"), "Brake Service")
    BundleEditorContent(
        state = Form(
            input = ServiceBundleFormInput(
                carId = carId,
                title = "60k TO",
                date = 1_750_000_000_000L,
                atMileage = "60000",
                items = listOf(
                    ServiceBundleItemFormInput(key = "1", categoryId = cat1.id, price = "3500"),
                    ServiceBundleItemFormInput(key = "2", categoryId = cat2.id, price = "4500")
                )
            ),
            car = Car(
                id = carId,
                brand = "Toyota",
                model = "Camry",
                year = 2020,
                note = null,
                vin = null,
                plateCountry = null,
                plate = null,
                mileage = 60_000L,
                photoUri = null,
                createdAt = 0L,
                updatedAt = 0L
            ),
            categories = listOf(cat1, cat2)
        ),
        editorMode = BundleEditorMode.Create(carId),
        onIntent = {}
    )
}

@Preview(name = "Edit bundle lump sum", showBackground = true)
@Composable
private fun BundleEditorEditPreview() = AppTheme {
    val carId = CarId("car-1")
    val cat1 = ServiceCategory(ServiceCategoryId("cat-1"), "Scheduled Maintenance")
    BundleEditorContent(
        state = Form(
            input = ServiceBundleFormInput(
                carId = carId,
                title = "Dealer Service",
                date = 1_750_000_000_000L,
                atMileage = "60000",
                useLumpSumTotal = true,
                totalPrice = "15000",
                items = listOf(
                    ServiceBundleItemFormInput(key = "1", categoryId = cat1.id)
                )
            ),
            car = Car(
                id = carId,
                brand = "Toyota",
                model = "Camry",
                year = 2020,
                note = null,
                vin = null,
                plateCountry = null,
                plate = null,
                mileage = 60_000L,
                photoUri = null,
                createdAt = 0L,
                updatedAt = 0L
            ),
            categories = listOf(cat1)
        ),
        editorMode = BundleEditorMode.Edit(ServiceBundleId("bundle-1")),
        onIntent = {}
    )
}
