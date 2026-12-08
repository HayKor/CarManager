package ru.haykor.carmanager.feature.serviceEditor.ui

import android.content.res.Configuration
import android.util.Log
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import io.github.vinceglb.filekit.*
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import ru.haykor.carmanager.*
import ru.haykor.carmanager.core.designsystem.CmDatePickerDialog
import ru.haykor.carmanager.core.designsystem.CmSectionHeader
import ru.haykor.carmanager.core.designsystem.FormTextField
import ru.haykor.carmanager.core.designsystem.LocalSpacing
import ru.haykor.carmanager.core.designsystem.UnsavedChangesDialog
import ru.haykor.carmanager.core.designsystem.cmSegmentedShape
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.model.*
import ru.haykor.carmanager.core.presentation.coroutines.ObserveAsEvents
import ru.haykor.carmanager.core.ui.CarCard
import ru.haykor.carmanager.core.ui.CmZIndex
import ru.haykor.carmanager.core.ui.LocalFormatSettings
import ru.haykor.carmanager.core.ui.aboveSharedElements
import ru.haykor.carmanager.core.ui.invalidMileageErrorRes
import ru.haykor.carmanager.core.ui.mileageBetweenErrorRes
import ru.haykor.carmanager.core.ui.mileageMaxErrorRes
import ru.haykor.carmanager.core.ui.mileageMinErrorRes
import ru.haykor.carmanager.core.ui.mileageRes
import ru.haykor.carmanager.core.ui.nextDueLabelRes
import ru.haykor.carmanager.core.ui.sharedBounds
import ru.haykor.carmanager.core.ui.sharedElement
import ru.haykor.carmanager.core.ui.theme.AppTheme
import ru.haykor.carmanager.core.ui.toUiText
import ru.haykor.carmanager.core.ui.transitionAnimation
import ru.haykor.carmanager.core.ui.unitRes
import ru.haykor.carmanager.feature.serviceEditor.component.*
import ru.haykor.carmanager.feature.serviceEditor.component.ServiceEditorState.Form
import java.text.DateFormat
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.*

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

            is ServiceEditorEvent.PhotoImportFailed -> {
                Toast.makeText(context, getString(event.error.toUiText()), Toast.LENGTH_SHORT).show()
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
            TopAppBar(
                title = {
                    Text(
                        stringResource(
                            if (isNew) {
                                Res.string.create_service_record_title
                            } else {
                                Res.string.edit_service_record_title
                            }
                        )
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { onIntent(ServiceEditorIntent.BackClicked) }) {
                        Icon(
                            painter = painterResource(Res.drawable.chevron_left),
                            contentDescription = stringResource(Res.string.go_back)
                        )
                    }
                },
                actions = {
                    if (editorMode is EditorMode.Edit) {
                        IconButton(onClick = { onIntent(ServiceEditorIntent.DeleteClicked) }) {
                            Icon(
                                painter = painterResource(Res.drawable.delete),
                                contentDescription = null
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
                    onClick = { onIntent(ServiceEditorIntent.SaveClicked) }
                )
            }
        },
        modifier = modifier
            .then(sharedTransitionModifier)
            .nestedScroll(scrollBehavior.nestedScrollConnection)
    ) { padding ->
        when (state) {
            ServiceEditorState.Loading -> LoadingContent(Modifier.padding(padding))

            ServiceEditorState.NotFound -> NotFoundContent(
                onBackClick = { onIntent(ServiceEditorIntent.BackClicked) },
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

    ConfirmationDialog(
        conflict = form.mileageConflict,
        onConfirmUpdate = { onIntent(ServiceEditorIntent.UpdateCarMileageClicked) },
        onConfirmKeep = { onIntent(ServiceEditorIntent.KeepCarMileageClicked) },
        onDismiss = { onIntent(ServiceEditorIntent.DismissSaveClicked) }
    )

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
        Column {
            CmSectionHeader(stringResource(Res.string.service_editor_section_car))
            CarCard(
                car = form.car,
                onClick = {},
                shapes = cmSegmentedShape(0, 1)
            )
        }

        Spacer(Modifier.height(spacing.xs))
        FormSection(stringResource(Res.string.service_editor_section_record)) {
            CategoryPicker(
                selectedName = form.categories.first { it.id == input.categoryId }.name,
                categories = form.categories,
                enabled = !form.isBusy,
                onSelect = { onIntent(ServiceEditorIntent.CategoryPicked(it)) },
                modifier = Modifier.fillMaxWidth()
            )

            DatePickerField(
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
                    inputFilter = ::digitsOnly,
                    keyboardOptions = NumberKeyboard,
                    modifier = Modifier.weight(1f)
                )
                ServiceField(
                    field = RecordField.PRICE,
                    value = input.price,
                    form = form,
                    onIntent = onIntent,
                    hint = stringResource(Res.string.hint_optional),
                    suffix = formatSettings.currency.symbol,
                    inputFilter = ::digitsOnly,
                    keyboardOptions = NumberKeyboard,
                    modifier = Modifier.weight(1f)
                )
            }
            PhotoPicker(
                photoPath = form.input.photoUri,
                onImageClicked = { onIntent(ServiceEditorIntent.ImageClicked) },
                onPicked = { image ->
                    onIntent(ServiceEditorIntent.ImagePicked(image?.path))
                },
                onRemoveClicked = { onIntent(ServiceEditorIntent.ImageUnpinned) }
            )
        }

        Spacer(Modifier.height(spacing.xs))
        NextDueSection(form = form, onIntent = onIntent)

        Spacer(Modifier.height(spacing.xs))
        FormSection(stringResource(Res.string.service_editor_section_note)) {
            ServiceField(
                field = RecordField.NOTE,
                value = input.note,
                form = form,
                onIntent = onIntent,
                singleLine = false,
                minLines = 1,
                maxLines = 6,
                hint = stringResource(Res.string.hint_optional),
                keyboardOptions = NoteKeyboard
            )
        }

        Spacer(Modifier.height(spacing.md))
    }
}

@Composable
private fun NextDueSection(form: Form, onIntent: (ServiceEditorIntent) -> Unit, modifier: Modifier = Modifier) {
    val spacing = LocalSpacing.current
    val distanceUnit = LocalFormatSettings.current.distanceUnit
    val nextDue = form.nextDue
    val rule = nextDue.rule

    Column(modifier) {
        CmSectionHeader(stringResource(Res.string.service_editor_section_next_due))
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Column(modifier = Modifier.padding(spacing.md)) {
                if (rule == null) {
                    Text(
                        text = stringResource(Res.string.service_editor_next_due_no_rule),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    return@Column
                }

                val locale = Locale.getDefault()
                val zone = TimeZone.getDefault()
                val numberFormat = remember(locale) { NumberFormat.getIntegerInstance(locale) }
                val dateFormat = remember(locale, zone) { SimpleDateFormat("d MMM", locale).apply { timeZone = zone } }
                val summary = listOfNotNull(
                    nextDue.kmText.toLongOrNull()
                        ?.let { stringResource(distanceUnit.mileageRes(), numberFormat.format(it)) },
                    nextDue.date?.let { dateFormat.format(Date(it)) }
                ).joinToString(" / ")
                val chevronRotation by animateFloatAsState(
                    targetValue = if (nextDue.expanded) 90f else 0f,
                    animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                    label = "Next time chevron"
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable(role = Role.Button) {
                            onIntent(ServiceEditorIntent.NextDueExpanded(!nextDue.expanded))
                        }
                        .heightIn(min = 48.dp)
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
                    modifier = Modifier.fillMaxWidth(),
                    enter = expandVertically(expandFrom = Alignment.Top),
                    exit = shrinkVertically(shrinkTowards = Alignment.Top)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(top = spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(spacing.sm)
                    ) {
                        FormTextField(
                            value = nextDue.kmText,
                            onValueChange = {
                                onIntent(ServiceEditorIntent.FieldChanged(RecordField.NEXT_DUE_KM, digitsOnly(it)))
                            },
                            onFocusLost = {
                                if (nextDue.expanded) {
                                    onIntent(ServiceEditorIntent.FieldBlurred(RecordField.NEXT_DUE_KM))
                                }
                            },
                            label = stringResource(distanceUnit.nextDueLabelRes()),
                            error = form.errors[RecordField.NEXT_DUE_KM]
                                ?.message(RecordField.NEXT_DUE_KM),
                            suffix = stringResource(distanceUnit.unitRes()),
                            enabled = !form.isBusy,
                            keyboardOptions = NumberKeyboard,
                            modifier = Modifier.fillMaxWidth()
                        )
                        DatePickerField(
                            date = nextDue.date ?: form.input.date,
                            enabled = !form.isBusy,
                            label = stringResource(Res.string.service_editor_next_due_date),
                            onDatePicked = { onIntent(ServiceEditorIntent.NextDueDatePicked(it)) }
                        )
                        TextButton(
                            onClick = { onIntent(ServiceEditorIntent.ResetNextDueClicked) },
                            enabled = !form.isBusy && (nextDue.kmTouched || nextDue.dateTouched)
                        ) {
                            Text(stringResource(Res.string.service_editor_next_due_reset))
                        }
                    }
                }
            }
        }
    }
}

/**
 * Passes [io.github.vinceglb.filekit.PlatformFile].`path` to the component
 */
@Composable
private fun PhotoPicker(
    photoPath: String?,
    onImageClicked: () -> Unit,
    onPicked: (PlatformFile?) -> Unit,
    onRemoveClicked: () -> Unit
) {
    val launcher = rememberFilePickerLauncher(
        type = FileKitType.Image,
        onError = { failure -> Log.d("PhotoPicker", "Picker failed: ${failure.message}") }
    ) { image ->
        // image is a PlatformFile, or null when the user cancelled
        Log.d("PhotoPicker", "Picked ${image?.path}")
        onPicked(image)
    }

    val tileSize = 80.dp
    val badgeSize = 28.dp
    val overhang = badgeSize / 2 // how far the badge sticks out past the tile corner

    // Outer box is larger than the tile so the badge stays inside its bounds (and stays tappable)
    Box(Modifier.size(tileSize + overhang)) {
        // The tile itself (clipped)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .padding(top = overhang, end = overhang)
                .fillMaxSize()
                .clip(ListItemDefaults.shapes().shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable(
                    onClick = if (photoPath != null) {
                        { onImageClicked() }
                    } else {
                        { launcher.launch() }
                    }
                )
        ) {
            if (photoPath != null) {
                val file = FileKit.filesDir.resolve(photoPath)
                AsyncImage(
                    model = file,
                    contentDescription = file.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .sharedElement(key = photoPath)
                        .matchParentSize()
                )
            } else {
                Icon(
                    painter = painterResource(Res.drawable.plus),
                    contentDescription = "Add photo"
                )
            }
        }

        // Remove badge, centered on the tile's top-right corner
        if (photoPath != null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .aboveSharedElements(CmZIndex.SHARED)
                    .transitionAnimation()
                    .size(badgeSize)
                    .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                    .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
                    .clip(CircleShape)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = "Remove photo",
                        onClick = onRemoveClicked
                    )
            ) {
                Icon(
                    painter = painterResource(Res.drawable.close),
                    contentDescription = "Remove photo",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun ConfirmationDialog(
    conflict: MileageConflict?,
    onConfirmUpdate: () -> Unit,
    onConfirmKeep: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    conflict?.let { conflict ->
        val numberFormat = remember { NumberFormat.getIntegerInstance() }
        AlertDialog(
            onDismissRequest = onDismiss,
            title = {
                Text(stringResource(Res.string.mileage_conflict_title))
            },
            text = {
                Text(
                    stringResource(
                        Res.string.mileage_conflict_text,
                        numberFormat.format(conflict.carMileage),
                        numberFormat.format(conflict.recordMileage)
                    )
                )
            },
            confirmButton = {
                Row {
                    TextButton(
                        onClick = onConfirmKeep
                    ) {
                        Text(stringResource(Res.string.keep), color = MaterialTheme.colorScheme.error)
                    }
                    TextButton(
                        onClick = onConfirmUpdate
                    ) {
                        Text(stringResource(Res.string.update), color = MaterialTheme.colorScheme.error)
                    }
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
private fun FormSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    val spacing = LocalSpacing.current
    Column {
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
    keyboardOptions: KeyboardOptions = TextKeyboard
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
            text = stringResource(Res.string.service_editor_unavailable),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(spacing.xs))
        Text(
            text = stringResource(Res.string.service_editor_unavailable_description),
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

// endregion

// region utils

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

    is MileageOutOfSequence -> toText()

    NextDueBeforeRecord -> stringResource(Res.string.error_next_due_before_record)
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
