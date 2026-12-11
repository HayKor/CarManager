package ru.haykor.carmanager.feature.bundleEditor.component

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
import ru.haykor.carmanager.feature.bundleEditor.component.BundleEditorState.Form
import kotlin.time.Instant

data class BundleMileageConflict(val carMileage: Long, val recordMileage: Long)

data class BundleItemNextDueState(
    val rule: ReminderRule?,
    val kmText: String = "",
    val date: Long? = null,
    val kmTouched: Boolean = false,
    val dateTouched: Boolean = false,
    val expanded: Boolean = false
)

sealed interface BundleEditorState {
    data object Loading : BundleEditorState
    data object NotFound : BundleEditorState

    data class Form(
        val input: ServiceBundleFormInput,
        val car: Car,
        val categories: List<ServiceCategory>,
        val initialInput: ServiceBundleFormInput = input,
        val touched: Set<BundleField> = emptySet(),
        val itemTouched: Map<String, Set<BundleItemField>> = emptyMap(),
        val errors: Map<BundleField, BundleFieldError> = emptyMap(),
        val itemErrors: Map<String, Map<BundleItemField, BundleFieldError>> = emptyMap(),
        val isSaving: Boolean = false,
        val isDeleting: Boolean = false,
        val isImporting: Boolean = false,
        val mileageConflict: BundleMileageConflict? = null,
        val isExitDialogVisible: Boolean = false,
        val rules: List<ReminderRule> = emptyList(),
        val itemNextDue: Map<String, BundleItemNextDueState> = emptyMap(),
        val maxAttachments: Int? = null,
        val allowedAttachmentKinds: Set<AttachmentKind> = setOf(AttachmentKind.IMAGE, AttachmentKind.PDF)
    ) : BundleEditorState {

        val isDirty: Boolean
            get() = initialInput != input

        val isBusy: Boolean
            get() = isSaving || isDeleting || isImporting

        val canAddAttachment: Boolean
            get() = maxAttachments == null || input.attachments.size < maxAttachments

        val calculatedItemizedTotal: Long?
            get() = input.items
                .mapNotNull { it.price.trim().toLongOrNull() }
                .takeIf { it.isNotEmpty() }
                ?.sum()
    }
}

sealed interface BundleEditorIntent {
    data class FieldChanged(val field: BundleField, val value: String) : BundleEditorIntent
    data class FieldBlurred(val field: BundleField) : BundleEditorIntent
    data class DatePicked(val date: Long) : BundleEditorIntent
    data class PricingModeChanged(val useLumpSum: Boolean) : BundleEditorIntent

    data object AddItemClicked : BundleEditorIntent
    data class RemoveItemClicked(val key: String) : BundleEditorIntent
    data class ItemCategoryPicked(val key: String, val categoryId: ServiceCategoryId) : BundleEditorIntent
    data class ItemFieldChanged(val key: String, val field: BundleItemField, val value: String) : BundleEditorIntent
    data class ItemFieldBlurred(val key: String, val field: BundleItemField) : BundleEditorIntent
    data class ItemNextDueDatePicked(val key: String, val date: Long) : BundleEditorIntent
    data class ItemNextDueExpanded(val key: String, val expanded: Boolean) : BundleEditorIntent
    data class ItemResetNextDueClicked(val key: String) : BundleEditorIntent

    data class AttachmentClicked(val attachment: Attachment) : BundleEditorIntent
    data class AttachmentPicked(val sourcePath: String?, val kind: AttachmentKind) : BundleEditorIntent
    data class AttachmentRemoved(val id: AttachmentId) : BundleEditorIntent

    data object SaveClicked : BundleEditorIntent
    data object DeleteClicked : BundleEditorIntent
    data object UpdateCarMileageClicked : BundleEditorIntent
    data object KeepCarMileageClicked : BundleEditorIntent
    data object DismissSaveClicked : BundleEditorIntent

    data object DialogConfirmClicked : BundleEditorIntent
    data object DialogIgnoreClicked : BundleEditorIntent
    data object DialogDismissed : BundleEditorIntent
    data object BackClicked : BundleEditorIntent
}

sealed interface BundleEditorEvent {
    data class StorageError(val error: DataError) : BundleEditorEvent
    data class DeleteFailed(val error: DataError) : BundleEditorEvent
    data class AttachmentImportFailed(val error: DataError) : BundleEditorEvent
    data object PdfOpenFailed : BundleEditorEvent
}

sealed interface BundleEditorMutation {
    data class InitialFormLoaded(
        val input: ServiceBundleFormInput,
        val car: Car,
        val categories: List<ServiceCategory>,
        val rules: List<ReminderRule> = emptyList(),
        val maxAttachments: Int? = null,
        val allowedAttachmentKinds: Set<AttachmentKind> = setOf(AttachmentKind.IMAGE, AttachmentKind.PDF)
    ) : BundleEditorMutation

    data class FieldChanged(val field: BundleField, val value: String) : BundleEditorMutation
    data class FieldBlurred(val field: BundleField) : BundleEditorMutation
    data class DatePicked(val date: Long) : BundleEditorMutation
    data class PricingModeChanged(val useLumpSum: Boolean) : BundleEditorMutation
    data object AllFieldsTouched : BundleEditorMutation
    data class ErrorsUpdated(
        val errors: Map<BundleField, BundleFieldError>,
        val itemErrors: Map<String, Map<BundleItemField, BundleFieldError>> = emptyMap()
    ) : BundleEditorMutation

    data class ItemAdded(val key: String) : BundleEditorMutation
    data class ItemRemoved(val key: String) : BundleEditorMutation
    data class ItemCategoryPicked(val key: String, val categoryId: ServiceCategoryId) : BundleEditorMutation
    data class ItemFieldChanged(val key: String, val field: BundleItemField, val value: String) : BundleEditorMutation
    data class ItemFieldBlurred(val key: String, val field: BundleItemField) : BundleEditorMutation
    data class ItemNextDueDatePicked(val key: String, val date: Long) : BundleEditorMutation
    data class SetItemNextDueExpanded(val key: String, val expanded: Boolean) : BundleEditorMutation
    data class ItemNextDueReset(val key: String) : BundleEditorMutation

    data class AttachmentAdded(val attachment: Attachment) : BundleEditorMutation
    data class AttachmentRemoved(val id: AttachmentId) : BundleEditorMutation

    data class SetIsSaving(val value: Boolean) : BundleEditorMutation
    data class SetIsDeleting(val value: Boolean) : BundleEditorMutation
    data class SetIsImporting(val value: Boolean) : BundleEditorMutation
    data object SetNotFound : BundleEditorMutation

    data class MileageConflictDetected(val conflict: BundleMileageConflict) : BundleEditorMutation
    data object MileageConflictResolved : BundleEditorMutation
    data class SetExitDialogVisible(val value: Boolean) : BundleEditorMutation
}

object BundleEditorReducer {
    fun reduce(state: BundleEditorState, mutation: BundleEditorMutation): BundleEditorState = when (mutation) {
        is BundleEditorMutation.InitialFormLoaded -> {
            val nextDueMap = mutation.input.items.associate { item ->
                item.key to item.resolveNextDue(
                    carId = mutation.car.id,
                    atMileage = mutation.input.atMileage,
                    date = mutation.input.date,
                    rules = mutation.rules
                )
            }
            Form(
                input = mutation.input,
                initialInput = mutation.input,
                car = mutation.car,
                categories = mutation.categories,
                rules = mutation.rules,
                itemNextDue = nextDueMap,
                maxAttachments = mutation.maxAttachments,
                allowedAttachmentKinds = mutation.allowedAttachmentKinds
            )
        }

        is BundleEditorMutation.FieldChanged -> {
            (state as? Form)?.let { form ->
                val input = form.input.change(mutation.field, mutation.value)
                val updatedNextDue = if (mutation.field == BundleField.AT_MILEAGE) {
                    form.recomputeAllNextDue(input)
                } else {
                    form.itemNextDue
                }
                form.copy(input = input, itemNextDue = updatedNextDue)
            } ?: state
        }

        is BundleEditorMutation.FieldBlurred -> {
            (state as? Form)?.let { it.copy(touched = it.touched + mutation.field) } ?: state
        }

        is BundleEditorMutation.DatePicked -> {
            (state as? Form)?.let { form ->
                val input = form.input.copy(date = mutation.date)
                form.copy(input = input, itemNextDue = form.recomputeAllNextDue(input))
            } ?: state
        }

        is BundleEditorMutation.PricingModeChanged -> {
            (state as? Form)?.let { form ->
                val nextInput = if (mutation.useLumpSum) {
                    form.input.copy(useLumpSumTotal = true)
                } else {
                    form.input.copy(useLumpSumTotal = false, totalPrice = "")
                }
                val nextErrors = if (mutation.useLumpSum) form.errors else form.errors - BundleField.TOTAL_PRICE
                form.copy(input = nextInput, errors = nextErrors)
            } ?: state
        }

        BundleEditorMutation.AllFieldsTouched -> {
            (state as? Form)?.let { form ->
                val itemFields = BundleItemField.entries.toSet()
                form.copy(
                    touched = BundleField.entries.toSet(),
                    itemTouched = form.input.items.associate { it.key to itemFields }
                )
            } ?: state
        }

        is BundleEditorMutation.ErrorsUpdated -> {
            (state as? Form)?.copy(errors = mutation.errors, itemErrors = mutation.itemErrors) ?: state
        }

        is BundleEditorMutation.ItemAdded -> {
            (state as? Form)?.let { form ->
                val defaultCat = form.categories.firstOrNull()?.id ?: return state
                val newItem = ServiceBundleItemFormInput(key = mutation.key, categoryId = defaultCat)
                val input = form.input.copy(items = form.input.items + newItem)
                val nextDue = newItem.resolveNextDue(
                    carId = form.car.id,
                    atMileage = input.atMileage,
                    date = input.date,
                    rules = form.rules
                )
                form.copy(
                    input = input,
                    errors = form.errors - BundleField.ITEMS,
                    itemNextDue = form.itemNextDue + (newItem.key to nextDue)
                )
            } ?: state
        }

        is BundleEditorMutation.ItemRemoved -> {
            (state as? Form)?.let { form ->
                val input = form.input.copy(items = form.input.items.filterNot { it.key == mutation.key })
                form.copy(
                    input = input,
                    itemTouched = form.itemTouched - mutation.key,
                    itemErrors = form.itemErrors - mutation.key,
                    itemNextDue = form.itemNextDue - mutation.key
                )
            } ?: state
        }

        is BundleEditorMutation.ItemCategoryPicked -> {
            (state as? Form)?.let { form ->
                val items = form.input.items.map { item ->
                    if (item.key == mutation.key) {
                        item.copy(categoryId = mutation.categoryId, nextDueKm = "", nextDueDate = null)
                    } else {
                        item
                    }
                }
                val input = form.input.copy(items = items)
                val updatedItem = items.firstOrNull { it.key == mutation.key }
                val updatedNextDue = if (updatedItem != null) {
                    form.itemNextDue + (
                        mutation.key to updatedItem.resolveNextDue(
                            carId = form.car.id,
                            atMileage = input.atMileage,
                            date = input.date,
                            rules = form.rules
                        )
                        )
                } else {
                    form.itemNextDue
                }
                form.copy(input = input, itemNextDue = updatedNextDue)
            } ?: state
        }

        is BundleEditorMutation.ItemFieldChanged -> {
            (state as? Form)?.let { form ->
                val items = form.input.items.map { item ->
                    if (item.key == mutation.key) item.change(mutation.field, mutation.value) else item
                }
                val input = form.input.copy(items = items)
                val updatedItem = items.firstOrNull { it.key == mutation.key }
                val currentNextDue = form.itemNextDue[mutation.key]
                val updatedNextDue = if (updatedItem != null && currentNextDue != null) {
                    val touched = when (mutation.field) {
                        BundleItemField.NEXT_DUE_KM -> currentNextDue.copy(kmTouched = true)
                        BundleItemField.NEXT_DUE_DATE -> currentNextDue.copy(dateTouched = true)
                        else -> currentNextDue
                    }
                    form.itemNextDue + (
                        mutation.key to touched.withDisplayOf(
                            item = updatedItem,
                            atMileage = input.atMileage,
                            bundleDate = input.date
                        )
                        )
                } else {
                    form.itemNextDue
                }
                form.copy(input = input, itemNextDue = updatedNextDue)
            } ?: state
        }

        is BundleEditorMutation.ItemFieldBlurred -> {
            (state as? Form)?.let { form ->
                val existing = form.itemTouched[mutation.key].orEmpty()
                form.copy(itemTouched = form.itemTouched + (mutation.key to (existing + mutation.field)))
            } ?: state
        }

        is BundleEditorMutation.ItemNextDueDatePicked -> {
            (state as? Form)?.let { form ->
                val items = form.input.items.map { item ->
                    if (item.key == mutation.key) item.copy(nextDueDate = mutation.date) else item
                }
                val input = form.input.copy(items = items)
                val updatedItem = items.firstOrNull { it.key == mutation.key }
                val currentNextDue = form.itemNextDue[mutation.key]
                val updatedNextDue = if (updatedItem != null && currentNextDue != null) {
                    form.itemNextDue + (
                        mutation.key to currentNextDue.copy(dateTouched = true)
                            .withDisplayOf(updatedItem, input.atMileage, input.date)
                        )
                } else {
                    form.itemNextDue
                }
                form.copy(input = input, itemNextDue = updatedNextDue)
            } ?: state
        }

        is BundleEditorMutation.SetItemNextDueExpanded -> {
            (state as? Form)?.let { form ->
                val current = form.itemNextDue[mutation.key] ?: return state
                form.copy(itemNextDue = form.itemNextDue + (mutation.key to current.copy(expanded = mutation.expanded)))
            } ?: state
        }

        is BundleEditorMutation.ItemNextDueReset -> {
            (state as? Form)?.let { form ->
                val items = form.input.items.map { item ->
                    if (item.key == mutation.key) item.copy(nextDueKm = "", nextDueDate = null) else item
                }
                val input = form.input.copy(items = items)
                val updatedItem = items.firstOrNull { it.key == mutation.key }
                val current = form.itemNextDue[mutation.key]
                val updatedNextDue = if (updatedItem != null && current != null) {
                    form.itemNextDue + (
                        mutation.key to current.copy(kmTouched = false, dateTouched = false)
                            .withDisplayOf(updatedItem, input.atMileage, input.date)
                        )
                } else {
                    form.itemNextDue
                }
                form.copy(input = input, itemNextDue = updatedNextDue)
            } ?: state
        }

        is BundleEditorMutation.AttachmentAdded -> {
            (state as? Form)?.let { form ->
                val updated = (form.input.attachments + mutation.attachment)
                    .mapIndexed { index, attachment -> attachment.copy(sortOrder = index) }
                form.copy(input = form.input.copy(attachments = updated))
            } ?: state
        }

        is BundleEditorMutation.AttachmentRemoved -> {
            (state as? Form)?.let { form ->
                val updated = form.input.attachments
                    .filterNot { it.id == mutation.id }
                    .mapIndexed { index, attachment -> attachment.copy(sortOrder = index) }
                form.copy(input = form.input.copy(attachments = updated))
            } ?: state
        }

        is BundleEditorMutation.SetIsSaving -> (state as? Form)?.copy(isSaving = mutation.value) ?: state

        is BundleEditorMutation.SetIsDeleting -> (state as? Form)?.copy(isDeleting = mutation.value) ?: state

        is BundleEditorMutation.SetIsImporting -> (state as? Form)?.copy(isImporting = mutation.value) ?: state

        BundleEditorMutation.SetNotFound -> BundleEditorState.NotFound

        is BundleEditorMutation.MileageConflictDetected -> {
            (state as? Form)?.copy(mileageConflict = mutation.conflict) ?: state
        }

        BundleEditorMutation.MileageConflictResolved -> {
            (state as? Form)?.copy(mileageConflict = null) ?: state
        }

        is BundleEditorMutation.SetExitDialogVisible -> {
            (state as? Form)?.copy(isExitDialogVisible = mutation.value) ?: state
        }
    }
}

private fun ServiceBundleFormInput.change(field: BundleField, value: String) = when (field) {
    BundleField.TITLE -> copy(title = value)
    BundleField.AT_MILEAGE -> copy(atMileage = value)
    BundleField.TOTAL_PRICE -> copy(totalPrice = value)
    BundleField.NOTE -> copy(note = value)
    BundleField.ITEMS -> this
}

private fun ServiceBundleItemFormInput.change(field: BundleItemField, value: String) = when (field) {
    BundleItemField.PRICE -> copy(price = value)
    BundleItemField.NOTE -> copy(note = value)
    BundleItemField.NEXT_DUE_KM -> copy(nextDueKm = value)
    BundleItemField.NEXT_DUE_DATE -> copy(nextDueDate = value.toLongOrNull())
}

private fun Form.recomputeAllNextDue(input: ServiceBundleFormInput): Map<String, BundleItemNextDueState> =
    input.items.associate { item ->
        val current = itemNextDue[item.key]
            ?: item.resolveNextDue(car.id, input.atMileage, input.date, rules)
        item.key to current.withDisplayOf(item, input.atMileage, input.date)
    }

private fun ServiceBundleItemFormInput.resolveNextDue(
    carId: ru.haykor.carmanager.core.domain.CarId,
    atMileage: String,
    date: Long,
    rules: List<ReminderRule>
): BundleItemNextDueState = BundleItemNextDueState(
    rule = ReminderCalculator.resolveRule(categoryId, carId, rules)?.takeIf { it.isActive }
).withDisplayOf(this, atMileage, date)

private val ReminderRule.isActive: Boolean
    get() = enabled && (intervalKm != null || intervalMonths != null)

private fun BundleItemNextDueState.withDisplayOf(
    item: ServiceBundleItemFormInput,
    atMileage: String,
    bundleDate: Long
): BundleItemNextDueState {
    val prefillKm = rule?.intervalKm?.let { interval ->
        atMileage.toLongOrNull()?.let { (it + interval).toString() }
    }
    val prefillDate = rule?.intervalMonths?.let { bundleDate.plusMonthsAtStartOfDay(it) }

    return copy(
        kmText = when {
            kmTouched -> item.nextDueKm
            item.nextDueKm.isNotBlank() -> item.nextDueKm
            else -> prefillKm.orEmpty()
        },
        date = when {
            dateTouched -> item.nextDueDate
            item.nextDueDate != null -> item.nextDueDate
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
