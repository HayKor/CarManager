package ru.haykor.carmanager.feature.carEditor.component

import androidx.compose.runtime.Stable
import ru.haykor.carmanager.core.domain.PlateCountry
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.model.CarField
import ru.haykor.carmanager.core.domain.model.CarFieldError
import ru.haykor.carmanager.core.domain.model.CarFormInput
import ru.haykor.carmanager.core.domain.model.DistanceUnit

@Stable
sealed interface CarEditorState {
    data object Loading : CarEditorState
    data object NotFound : CarEditorState
    data class Form(
        val currentInput: CarFormInput = CarFormInput(),
        val initialInput: CarFormInput = CarFormInput(),
        val touched: Set<CarField> = emptySet(),
        val errors: Map<CarField, CarFieldError> = emptyMap(),
        val isSaving: Boolean = false,
        val isNew: Boolean = false,
        val isExitDialogVisible: Boolean = false,
        val distanceUnit: DistanceUnit = DistanceUnit.DEFAULT
    ) : CarEditorState {

        val isDirty: Boolean
            get() = initialInput != currentInput
    }
}

sealed interface CarEditorIntent {
    data class FieldChanged(val field: CarField, val value: String) : CarEditorIntent
    data class FieldBlurred(val field: CarField) : CarEditorIntent

    data class PlateCountryChanged(val plateCountry: PlateCountry) : CarEditorIntent

    data object SaveClicked : CarEditorIntent
    data object BackClicked : CarEditorIntent
    data object DialogConfirmClicked : CarEditorIntent
    data object DialogIgnoreClicked : CarEditorIntent
    data object DialogDismissed : CarEditorIntent
}

sealed interface CarEditorEvent {
    data class SaveFailed(val error: DataError) : CarEditorEvent
}

sealed interface CarEditorMutation {
    data class FormInputLoaded(val input: CarFormInput, val distanceUnit: DistanceUnit = DistanceUnit.DEFAULT) :
        CarEditorMutation
    data class FormInputNew(val distanceUnit: DistanceUnit = DistanceUnit.DEFAULT) : CarEditorMutation
    data class DistanceUnitChanged(val unit: DistanceUnit) : CarEditorMutation

    data class FieldChanged(val field: CarField, val value: String) : CarEditorMutation
    data class FieldBlurred(val field: CarField) : CarEditorMutation
    data object AllFieldsTouched : CarEditorMutation

    data class PlateCountryChanged(val plateCountry: PlateCountry) : CarEditorMutation

    data class ErrorsUpdated(val errors: Map<CarField, CarFieldError>) : CarEditorMutation

    data class SetSaving(val value: Boolean) : CarEditorMutation
    data class SetExitDialogVisible(val value: Boolean) : CarEditorMutation

    data object SetLoading : CarEditorMutation
    data object SetNotFound : CarEditorMutation
}

object CarEditorReducer {
    fun reduce(state: CarEditorState, mutation: CarEditorMutation): CarEditorState = when (mutation) {
        is CarEditorMutation.FieldChanged -> {
            (state as? CarEditorState.Form)?.let {
                it.copy(currentInput = it.currentInput.change(mutation.field, mutation.value))
            }
                ?: state
        }

        is CarEditorMutation.FieldBlurred -> {
            (state as? CarEditorState.Form)?.let { it.copy(touched = it.touched + mutation.field) } ?: state
        }

        CarEditorMutation.AllFieldsTouched -> {
            (state as? CarEditorState.Form)?.copy(touched = CarField.entries.toSet()) ?: state
        }

        is CarEditorMutation.PlateCountryChanged -> {
            (state as? CarEditorState.Form)?.let {
                it.copy(currentInput = it.currentInput.copy(plateCountry = mutation.plateCountry))
            }
                ?: state
        }

        is CarEditorMutation.SetSaving -> {
            (state as? CarEditorState.Form)?.copy(isSaving = mutation.value) ?: state
        }

        is CarEditorMutation.SetExitDialogVisible -> {
            (state as? CarEditorState.Form)?.copy(isExitDialogVisible = mutation.value) ?: state
        }

        CarEditorMutation.SetLoading -> CarEditorState.Loading

        CarEditorMutation.SetNotFound -> CarEditorState.NotFound

        is CarEditorMutation.FormInputLoaded -> {
            CarEditorState.Form(
                currentInput = mutation.input,
                initialInput = mutation.input,
                distanceUnit = mutation.distanceUnit
            )
        }

        is CarEditorMutation.FormInputNew -> {
            CarEditorState.Form(isNew = true, distanceUnit = mutation.distanceUnit)
        }

        is CarEditorMutation.DistanceUnitChanged -> {
            (state as? CarEditorState.Form)?.copy(distanceUnit = mutation.unit) ?: state
        }

        is CarEditorMutation.ErrorsUpdated -> {
            (state as? CarEditorState.Form)?.copy(errors = mutation.errors) ?: state
        }
    }
}

private fun CarFormInput.change(field: CarField, value: String): CarFormInput = when (field) {
    CarField.BRAND -> copy(brand = value)
    CarField.MODEL -> copy(model = value)
    CarField.YEAR -> copy(year = value)
    CarField.NOTE -> copy(note = value)
    CarField.MILEAGE -> copy(mileage = value)
    CarField.VIN -> copy(vin = value)
    CarField.PLATE -> copy(plate = value)
}
