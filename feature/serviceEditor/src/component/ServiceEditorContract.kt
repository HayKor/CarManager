package ru.haykor.carmanager.feature.serviceEditor.component

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import ru.haykor.carmanager.core.domain.AttachmentId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.model.*
import ru.haykor.carmanager.core.domain.reminder.ReminderCalculator
import ru.haykor.carmanager.feature.serviceEditor.component.ServiceEditorState.Form
import kotlin.time.Instant

data class MileageConflict(val carMileage: Long, val recordMileage: Long)

/**
 * [kmText] and [date] are display values: the saved override if the user edited it, the computed
 * prefill otherwise. The prefill is never written into the input while the dimension is untouched.
 */
data class NextDueState(
    val rule: ReminderRule?,
    val kmText: String = "",
    val date: Long? = null,
    val kmTouched: Boolean = false,
    val dateTouched: Boolean = false,
    val expanded: Boolean = false
)

sealed interface ServiceEditorState {
    data object Loading : ServiceEditorState
    data object NotFound : ServiceEditorState
    data class Form(
        val input: ServiceRecordFormInput,
        val car: Car,
        val categories: List<ServiceCategory>,
        val initialInput: ServiceRecordFormInput = input,
        val touched: Set<RecordField> = emptySet(),
        val errors: Map<RecordField, RecordFieldError> = emptyMap(),
        val isSaving: Boolean = false,
        val isDeleting: Boolean = false,
        val isImporting: Boolean = false,
        val mileageConflict: MileageConflict? = null,
        val isExitDialogVisible: Boolean = false,
        val rules: List<ReminderRule> = emptyList(),
        val nextDue: NextDueState = NextDueState(rule = null),
        val maxAttachments: Int? = null,
        val allowedAttachmentKinds: Set<AttachmentKind> = setOf(AttachmentKind.IMAGE, AttachmentKind.PDF)
    ) : ServiceEditorState {

        val isDirty: Boolean
            get() = initialInput != input

        val isBusy: Boolean
            get() = isSaving || isDeleting || isImporting

        val canAddAttachment: Boolean
            get() = maxAttachments == null || input.attachments.size < maxAttachments
    }
}

sealed interface ServiceEditorIntent {
    data class FieldChanged(val field: RecordField, val value: String) : ServiceEditorIntent
    data class FieldBlurred(val field: RecordField) : ServiceEditorIntent

    data class CategoryPicked(val categoryId: ServiceCategoryId) : ServiceEditorIntent
    data class DatePicked(val date: Long) : ServiceEditorIntent
    data class NextDueDatePicked(val date: Long) : ServiceEditorIntent
    data class NextDueExpanded(val expanded: Boolean) : ServiceEditorIntent
    data object ResetNextDueClicked : ServiceEditorIntent

    data class AttachmentClicked(val attachment: Attachment) : ServiceEditorIntent

    /**
     * @param sourcePath `null` means file picker dismissed
     */
    data class AttachmentPicked(val sourcePath: String?, val kind: AttachmentKind) : ServiceEditorIntent
    data class AttachmentRemoved(val id: AttachmentId) : ServiceEditorIntent

    data object SaveClicked : ServiceEditorIntent
    data object DeleteClicked : ServiceEditorIntent
    data object UpdateCarMileageClicked : ServiceEditorIntent
    data object KeepCarMileageClicked : ServiceEditorIntent
    data object DismissSaveClicked : ServiceEditorIntent

    data object DialogConfirmClicked : ServiceEditorIntent
    data object DialogIgnoreClicked : ServiceEditorIntent
    data object DialogDismissed : ServiceEditorIntent

    data object BackClicked : ServiceEditorIntent
}

sealed interface ServiceEditorEvent {
    data class StorageError(val error: DataError) : ServiceEditorEvent
    data class DeleteFailed(val error: DataError) : ServiceEditorEvent
    data class AttachmentImportFailed(val error: DataError) : ServiceEditorEvent
    data object PdfOpenFailed : ServiceEditorEvent
}

sealed interface ServiceEditorMutation {
    data class InitialFormLoaded(
        val input: ServiceRecordFormInput,
        val car: Car,
        val categories: List<ServiceCategory>,
        val rules: List<ReminderRule> = emptyList(),
        val maxAttachments: Int? = null,
        val allowedAttachmentKinds: Set<AttachmentKind> = setOf(AttachmentKind.IMAGE, AttachmentKind.PDF)
    ) : ServiceEditorMutation

    data class FieldChanged(val field: RecordField, val value: String) : ServiceEditorMutation
    data class FieldBlurred(val field: RecordField) : ServiceEditorMutation
    data object AllFieldsTouched : ServiceEditorMutation
    data class ErrorsUpdated(val errors: Map<RecordField, RecordFieldError>) : ServiceEditorMutation

    data class CategoryPicked(val categoryId: ServiceCategoryId) : ServiceEditorMutation
    data class DatePicked(val date: Long) : ServiceEditorMutation
    data class NextDueDatePicked(val date: Long) : ServiceEditorMutation
    data class SetNextDueExpanded(val expanded: Boolean) : ServiceEditorMutation
    data object NextDueReset : ServiceEditorMutation
    data class AttachmentAdded(val attachment: Attachment) : ServiceEditorMutation
    data class AttachmentRemoved(val id: AttachmentId) : ServiceEditorMutation

    data class SetIsSaving(val value: Boolean) : ServiceEditorMutation
    data class SetIsDeleting(val value: Boolean) : ServiceEditorMutation
    data class SetIsImporting(val value: Boolean) : ServiceEditorMutation
    data object SetNotFound : ServiceEditorMutation

    data class MileageConflictDetected(val conflict: MileageConflict) : ServiceEditorMutation
    data object MileageConflictResolved : ServiceEditorMutation

    data class SetExitDialogVisible(val value: Boolean) : ServiceEditorMutation
}

object ServiceEditorReducer {
    fun reduce(state: ServiceEditorState, mutation: ServiceEditorMutation): ServiceEditorState = when (mutation) {
        is ServiceEditorMutation.InitialFormLoaded -> {
            Form(
                input = mutation.input,
                initialInput = mutation.input,
                car = mutation.car,
                categories = mutation.categories,
                rules = mutation.rules,
                nextDue = mutation.input.resolveNextDue(mutation.rules),
                maxAttachments = mutation.maxAttachments,
                allowedAttachmentKinds = mutation.allowedAttachmentKinds
            )
        }

        is ServiceEditorMutation.FieldChanged -> {
            (state as? Form)?.let {
                val input = it.input.change(mutation.field, mutation.value)
                val nextDue = when (mutation.field) {
                    RecordField.NEXT_DUE_KM -> it.nextDue.copy(kmTouched = true)
                    RecordField.NEXT_DUE_DATE -> it.nextDue.copy(dateTouched = true)
                    else -> it.nextDue
                }
                it.copy(input = input, nextDue = nextDue.withDisplayOf(input))
            } ?: state
        }

        ServiceEditorMutation.AllFieldsTouched -> {
            (state as? Form)?.copy(touched = RecordField.entries.toSet()) ?: state
        }

        is ServiceEditorMutation.FieldBlurred -> {
            (state as? Form)?.let { it.copy(touched = it.touched + mutation.field) } ?: state
        }

        is ServiceEditorMutation.ErrorsUpdated -> {
            (state as? Form)?.copy(errors = mutation.errors) ?: state
        }

        is ServiceEditorMutation.CategoryPicked -> {
            (state as? Form)?.let {
                val input = it.input.copy(
                    categoryId = mutation.categoryId,
                    nextDueKm = "",
                    nextDueDate = null
                )
                it.copy(input = input, nextDue = input.resolveNextDue(it.rules))
            } ?: state
        }

        is ServiceEditorMutation.DatePicked -> {
            (state as? Form)?.let {
                val input = it.input.copy(date = mutation.date)
                it.copy(input = input, nextDue = it.nextDue.withDisplayOf(input))
            } ?: state
        }

        is ServiceEditorMutation.NextDueDatePicked -> {
            (state as? Form)?.let {
                val input = it.input.copy(nextDueDate = mutation.date)
                it.copy(
                    input = input,
                    nextDue = it.nextDue.copy(dateTouched = true).withDisplayOf(input)
                )
            } ?: state
        }

        is ServiceEditorMutation.SetNextDueExpanded -> {
            (state as? Form)?.let {
                it.copy(nextDue = it.nextDue.copy(expanded = mutation.expanded))
            } ?: state
        }

        ServiceEditorMutation.NextDueReset -> {
            (state as? Form)?.let {
                val input = it.input.copy(nextDueKm = "", nextDueDate = null)
                it.copy(
                    input = input,
                    nextDue = it.nextDue.copy(kmTouched = false, dateTouched = false).withDisplayOf(input)
                )
            } ?: state
        }

        is ServiceEditorMutation.AttachmentAdded -> {
            (state as? Form)?.let { form ->
                val updated = (form.input.attachments + mutation.attachment)
                    .mapIndexed { index, attachment -> attachment.copy(sortOrder = index) }
                form.copy(input = form.input.copy(attachments = updated))
            } ?: state
        }

        is ServiceEditorMutation.AttachmentRemoved -> {
            (state as? Form)?.let { form ->
                val updated = form.input.attachments
                    .filterNot { it.id == mutation.id }
                    .mapIndexed { index, attachment -> attachment.copy(sortOrder = index) }
                form.copy(input = form.input.copy(attachments = updated))
            } ?: state
        }

        is ServiceEditorMutation.SetIsSaving -> {
            (state as? Form)?.copy(isSaving = mutation.value) ?: state
        }

        is ServiceEditorMutation.SetIsDeleting -> {
            (state as? Form)?.copy(isDeleting = mutation.value) ?: state
        }

        is ServiceEditorMutation.SetIsImporting -> {
            (state as? Form)?.copy(isImporting = mutation.value) ?: state
        }

        is ServiceEditorMutation.SetExitDialogVisible -> {
            (state as? Form)?.copy(isExitDialogVisible = mutation.value) ?: state
        }

        ServiceEditorMutation.SetNotFound -> ServiceEditorState.NotFound

        is ServiceEditorMutation.MileageConflictDetected ->
            (state as? Form)?.copy(mileageConflict = mutation.conflict) ?: state

        ServiceEditorMutation.MileageConflictResolved ->
            (state as? Form)?.copy(mileageConflict = null) ?: state
    }
}

private fun ServiceRecordFormInput.change(field: RecordField, value: String) = when (field) {
    RecordField.AT_MILEAGE -> copy(atMileage = value)
    RecordField.NOTE -> copy(note = value)
    RecordField.PRICE -> copy(price = value)
    RecordField.NEXT_DUE_KM -> copy(nextDueKm = value)
    RecordField.NEXT_DUE_DATE -> copy(nextDueDate = value.toLongOrNull())
}

private fun ServiceRecordFormInput.resolveNextDue(rules: List<ReminderRule>): NextDueState =
    NextDueState(rule = ReminderCalculator.resolveRule(categoryId, carId, rules)?.takeIf { it.isActive })
        .withDisplayOf(this)

/** resolveRule returns disabled rules too; only an enabled rule with an interval is usable. */
private val ReminderRule.isActive: Boolean
    get() = enabled && (intervalKm != null || intervalMonths != null)

/**
 * Recomputes the display values for untouched dimensions from the active rule. A dimension the
 * user has touched, or a saved override already in the input, is shown as-is.
 */
private fun NextDueState.withDisplayOf(input: ServiceRecordFormInput): NextDueState {
    val prefillKm = rule?.intervalKm?.let { interval ->
        input.atMileage.toLongOrNull()?.let { (it + interval).toString() }
    }
    val prefillDate = rule?.intervalMonths?.let { input.date.plusMonthsAtStartOfDay(it) }

    return copy(
        kmText = when {
            kmTouched -> input.nextDueKm
            input.nextDueKm.isNotBlank() -> input.nextDueKm
            else -> prefillKm.orEmpty()
        },
        date = when {
            dateTouched -> input.nextDueDate
            input.nextDueDate != null -> input.nextDueDate
            else -> prefillDate
        }
    )
}

private fun Long.plusMonthsAtStartOfDay(months: Int): Long {
    val zone = TimeZone.currentSystemDefault()
    return Instant.fromEpochMilliseconds(this).toLocalDateTime(zone).date
        .plus(months, DateTimeUnit.MONTH)
        .atStartOfDayIn(zone)
        .toEpochMilliseconds()
}
