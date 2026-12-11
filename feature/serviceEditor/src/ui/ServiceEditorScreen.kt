package ru.haykor.carmanager.feature.serviceEditor.ui

import android.content.res.Configuration
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import ru.haykor.carmanager.*
import ru.haykor.carmanager.core.designsystem.CmCenteredLoading
import ru.haykor.carmanager.core.designsystem.CmDatePickerField
import ru.haykor.carmanager.core.designsystem.CmEditorTopAppBar
import ru.haykor.carmanager.core.designsystem.CmEmptyState
import ru.haykor.carmanager.core.designsystem.CmFormSection
import ru.haykor.carmanager.core.designsystem.CmKeyboardOptions
import ru.haykor.carmanager.core.designsystem.CmSaveBar
import ru.haykor.carmanager.core.designsystem.FormTextField
import ru.haykor.carmanager.core.designsystem.LocalSpacing
import ru.haykor.carmanager.core.designsystem.UnsavedChangesDialog
import ru.haykor.carmanager.core.designsystem.digitsOnly
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.model.*
import ru.haykor.carmanager.core.presentation.coroutines.ObserveAsEvents
import ru.haykor.carmanager.core.ui.AttachmentStrip
import ru.haykor.carmanager.core.ui.CarContextSection
import ru.haykor.carmanager.core.ui.CategoryPicker
import ru.haykor.carmanager.core.ui.LocalFormatSettings
import ru.haykor.carmanager.core.ui.MileageConflictDialog
import ru.haykor.carmanager.core.ui.NextDuePanel
import ru.haykor.carmanager.core.ui.invalidMileageErrorRes
import ru.haykor.carmanager.core.ui.nextDueLabelRes
import ru.haykor.carmanager.core.ui.rememberAttachmentPickers
import ru.haykor.carmanager.core.ui.sharedBounds
import ru.haykor.carmanager.core.ui.theme.AppTheme
import ru.haykor.carmanager.core.ui.toUiMessage
import ru.haykor.carmanager.core.ui.toUiText
import ru.haykor.carmanager.core.ui.unitRes
import ru.haykor.carmanager.feature.serviceEditor.component.*
import ru.haykor.carmanager.feature.serviceEditor.component.ServiceEditorState.Form

// region composables

@Composable
fun ServiceEditorScreen(component: ServiceEditorComponent, modifier: Modifier = Modifier) {
    val state by component.state.subscribeAsState()

    val context = LocalContext.current
    ObserveAsEvents(component.events) { event ->
        when (event) {
            is ServiceEditorEvent.StorageError -> {
                Toast.makeText(context, getString(event.error.toUiText()), Toast.LENGTH_SHORT).show()
            }

            is ServiceEditorEvent.DeleteFailed -> {
                Toast.makeText(context, getString(event.error.toUiText()), Toast.LENGTH_SHORT).show()
            }

            is ServiceEditorEvent.AttachmentImportFailed -> {
                Toast.makeText(context, getString(event.error.toUiText()), Toast.LENGTH_SHORT).show()
            }

            ServiceEditorEvent.PdfOpenFailed -> {
                Toast.makeText(context, getString(Res.string.attachments_open_pdf_no_app), Toast.LENGTH_SHORT).show()
            }
        }
    }

    ServiceEditorContent(
        state = state,
        editorMode = component.editorMode,
        onIntent = component::accept,
        modifier = modifier
    )
}

@Composable
internal fun ServiceEditorContent(
    state: ServiceEditorState,
    editorMode: EditorMode,
    onIntent: (ServiceEditorIntent) -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val isNew = editorMode is EditorMode.Create
    val sharedTransitionModifier = if (editorMode is EditorMode.Edit) {
        Modifier.sharedBounds(key = editorMode.recordId.value)
    } else {
        Modifier
    }

    Scaffold(
        topBar = {
            CmEditorTopAppBar(
                title = stringResource(
                    if (isNew) {
                        Res.string.create_service_record_title
                    } else {
                        Res.string.edit_service_record_title
                    }
                ),
                onBackClick = { onIntent(ServiceEditorIntent.BackClicked) },
                onDeleteClick = if (editorMode is EditorMode.Edit) {
                    { onIntent(ServiceEditorIntent.DeleteClicked) }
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
                    onClick = { onIntent(ServiceEditorIntent.SaveClicked) }
                )
            }
        },
        modifier = modifier
            .then(sharedTransitionModifier)
            .nestedScroll(scrollBehavior.nestedScrollConnection)
    ) { padding ->
        when (state) {
            ServiceEditorState.Loading -> CmCenteredLoading(Modifier.padding(padding))

            ServiceEditorState.NotFound -> CmEmptyState(
                title = stringResource(Res.string.service_editor_unavailable),
                description = stringResource(Res.string.service_editor_unavailable_description),
                actionLabel = stringResource(Res.string.go_back),
                onAction = { onIntent(ServiceEditorIntent.BackClicked) },
                useTextAction = true,
                modifier = Modifier.padding(padding)
            )

            is Form -> ServiceEditorForm(
                form = state,
                onIntent = onIntent,
                modifier = Modifier.padding(padding)
            )
        }
    }
}

@Composable
private fun ServiceEditorForm(form: Form, onIntent: (ServiceEditorIntent) -> Unit, modifier: Modifier = Modifier) {
    val spacing = LocalSpacing.current
    val formatSettings = LocalFormatSettings.current
    val input = form.input

    form.mileageConflict?.let { conflict ->
        MileageConflictDialog(
            carMileage = conflict.carMileage,
            recordMileage = conflict.recordMileage,
            onConfirmUpdate = { onIntent(ServiceEditorIntent.UpdateCarMileageClicked) },
            onConfirmKeep = { onIntent(ServiceEditorIntent.KeepCarMileageClicked) },
            onDismiss = { onIntent(ServiceEditorIntent.DismissSaveClicked) }
        )
    }

    if (form.isExitDialogVisible) {
        UnsavedChangesDialog(
            onDismiss = { onIntent(ServiceEditorIntent.DialogDismissed) },
            onSave = { onIntent(ServiceEditorIntent.DialogConfirmClicked) },
            onDiscard = { onIntent(ServiceEditorIntent.DialogIgnoreClicked) }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = spacing.md, vertical = spacing.xs)
    ) {
        CarContextSection(form.car)

        Spacer(Modifier.height(spacing.xs))
        CmFormSection(stringResource(Res.string.service_editor_section_record)) {
            CategoryPicker(
                selectedName = form.categories.first { it.id == input.categoryId }.name,
                categories = form.categories,
                enabled = !form.isBusy,
                onSelect = { onIntent(ServiceEditorIntent.CategoryPicked(it)) },
                modifier = Modifier.fillMaxWidth()
            )

            CmDatePickerField(
                date = input.date,
                enabled = !form.isBusy,
                label = stringResource(Res.string.service_editor_date),
                onDatePicked = { onIntent(ServiceEditorIntent.DatePicked(it)) }
            )

            Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                ServiceField(
                    field = RecordField.AT_MILEAGE,
                    value = input.atMileage,
                    form = form,
                    onIntent = onIntent,
                    suffix = stringResource(formatSettings.distanceUnit.unitRes()),
                    inputFilter = String::digitsOnly,
                    keyboardOptions = CmKeyboardOptions.Number,
                    modifier = Modifier.weight(1f)
                )
                ServiceField(
                    field = RecordField.PRICE,
                    value = input.price,
                    form = form,
                    onIntent = onIntent,
                    hint = stringResource(Res.string.hint_optional),
                    suffix = formatSettings.currency.symbol,
                    inputFilter = String::digitsOnly,
                    keyboardOptions = CmKeyboardOptions.Number,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(Modifier.height(spacing.xs))
        AttachmentsSection(form = form, onIntent = onIntent)

        Spacer(Modifier.height(spacing.xs))
        NextDueSection(form = form, onIntent = onIntent)

        Spacer(Modifier.height(spacing.xs))
        CmFormSection(stringResource(Res.string.service_editor_section_note)) {
            ServiceField(
                field = RecordField.NOTE,
                value = input.note,
                form = form,
                onIntent = onIntent,
                singleLine = false,
                minLines = 1,
                maxLines = 6,
                hint = stringResource(Res.string.hint_optional),
                keyboardOptions = CmKeyboardOptions.Note
            )
        }

        Spacer(Modifier.height(spacing.md))
    }
}

@Composable
private fun NextDueSection(form: Form, onIntent: (ServiceEditorIntent) -> Unit, modifier: Modifier = Modifier) {
    val nextDue = form.nextDue

    CmFormSection(
        title = stringResource(Res.string.service_editor_section_next_due),
        modifier = modifier
    ) {
        if (nextDue.rule == null) {
            Text(
                text = stringResource(Res.string.service_editor_next_due_no_rule),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@CmFormSection
        }

        NextDuePanel(
            kmText = nextDue.kmText,
            date = nextDue.date,
            fallbackDate = form.input.date,
            expanded = nextDue.expanded,
            canReset = nextDue.kmTouched || nextDue.dateTouched,
            kmError = form.errors[RecordField.NEXT_DUE_KM]?.message(RecordField.NEXT_DUE_KM),
            enabled = !form.isBusy,
            onExpandedChange = { onIntent(ServiceEditorIntent.NextDueExpanded(it)) },
            onKmChange = { onIntent(ServiceEditorIntent.FieldChanged(RecordField.NEXT_DUE_KM, it)) },
            onKmBlur = { onIntent(ServiceEditorIntent.FieldBlurred(RecordField.NEXT_DUE_KM)) },
            onDatePicked = { onIntent(ServiceEditorIntent.NextDueDatePicked(it)) },
            onResetClick = { onIntent(ServiceEditorIntent.ResetNextDueClicked) }
        )
    }
}

@Composable
private fun AttachmentsSection(form: Form, onIntent: (ServiceEditorIntent) -> Unit) {
    val pickers = rememberAttachmentPickers { path, kind ->
        onIntent(ServiceEditorIntent.AttachmentPicked(path, kind))
    }

    CmFormSection(stringResource(Res.string.attachments_section)) {
        AttachmentStrip(
            attachments = form.input.attachments,
            isImporting = form.isImporting,
            enabled = !form.isSaving && !form.isDeleting,
            canAddMore = form.canAddAttachment,
            allowedKinds = form.allowedAttachmentKinds,
            onAttachmentClick = { onIntent(ServiceEditorIntent.AttachmentClicked(it)) },
            onRemoveClick = { onIntent(ServiceEditorIntent.AttachmentRemoved(it)) },
            onAddImageClick = pickers.launchImage,
            onAddPdfClick = pickers.launchPdf
        )
    }
}

@Composable
private fun ServiceField(
    field: RecordField,
    value: String,
    form: Form,
    onIntent: (ServiceEditorIntent) -> Unit,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    hint: String? = null,
    suffix: String? = null,
    inputFilter: (String) -> String = { it },
    keyboardOptions: KeyboardOptions = CmKeyboardOptions.Sentences
) {
    FormTextField(
        value = value,
        onValueChange = { onIntent(ServiceEditorIntent.FieldChanged(field, inputFilter(it))) },
        onFocusLost = { onIntent(ServiceEditorIntent.FieldBlurred(field)) },
        label = field.label(),
        error = form.errors[field]?.message(field),
        hint = hint,
        suffix = suffix,
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        enabled = !form.isBusy,
        keyboardOptions = keyboardOptions,
        modifier = modifier.fillMaxWidth()
    )
}

// endregion

// region utils

@Composable
private fun RecordField.label(): String = stringResource(
    when (this) {
        RecordField.AT_MILEAGE -> Res.string.field_mileage
        RecordField.NOTE -> Res.string.field_note
        RecordField.PRICE -> Res.string.service_editor_price
        RecordField.NEXT_DUE_KM -> LocalFormatSettings.current.distanceUnit.nextDueLabelRes()
        RecordField.NEXT_DUE_DATE -> Res.string.service_editor_next_due_date
    }
)

@Composable
private fun RecordFieldError.message(field: RecordField): String = when (this) {
    Required -> stringResource(Res.string.error_required)

    Invalid -> when (field) {
        RecordField.AT_MILEAGE -> stringResource(LocalFormatSettings.current.distanceUnit.invalidMileageErrorRes())
        RecordField.PRICE -> stringResource(Res.string.error_invalid_price)
        RecordField.NOTE -> stringResource(Res.string.error_invalid)
        RecordField.NEXT_DUE_KM -> stringResource(LocalFormatSettings.current.distanceUnit.invalidMileageErrorRes())
        RecordField.NEXT_DUE_DATE -> stringResource(Res.string.error_invalid)
    }

    is TooLong -> stringResource(Res.string.error_too_long, maxLength)

    is MileageOutOfSequence -> toUiMessage()

    NextDueBeforeRecord -> stringResource(Res.string.error_next_due_before_record)
}

// endregion

// region previews

@Preview(name = "Create service record", showBackground = true)
@Preview(name = "Create service record · dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ServiceEditorPreview() {
    val carId = CarId("car-preview")
    val categoryId = ServiceCategoryId("category-preview")
    AppTheme {
        ServiceEditorContent(
            state = Form(
                input = ServiceRecordFormInput(
                    carId = carId,
                    categoryId = categoryId,
                    atMileage = "120000",
                    price = "1500",
                    date = System.currentTimeMillis()
                ),
                car = Car(
                    id = carId,
                    brand = "Toyota",
                    model = "Camry",
                    year = 2018,
                    note = null,
                    vin = null,
                    plateCountry = null,
                    plate = null,
                    mileage = 120000,
                    photoUri = null,
                    createdAt = 0,
                    updatedAt = 0
                ),
                categories = listOf(
                    ServiceCategory(categoryId, "Maintenance")
                )
            ),
            editorMode = EditorMode.Create(carId),
            onIntent = {}
        )
    }
}

@Preview(name = "Unsaved changes", showBackground = true)
@Preview(name = "Unsaved changes · dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ServiceEditorExitDialogPreview() {
    val carId = CarId("car-preview")
    val categoryId = ServiceCategoryId("category-preview")
    val date = 1_750_000_000_000L
    AppTheme {
        ServiceEditorContent(
            state = Form(
                initialInput = ServiceRecordFormInput(
                    carId = carId,
                    categoryId = categoryId,
                    atMileage = "120000",
                    price = "1500",
                    date = date
                ),
                input = ServiceRecordFormInput(
                    carId = carId,
                    categoryId = categoryId,
                    atMileage = "121000",
                    price = "1500",
                    date = date
                ),
                car = Car(
                    id = carId,
                    brand = "Toyota",
                    model = "Camry",
                    year = 2018,
                    note = null,
                    vin = null,
                    plateCountry = null,
                    plate = null,
                    mileage = 120000,
                    photoUri = null,
                    createdAt = 0,
                    updatedAt = 0
                ),
                categories = listOf(
                    ServiceCategory(categoryId, "Maintenance")
                ),
                isExitDialogVisible = true
            ),
            editorMode = EditorMode.Create(carId),
            onIntent = {}
        )
    }
}

@Preview(name = "Mileage mismatch", showBackground = true)
@Preview(name = "Mileage mismatch · dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ServiceEditorDialogPreview() = AppTheme {
    val carId = CarId("car-preview")
    val categoryId = ServiceCategoryId("category-preview")
    ServiceEditorContent(
        state = Form(
            input = ServiceRecordFormInput(
                carId = carId,
                categoryId = categoryId,
                atMileage = "110000",
                price = "1500",
                date = System.currentTimeMillis()
            ),
            mileageConflict = MileageConflict(120_000L, 110_000L),
            car = Car(
                id = carId,
                brand = "Toyota",
                model = "Camry",
                year = 2018,
                note = null,
                vin = null,
                plateCountry = null,
                plate = null,
                mileage = 120000,
                photoUri = null,
                createdAt = 0,
                updatedAt = 0
            ),
            categories = listOf(
                ServiceCategory(categoryId, "Maintenance")
            )
        ),
        editorMode = EditorMode.Create(carId),
        onIntent = {}
    )
}

@Preview(name = "Edit service record", showBackground = true)
@Preview(name = "Edit service record · dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ServiceEditorEditPreview() {
    val carId = CarId("car-id")
    val recordId = ServiceRecordId("record-id")
    val categoryId = ServiceCategoryId("category-preview")
    AppTheme {
        ServiceEditorContent(
            state = Form(
                input = ServiceRecordFormInput(
                    carId = carId,
                    categoryId = categoryId,
                    atMileage = "120000",
                    price = "1500",
                    date = System.currentTimeMillis()
                ),
                car = Car(
                    id = carId,
                    brand = "Toyota",
                    model = "Camry",
                    year = 2018,
                    note = null,
                    vin = null,
                    plateCountry = null,
                    plate = null,
                    mileage = 120000,
                    photoUri = null,
                    createdAt = 0,
                    updatedAt = 0
                ),
                categories = listOf(
                    ServiceCategory(categoryId, "Maintenance")
                )
            ),
            editorMode = EditorMode.Edit(recordId),
            onIntent = {}
        )
    }
}
