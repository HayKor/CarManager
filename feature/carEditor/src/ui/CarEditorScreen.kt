package ru.haykor.carmanager.feature.carEditor.ui

import android.content.res.Configuration
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import ru.haykor.carmanager.*
import ru.haykor.carmanager.core.designsystem.CmDropdownField
import ru.haykor.carmanager.core.designsystem.CmEditorTopAppBar
import ru.haykor.carmanager.core.designsystem.CmEmptyState
import ru.haykor.carmanager.core.designsystem.CmFormSection
import ru.haykor.carmanager.core.designsystem.CmKeyboardOptions
import ru.haykor.carmanager.core.designsystem.CmSaveBar
import ru.haykor.carmanager.core.designsystem.FormTextField
import ru.haykor.carmanager.core.designsystem.LocalSpacing
import ru.haykor.carmanager.core.designsystem.UnsavedChangesDialog
import ru.haykor.carmanager.core.designsystem.digitsOnly
import ru.haykor.carmanager.core.domain.PlateCountry
import ru.haykor.carmanager.core.domain.model.*
import ru.haykor.carmanager.core.presentation.coroutines.ObserveAsEvents
import ru.haykor.carmanager.core.ui.LocalFormatSettings
import ru.haykor.carmanager.core.ui.invalidMileageErrorRes
import ru.haykor.carmanager.core.ui.theme.AppTheme
import ru.haykor.carmanager.core.ui.toUiText
import ru.haykor.carmanager.core.ui.unitRes
import ru.haykor.carmanager.feature.carEditor.component.CarEditorComponent
import ru.haykor.carmanager.feature.carEditor.component.CarEditorEvent
import ru.haykor.carmanager.feature.carEditor.component.CarEditorIntent
import ru.haykor.carmanager.feature.carEditor.component.CarEditorState

@Composable
fun CarEditorScreen(component: CarEditorComponent, modifier: Modifier = Modifier) {
    val state by component.state.subscribeAsState()

    val context = LocalContext.current
    ObserveAsEvents(component.events) { event ->
        when (event) {
            is CarEditorEvent.SaveFailed -> {
                Toast.makeText(context, getString(event.error.toUiText()), Toast.LENGTH_SHORT).show()
            }
        }
    }

    CarEditorContent(
        state = state,
        onIntent = component::accept,
        modifier = modifier
    )
}

@Composable
internal fun CarEditorContent(
    state: CarEditorState,
    onIntent: (CarEditorIntent) -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val isNew = (state as? CarEditorState.Form)?.isNew ?: false

    Scaffold(
        topBar = {
            CmEditorTopAppBar(
                title = stringResource(
                    if (isNew) {
                        Res.string.create_car_title
                    } else {
                        Res.string.edit_car_title
                    }
                ),
                onBackClick = { onIntent(CarEditorIntent.BackClicked) },
                scrollBehavior = scrollBehavior
            )
        },
        bottomBar = {
            if (state is CarEditorState.Form) {
                CmSaveBar(
                    isDirty = state.isDirty,
                    isBusy = state.isSaving,
                    onClick = { onIntent(CarEditorIntent.SaveClicked) }
                )
            }
        },
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection)
    ) { padding ->
        when (state) {
            // Room answers in milliseconds, a spinner would only flicker
            CarEditorState.Loading -> Unit

            CarEditorState.NotFound -> CmEmptyState(
                title = stringResource(Res.string.car_not_found),
                description = stringResource(Res.string.car_not_found_description),
                actionLabel = stringResource(Res.string.go_back),
                onAction = { onIntent(CarEditorIntent.BackClicked) },
                modifier = Modifier.padding(padding)
            )

            is CarEditorState.Form -> CarEditorForm(
                form = state,
                onIntent = onIntent,
                modifier = Modifier.padding(padding)
            )
        }
    }
}

@Composable
private fun CarEditorForm(
    form: CarEditorState.Form,
    onIntent: (CarEditorIntent) -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = LocalSpacing.current
    val distanceUnit = LocalFormatSettings.current.distanceUnit
    val input = form.currentInput

    if (form.isExitDialogVisible) {
        UnsavedChangesDialog(
            onDismiss = { onIntent(CarEditorIntent.DialogDismissed) },
            onSave = { onIntent(CarEditorIntent.DialogConfirmClicked) },
            onDiscard = { onIntent(CarEditorIntent.DialogIgnoreClicked) }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = spacing.md, vertical = spacing.xs)
    ) {
        CmFormSection(stringResource(Res.string.car_editor_section_car)) {
            CarField(CarField.BRAND, input.brand, form, onIntent, keyboardOptions = CmKeyboardOptions.Words)
            CarField(CarField.MODEL, input.model, form, onIntent, keyboardOptions = CmKeyboardOptions.Words)

            Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                CarField(
                    field = CarField.YEAR,
                    value = input.year,
                    form = form,
                    onIntent = onIntent,
                    inputFilter = String::digitsOnly,
                    keyboardOptions = CmKeyboardOptions.Number,
                    modifier = Modifier.weight(1f)
                )
                CarField(
                    field = CarField.MILEAGE,
                    value = input.mileage,
                    form = form,
                    onIntent = onIntent,
                    suffix = stringResource(distanceUnit.unitRes()),
                    inputFilter = String::digitsOnly,
                    keyboardOptions = CmKeyboardOptions.Number,
                    modifier = Modifier.weight(1.4f)
                )
            }
        }

        Spacer(Modifier.height(spacing.xs))
        CmFormSection(stringResource(Res.string.car_editor_section_registration)) {
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                PlateCountryPicker(
                    selected = input.plateCountry,
                    onSelect = { onIntent(CarEditorIntent.PlateCountryChanged(it)) },
                    enabled = !form.isSaving,
                    modifier = Modifier.width(120.dp)
                )
                CarField(
                    field = CarField.PLATE,
                    value = input.plate,
                    form = form,
                    onIntent = onIntent,
                    hint = stringResource(Res.string.hint_optional),
                    placeholder = input.plateCountry.example,
                    keyboardOptions = CmKeyboardOptions.Code,
                    modifier = Modifier.weight(1f)
                )
            }

            CarField(
                field = CarField.VIN,
                value = input.vin,
                form = form,
                onIntent = onIntent,
                hint = stringResource(Res.string.hint_vin),
                keyboardOptions = CmKeyboardOptions.Code
            )
        }

        Spacer(Modifier.height(spacing.xs))
        CmFormSection(stringResource(Res.string.car_editor_section_note)) {
            CarField(
                field = CarField.NOTE,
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

/** Binds a [FormTextField] to one [CarField] of the form: value, error, events. */
@Composable
private fun CarField(
    field: CarField,
    value: String,
    form: CarEditorState.Form,
    onIntent: (CarEditorIntent) -> Unit,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    hint: String? = null,
    placeholder: String? = null,
    suffix: String? = null,
    inputFilter: (String) -> String = { it },
    keyboardOptions: KeyboardOptions = CmKeyboardOptions.Words,
    keyboardActions: KeyboardActions = KeyboardActions.Default
) {
    FormTextField(
        value = value,
        onValueChange = { onIntent(CarEditorIntent.FieldChanged(field, inputFilter(it))) },
        onFocusLost = { onIntent(CarEditorIntent.FieldBlurred(field)) },
        label = field.label(),
        error = form.errors[field]?.message(field, form.currentInput.plateCountry),
        hint = hint,
        placeholder = placeholder,
        suffix = suffix,
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        enabled = !form.isSaving,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
private fun PlateCountryPicker(
    selected: PlateCountry,
    onSelect: (PlateCountry) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    CmDropdownField(
        selectedText = "${selected.flag} ${selected.name}",
        options = PlateCountry.entries,
        label = stringResource(Res.string.car_editor_country),
        onSelect = onSelect,
        optionLabel = { it.displayName() },
        optionLeadingIcon = { Text(it.flag) },
        enabled = enabled,
        modifier = modifier
    )
}

// region Field presentation

@Composable
private fun CarField.label(): String = stringResource(
    when (this) {
        CarField.BRAND -> Res.string.field_brand
        CarField.MODEL -> Res.string.field_model
        CarField.YEAR -> Res.string.field_year
        CarField.NOTE -> Res.string.field_note
        CarField.MILEAGE -> Res.string.field_mileage
        CarField.VIN -> Res.string.field_vin
        CarField.PLATE -> Res.string.field_plate
    }
)

@Composable
private fun CarFieldError.message(field: CarField, plateCountry: PlateCountry): String = when (this) {
    Required -> stringResource(Res.string.error_required)

    is TooLong -> stringResource(Res.string.error_too_long, maxLength)

    Invalid -> when (field) {
        CarField.YEAR -> stringResource(Res.string.error_invalid_year)
        CarField.MILEAGE -> stringResource(LocalFormatSettings.current.distanceUnit.invalidMileageErrorRes())
        CarField.VIN -> stringResource(Res.string.error_invalid_vin)
        CarField.PLATE -> stringResource(Res.string.error_invalid_plate, plateCountry.example)
        CarField.BRAND, CarField.MODEL, CarField.NOTE -> stringResource(Res.string.error_invalid)
    }
}

/** Regional indicator symbols: "RU" → 🇷🇺 */
private val PlateCountry.flag: String
    get() = buildString {
        name.forEach { appendCodePoint(0x1F1E6 + (it - 'A')) }
    }

private val PlateCountry.example: String
    get() = when (this) {
        PlateCountry.RU -> "А123ВС77"
    }

@Composable
private fun PlateCountry.displayName(): String = stringResource(
    when (this) {
        PlateCountry.RU -> Res.string.country_ru
    }
)

// endregion

// region Previews

@Preview(name = "Empty form", showBackground = true)
@Composable
private fun CarEditorEmptyPreview() {
    AppTheme {
        CarEditorContent(state = CarEditorState.Form(), onIntent = {})
    }
}

@Preview(name = "Errors", showBackground = true)
@Preview(name = "Errors · dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CarEditorErrorsPreview() {
    AppTheme {
        CarEditorContent(
            state = CarEditorState.Form(
                currentInput = CarFormInput(brand = "Toyota", year = "1850", mileage = "120000", plate = "Д12ВС"),
                touched = CarField.entries.toSet(),
                errors = mapOf(
                    CarField.MODEL to Required,
                    CarField.YEAR to Invalid,
                    CarField.PLATE to Invalid
                )
            ),
            onIntent = {}
        )
    }
}

@Preview(name = "Saving", showBackground = true)
@Composable
private fun CarEditorSavingPreview() {
    AppTheme {
        CarEditorContent(
            state = CarEditorState.Form(
                currentInput = CarFormInput(brand = "Toyota", model = "Camry", year = "2018", mileage = "120000"),
                isSaving = true
            ),
            onIntent = {}
        )
    }
}

@Preview(name = "Exit dialog", showBackground = true)
@Preview(name = "Exit dialog · dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CarEditorExitDialogPreview() {
    AppTheme {
        CarEditorContent(
            state = CarEditorState.Form(
                initialInput = CarFormInput(brand = "Toyota", model = "Camry", year = "2018", mileage = "120000"),
                currentInput = CarFormInput(brand = "Toyota", model = "Camry", year = "2018", mileage = "121500"),
                isExitDialogVisible = true
            ),
            onIntent = {}
        )
    }
}

@Preview(name = "Not found", showBackground = true)
@Composable
private fun CarEditorNotFoundPreview() {
    AppTheme {
        CarEditorContent(state = CarEditorState.NotFound, onIntent = {})
    }
}

// endregion
