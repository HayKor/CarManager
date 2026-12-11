package ru.haykor.carmanager.feature.bundleEditor.ui

import android.content.res.Configuration
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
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
            CmEditorTopAppBar(
                title = stringResource(
                    if (isNew) {
                        Res.string.create_service_bundle_title
                    } else {
                        Res.string.edit_service_bundle_title
                    }
                ),
                onBackClick = { onIntent(BundleEditorIntent.BackClicked) },
                onDeleteClick = if (editorMode is BundleEditorMode.Edit) {
                    { onIntent(BundleEditorIntent.DeleteClicked) }
                } else {
                    null
                },
                scrollBehavior = scrollBehavior
            )
        },
        bottomBar = {
            if (state is Form) {
                CmSaveBar(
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
            BundleEditorState.Loading -> CmCenteredLoading(Modifier.padding(padding))

            BundleEditorState.NotFound -> CmEmptyState(
                title = stringResource(Res.string.bundle_editor_unavailable),
                description = stringResource(Res.string.bundle_editor_unavailable_description),
                actionLabel = stringResource(Res.string.go_back),
                onAction = { onIntent(BundleEditorIntent.BackClicked) },
                useTextAction = true,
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

    val attachmentPickers = rememberAttachmentPickers { path, kind ->
        onIntent(BundleEditorIntent.AttachmentPicked(path, kind))
    }

    form.mileageConflict?.let { conflict ->
        MileageConflictDialog(
            carMileage = conflict.carMileage,
            recordMileage = conflict.recordMileage,
            onConfirmUpdate = { onIntent(BundleEditorIntent.UpdateCarMileageClicked) },
            onConfirmKeep = { onIntent(BundleEditorIntent.KeepCarMileageClicked) },
            onDismiss = { onIntent(BundleEditorIntent.DismissSaveClicked) }
        )
    }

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
            CarContextSection(form.car, modifier = Modifier.cmAnimateItem())
        }

        item(key = "visit") {
            CmFormSection(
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
                    keyboardOptions = CmKeyboardOptions.Sentences,
                    modifier = Modifier.fillMaxWidth()
                )

                CmDatePickerField(
                    date = input.date,
                    enabled = !form.isBusy,
                    label = stringResource(Res.string.service_editor_date),
                    onDatePicked = { onIntent(BundleEditorIntent.DatePicked(it)) }
                )

                FormTextField(
                    value = input.atMileage,
                    onValueChange = {
                        onIntent(BundleEditorIntent.FieldChanged(BundleField.AT_MILEAGE, it.digitsOnly()))
                    },
                    onFocusLost = { onIntent(BundleEditorIntent.FieldBlurred(BundleField.AT_MILEAGE)) },
                    label = stringResource(Res.string.field_mileage),
                    error = form.errors[BundleField.AT_MILEAGE]?.message(BundleField.AT_MILEAGE),
                    suffix = stringResource(formatSettings.distanceUnit.unitRes()),
                    enabled = !form.isBusy,
                    keyboardOptions = CmKeyboardOptions.Number,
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
                    keyboardOptions = CmKeyboardOptions.Note,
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
                    enter = CmMotion.ExpandVertical,
                    exit = CmMotion.CollapseVertical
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
                onAddImageClick = attachmentPickers.launchImage,
                onAddPdfClick = attachmentPickers.launchPdf,
                modifier = Modifier.cmAnimateItem()
            )
        }
    }
}

@Composable
private fun PricingSection(form: Form, onIntent: (BundleEditorIntent) -> Unit, modifier: Modifier = Modifier) {
    val spacing = LocalSpacing.current
    val currency = LocalFormatSettings.current.currency

    CmFormSection(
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
            enter = CmMotion.ExpandVertical,
            exit = CmMotion.CollapseVertical
        ) {
            FormTextField(
                value = form.input.totalPrice,
                onValueChange = {
                    onIntent(BundleEditorIntent.FieldChanged(BundleField.TOTAL_PRICE, it.digitsOnly()))
                },
                onFocusLost = { onIntent(BundleEditorIntent.FieldBlurred(BundleField.TOTAL_PRICE)) },
                label = stringResource(Res.string.bundle_editor_total_price),
                error = form.errors[BundleField.TOTAL_PRICE]?.message(BundleField.TOTAL_PRICE),
                suffix = currency.symbol,
                enabled = !form.isBusy,
                keyboardOptions = CmKeyboardOptions.Number,
                modifier = Modifier.fillMaxWidth()
            )
        }

        AnimatedVisibility(
            visible = !form.input.useLumpSumTotal,
            enter = CmMotion.ExpandVertical,
            exit = CmMotion.CollapseVertical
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
                        onIntent(BundleEditorIntent.ItemFieldChanged(item.key, BundleItemField.PRICE, it.digitsOnly()))
                    },
                    onFocusLost = { onIntent(BundleEditorIntent.ItemFieldBlurred(item.key, BundleItemField.PRICE)) },
                    label = stringResource(Res.string.service_editor_price),
                    hint = stringResource(Res.string.hint_optional),
                    error = errors[BundleItemField.PRICE]?.itemMessage(BundleItemField.PRICE),
                    suffix = formatSettings.currency.symbol,
                    enabled = !form.isBusy,
                    keyboardOptions = CmKeyboardOptions.Number,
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
                    keyboardOptions = CmKeyboardOptions.Sentences,
                    modifier = Modifier.weight(1f)
                )
            }

            if (nextDue?.rule != null) {
                NextDuePanel(
                    kmText = nextDue.kmText,
                    date = nextDue.date,
                    fallbackDate = form.input.date,
                    expanded = nextDue.expanded,
                    canReset = nextDue.kmTouched || nextDue.dateTouched,
                    kmError = errors[BundleItemField.NEXT_DUE_KM]?.itemMessage(BundleItemField.NEXT_DUE_KM),
                    enabled = !form.isBusy,
                    onExpandedChange = { onIntent(BundleEditorIntent.ItemNextDueExpanded(item.key, it)) },
                    onKmChange = {
                        onIntent(BundleEditorIntent.ItemFieldChanged(item.key, BundleItemField.NEXT_DUE_KM, it))
                    },
                    onKmBlur = { onIntent(BundleEditorIntent.ItemFieldBlurred(item.key, BundleItemField.NEXT_DUE_KM)) },
                    onDatePicked = { onIntent(BundleEditorIntent.ItemNextDueDatePicked(item.key, it)) },
                    onResetClick = { onIntent(BundleEditorIntent.ItemResetNextDueClicked(item.key)) }
                )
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
    CmFormSection(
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
private fun BundleFieldError.message(field: BundleField): String = when (this) {
    Required -> stringResource(Res.string.error_required)

    Invalid -> when (field) {
        BundleField.AT_MILEAGE -> stringResource(LocalFormatSettings.current.distanceUnit.invalidMileageErrorRes())
        BundleField.TOTAL_PRICE -> stringResource(Res.string.error_invalid_price)
        else -> stringResource(Res.string.error_invalid)
    }

    is TooLong -> stringResource(Res.string.error_too_long, maxLength)

    is MileageOutOfSequence -> toUiMessage()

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

    is MileageOutOfSequence -> toUiMessage()

    NextDueBeforeRecord -> stringResource(Res.string.error_next_due_before_record)

    AtLeastOneItemRequired -> stringResource(Res.string.error_at_least_one_item)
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
