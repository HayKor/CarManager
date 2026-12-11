package ru.haykor.carmanager.feature.car.component

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.childContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.update
import com.arkivanov.essenty.lifecycle.doOnResume
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceBundleId
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.model.ReminderLevel
import ru.haykor.carmanager.core.domain.model.ServiceTimelineItem
import ru.haykor.carmanager.core.domain.repository.CarReminderSnoozer
import ru.haykor.carmanager.core.domain.repository.CarRepository
import ru.haykor.carmanager.core.domain.repository.ReminderRepository
import ru.haykor.carmanager.core.domain.repository.ReminderScheduler
import ru.haykor.carmanager.core.domain.usecase.DeleteCarUseCase
import ru.haykor.carmanager.core.domain.usecase.ObserveCarRemindersUseCase
import ru.haykor.carmanager.core.domain.usecase.ObserveCarTimelineUseCase
import ru.haykor.carmanager.core.domain.usecase.UpdateCarMileageUseCase
import ru.haykor.carmanager.core.presentation.component.createComponentScope
import ru.haykor.carmanager.core.result.DataResult
import ru.haykor.carmanager.feature.car.component.selection.RecordSelectionComponent
import ru.haykor.carmanager.feature.car.component.selection.RecordSelectionIntent
import ru.haykor.carmanager.feature.car.component.selection.TimelineSelectionKey
import kotlin.time.Clock

private const val MAX_MILEAGE = 9_999_999L

class DefaultCarComponent(
    componentContext: ComponentContext,
    override val id: CarId,
    private val carRepository: CarRepository,
    private val observeCarTimeline: ObserveCarTimelineUseCase,
    private val deleteCar: DeleteCarUseCase,
    private val observeCarReminders: ObserveCarRemindersUseCase,
    private val updateMileage: UpdateCarMileageUseCase,
    private val scheduler: ReminderScheduler,
    private val reminderRepository: ReminderRepository,
    private val reminderSnoozer: CarReminderSnoozer,
    private val clock: Clock,
    recordSelectionFactory: RecordSelectionComponent.Factory,
    private val onBack: () -> Unit,
    private val onOpenEdit: () -> Unit,
    onOpenRecord: (ServiceRecordId) -> Unit,
    onOpenBundle: (ServiceBundleId) -> Unit,
    private val onOpenCreateRecord: () -> Unit,
    private val onOpenCreateBundle: () -> Unit,
    private val onOpenReminderRules: () -> Unit
) : CarComponent,
    ComponentContext by componentContext {

    private val scope = createComponentScope()

    private val availableSelectionKeys = MutableStateFlow<Set<TimelineSelectionKey>?>(null)

    override val recordSelection: RecordSelectionComponent = recordSelectionFactory.create(
        ctx = childContext(key = "recordSelection"),
        availableKeys = availableSelectionKeys.filterNotNull(),
        onOpenRecord = onOpenRecord,
        onOpenBundle = onOpenBundle
    )

    override val state: Value<CarState>
        field = MutableValue<CarState>(CarState())

    private val _events = Channel<CarEvent>(Channel.BUFFERED)
    override val events = _events.receiveAsFlow()

    override fun accept(intent: CarIntent) {
        if (recordSelection.state.value.isDeleting) return

        when (intent) {
            CarIntent.BackClicked -> onBack()
            CarIntent.EditCarClicked -> onOpenEdit()
            CarIntent.CreateRecordClicked -> onOpenCreateRecord()
            CarIntent.CreateBundleClicked -> onOpenCreateBundle()
            CarIntent.ReminderRulesClicked -> onOpenReminderRules()
            CarIntent.SnoozeClicked -> snooze()
            CarIntent.UpdateMileageClicked -> reduce(CarMutation.ShowMileageDialog)
            is CarIntent.MileageChanged -> reduce(CarMutation.MileageChanged(intent.value))
            CarIntent.MileageSaveClicked -> saveMileage()
            CarIntent.MileageDialogDismissed -> reduce(CarMutation.HideMileageDialog)
            CarIntent.DeleteClicked -> reduce(CarMutation.SetShowDialog(true))
            CarIntent.DeleteDismissed -> reduce(CarMutation.SetShowDialog(false))
            CarIntent.DeleteConfirmed -> delete()
        }
    }

    private var snoozeObservation: Job? = null
    private var snoozeExpiry: Job? = null

    init {
        loadCarWithRecords()
        observeSnooze()
        lifecycle.doOnResume {
            state.value.snoozedUntil?.let { updateSnoozedUntil(it) }
        }
    }

    private fun loadCarWithRecords() {
        scope.launch {
            merge(
                carRepository.observeCar(id).map { car ->
                    if (car == null) CarMutation.CarNotFound else CarMutation.CarLoaded(car)
                },
                observeCarTimeline(id).map(CarMutation::RecordsLoaded),
                observeCarReminders(id).map(CarMutation::RemindersLoaded)
            ).collect { mutation ->
                reduce(mutation)
                when (mutation) {
                    is CarMutation.RecordsLoaded -> {
                        availableSelectionKeys.value = mutation.items.mapTo(hashSetOf()) { item ->
                            when (item) {
                                is ServiceTimelineItem.SingleRecord -> TimelineSelectionKey.Record(
                                    item.details.record.id
                                )

                                is ServiceTimelineItem.Bundle -> TimelineSelectionKey.Bundle(
                                    item.details.bundle.id
                                )
                            }
                        }
                    }

                    CarMutation.CarNotFound -> {
                        availableSelectionKeys.value = emptySet()
                    }

                    else -> Unit
                }
            }
        }
    }

    private fun observeSnooze() {
        snoozeObservation = scope.launch {
            reminderRepository.observeSnoozedUntil(id).collect { updateSnoozedUntil(it) }
        }
    }

    private fun updateSnoozedUntil(until: Long?, saveCompleted: Boolean = false) {
        snoozeExpiry?.cancel()
        val remaining = until?.minus(clock.now().toEpochMilliseconds()) ?: 0L
        val activeUntil = until?.takeIf { remaining > 0 }
        val mutation = if (saveCompleted) {
            CarMutation.SnoozeSucceeded(activeUntil)
        } else {
            CarMutation.SnoozedUntilChanged(activeUntil)
        }
        reduce(mutation)

        snoozeExpiry = activeUntil?.let { deadline ->
            scope.launch {
                var waitMillis = remaining
                do {
                    delay(waitMillis)
                    waitMillis = deadline - clock.now().toEpochMilliseconds()
                } while (waitMillis > 0)
                reduce(CarMutation.SnoozedUntilChanged(null))
            }
        }
    }

    private fun snooze() {
        val current = state.value
        if (current.isSnoozing || current.snoozedUntil != null) return
        val reminders = current.remindersSection as? RemindersSection.Loaded ?: return
        if (reminders.items.none { it.level == ReminderLevel.SOON || it.level == ReminderLevel.OVERDUE }) return

        reduce(CarMutation.SetIsSnoozing(true))
        scope.launch {
            when (val result = reminderSnoozer.snooze(id)) {
                is DataResult.Success -> {
                    snoozeObservation?.cancel()
                    updateSnoozedUntil(result.data, saveCompleted = true)
                    observeSnooze()
                }

                is DataResult.Failure -> {
                    reduce(CarMutation.SetIsSnoozing(false))
                    _events.send(CarEvent.SnoozeFailed(result.error))
                }
            }
        }
    }

    private fun saveMileage() {
        val dialog = state.value.mileageDialog as? MileageDialog.Editing ?: return
        val value = dialog.value.trim().toLongOrNull()
        if (value == null || value !in 0..MAX_MILEAGE) {
            reduce(CarMutation.MileageError)
            return
        }

        reduce(CarMutation.MileageSaving)
        scope.launch {
            when (updateMileage(id, value)) {
                is DataResult.Success -> {
                    scheduler.requestImmediateCheck()
                    reduce(CarMutation.HideMileageDialog)
                }

                is DataResult.Failure -> {
                    reduce(CarMutation.MileageChanged(dialog.value))
                    reduce(CarMutation.MileageError)
                }
            }
        }
    }

    private fun delete() {
        if (state.value.isDeleting) return

        recordSelection.accept(RecordSelectionIntent.ClearSelectionClicked)
        reduce(CarMutation.SetIsDeleting(true))
        reduce(CarMutation.SetShowDialog(false))
        scope.launch {
            when (val result = deleteCar(id)) {
                is DataResult.Success -> onDelete()

                is DataResult.Failure -> {
                    reduce(CarMutation.SetIsDeleting(false))
                    _events.send(CarEvent.DeleteFailed(result.error))
                }
            }
        }
    }

    private fun onDelete() {
        onBack()
    }

    private fun reduce(mutation: CarMutation) {
        state.update { CarReducer.reduce(it, mutation) }
    }
}

@ContributesBinding(AppScope::class)
@Inject
class DefaultCarComponentFactory(
    private val carRepository: CarRepository,
    private val observeCarTimeline: ObserveCarTimelineUseCase,
    private val deleteCar: DeleteCarUseCase,
    private val observeCarReminders: ObserveCarRemindersUseCase,
    private val updateMileage: UpdateCarMileageUseCase,
    private val scheduler: ReminderScheduler,
    private val reminderRepository: ReminderRepository,
    private val reminderSnoozer: CarReminderSnoozer,
    private val clock: Clock,
    private val recordSelectionFactory: RecordSelectionComponent.Factory
) : CarComponent.Factory {

    override fun create(
        ctx: ComponentContext,
        carId: CarId,
        onBack: () -> Unit,
        onOpenEdit: () -> Unit,
        onOpenRecord: (ServiceRecordId) -> Unit,
        onOpenBundle: (ServiceBundleId) -> Unit,
        onOpenCreateRecord: () -> Unit,
        onOpenCreateBundle: () -> Unit,
        onOpenReminderRules: () -> Unit
    ): CarComponent = DefaultCarComponent(
        componentContext = ctx,
        id = carId,
        carRepository = carRepository,
        observeCarTimeline = observeCarTimeline,
        deleteCar = deleteCar,
        observeCarReminders = observeCarReminders,
        updateMileage = updateMileage,
        scheduler = scheduler,
        reminderRepository = reminderRepository,
        reminderSnoozer = reminderSnoozer,
        clock = clock,
        recordSelectionFactory = recordSelectionFactory,
        onBack = onBack,
        onOpenEdit = onOpenEdit,
        onOpenRecord = onOpenRecord,
        onOpenBundle = onOpenBundle,
        onOpenCreateRecord = onOpenCreateRecord,
        onOpenCreateBundle = onOpenCreateBundle,
        onOpenReminderRules = onOpenReminderRules
    )
}
