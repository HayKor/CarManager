package ru.haykor.carmanager.feature.car.component

import androidx.compose.runtime.Immutable
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.model.Car
import ru.haykor.carmanager.core.domain.model.Currency
import ru.haykor.carmanager.core.domain.model.DistanceUnit
import ru.haykor.carmanager.core.domain.model.ReminderStatus
import ru.haykor.carmanager.core.domain.model.ServiceRecordDetails

@Immutable
data class CarState(
    val carSection: CarSection = CarSection.Loading,
    val recordsSection: RecordsSection = RecordsSection.Loading,
    val remindersSection: RemindersSection = RemindersSection.Loading,
    val mileageDialog: MileageDialog = MileageDialog.Hidden,
    val isShowDialog: Boolean = false,
    val isDeleting: Boolean = false,
    val snoozedUntil: Long? = null,
    val isSnoozing: Boolean = false,
    val currency: Currency = Currency.DEFAULT,
    val distanceUnit: DistanceUnit = DistanceUnit.DEFAULT
)

sealed interface CarSection {
    data object Loading : CarSection
    data object NotFound : CarSection
    data class Loaded(val car: Car) : CarSection
}

sealed interface RecordsSection {
    data object Loading : RecordsSection
    data class Loaded(val records: List<ServiceRecordDetails>) : RecordsSection
}

sealed interface RemindersSection {
    data object Loading : RemindersSection
    data class Loaded(val items: List<ReminderStatus>) : RemindersSection
}

sealed interface MileageDialog {
    data object Hidden : MileageDialog
    data class Editing(val value: String, val error: Boolean = false) : MileageDialog
    data object Saving : MileageDialog
}

sealed interface CarIntent {
    data object EditCarClicked : CarIntent
    data class RecordClicked(val recordId: ServiceRecordId) : CarIntent
    data object CreateRecordClicked : CarIntent
    data object BackClicked : CarIntent

    data object ReminderRulesClicked : CarIntent
    data object SnoozeClicked : CarIntent
    data object UpdateMileageClicked : CarIntent
    data class MileageChanged(val value: String) : CarIntent
    data object MileageSaveClicked : CarIntent
    data object MileageDialogDismissed : CarIntent

    data object DeleteClicked : CarIntent
    data object DeleteDismissed : CarIntent
    data object DeleteConfirmed : CarIntent
}

sealed interface CarEvent {
    data class DeleteFailed(val error: DataError) : CarEvent
    data class SnoozeFailed(val error: DataError) : CarEvent
}

sealed interface CarMutation {
    data object CarNotFound : CarMutation
    data class CarLoaded(val car: Car) : CarMutation
    data class RecordsLoaded(val records: List<ServiceRecordDetails>) : CarMutation
    data class RemindersLoaded(val items: List<ReminderStatus>) : CarMutation
    data class SnoozedUntilChanged(val until: Long?) : CarMutation
    data class SnoozeSucceeded(val until: Long?) : CarMutation
    data class SetIsSnoozing(val value: Boolean) : CarMutation

    data object ShowMileageDialog : CarMutation
    data class MileageChanged(val value: String) : CarMutation
    data object MileageError : CarMutation
    data object MileageSaving : CarMutation
    data object HideMileageDialog : CarMutation

    data class SetShowDialog(val value: Boolean) : CarMutation
    data class SetIsDeleting(val value: Boolean) : CarMutation
    data class CurrencyChanged(val currency: Currency) : CarMutation
    data class DistanceUnitChanged(val unit: DistanceUnit) : CarMutation
}

object CarReducer {
    fun reduce(state: CarState, mutation: CarMutation): CarState = when (mutation) {
        is CarMutation.CarLoaded -> state.copy(carSection = CarSection.Loaded(mutation.car))

        is CarMutation.RecordsLoaded -> state.copy(recordsSection = RecordsSection.Loaded(mutation.records))

        is CarMutation.RemindersLoaded -> state.copy(remindersSection = RemindersSection.Loaded(mutation.items))

        is CarMutation.SnoozedUntilChanged -> state.copy(snoozedUntil = mutation.until)

        is CarMutation.SnoozeSucceeded -> state.copy(snoozedUntil = mutation.until, isSnoozing = false)

        is CarMutation.SetIsSnoozing -> state.copy(isSnoozing = mutation.value)

        CarMutation.CarNotFound -> {
            if (state.isDeleting) state else state.copy(carSection = CarSection.NotFound)
        }

        CarMutation.ShowMileageDialog -> {
            val mileage = (state.carSection as? CarSection.Loaded)?.car?.mileage
            if (mileage == null || state.mileageDialog == MileageDialog.Saving) {
                state
            } else {
                state.copy(mileageDialog = MileageDialog.Editing(value = mileage.toString()))
            }
        }

        is CarMutation.MileageChanged -> {
            state.copy(mileageDialog = MileageDialog.Editing(value = mutation.value))
        }

        CarMutation.MileageError -> {
            when (val dialog = state.mileageDialog) {
                is MileageDialog.Editing -> state.copy(mileageDialog = dialog.copy(error = true))
                else -> state
            }
        }

        CarMutation.MileageSaving -> state.copy(mileageDialog = MileageDialog.Saving)

        CarMutation.HideMileageDialog -> state.copy(mileageDialog = MileageDialog.Hidden)

        is CarMutation.SetIsDeleting -> {
            state.copy(isDeleting = mutation.value)
        }

        is CarMutation.SetShowDialog -> {
            state.copy(isShowDialog = mutation.value)
        }

        is CarMutation.CurrencyChanged -> state.copy(currency = mutation.currency)

        is CarMutation.DistanceUnitChanged -> state.copy(distanceUnit = mutation.unit)
    }
}
