package ru.haykor.carmanager.core.domain

import dev.zacsweers.metro.Inject
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import ru.haykor.carmanager.core.domain.model.AtLeastOneItemRequired
import ru.haykor.carmanager.core.domain.model.BundleField
import ru.haykor.carmanager.core.domain.model.BundleFieldError
import ru.haykor.carmanager.core.domain.model.BundleItemField
import ru.haykor.carmanager.core.domain.model.Invalid
import ru.haykor.carmanager.core.domain.model.NextDueBeforeRecord
import ru.haykor.carmanager.core.domain.model.ServiceBundleDraft
import ru.haykor.carmanager.core.domain.model.ServiceBundleFormInput
import ru.haykor.carmanager.core.domain.model.ServiceBundleItemDraft
import ru.haykor.carmanager.core.domain.model.ServiceBundleItemFormInput
import kotlin.time.Instant

@Inject
class ServiceBundleDraftParser {

    fun validate(input: ServiceBundleFormInput): ServiceBundleValidationResult {
        val normalized = input.normalized()
        val atMileageValue = normalized.atMileage.toLongOrNull()

        val validators = buildMap {
            put(BundleField.TITLE, optional(maxLength(TITLE_MAX_LENGTH)))
            put(BundleField.AT_MILEAGE, required() + matches { it.toLongOrNull() in 0..MAX_MILEAGE })
            put(BundleField.NOTE, optional(maxLength(NOTE_MAX_LENGTH)))
            if (normalized.useLumpSumTotal) {
                put(BundleField.TOTAL_PRICE, required() + matches { it.toLongOrNull() != null && it.toLong() >= 0 })
            }
        }

        val bundleErrors = buildMap<BundleField, BundleFieldError> {
            for ((field, validator) in validators) {
                validator.validate(normalized.valueOf(field))?.let { put(field, it) }
            }
            if (normalized.items.isEmpty()) {
                put(BundleField.ITEMS, AtLeastOneItemRequired)
            }
        }

        val itemErrors = buildMap<String, Map<BundleItemField, BundleFieldError>> {
            for (item in normalized.items) {
                val errors = validateItem(item, atMileageValue, normalized.date)
                if (errors.isNotEmpty()) {
                    put(item.key, errors)
                }
            }
        }

        return ServiceBundleValidationResult(
            errors = bundleErrors,
            itemErrors = itemErrors
        )
    }

    fun parse(input: ServiceBundleFormInput): ServiceBundleParseResult {
        val normalized = input.normalized()
        val validation = validate(normalized)
        if (!validation.isValid) {
            return ServiceBundleParseResult.Invalid(
                errors = validation.errors,
                itemErrors = validation.itemErrors
            )
        }

        return ServiceBundleParseResult.Valid(
            ServiceBundleDraft(
                carId = normalized.carId,
                title = normalized.title.ifEmpty { null },
                date = normalized.date,
                atMileage = normalized.atMileage.toLong(),
                note = normalized.note.ifEmpty { null },
                totalPriceOverride = if (normalized.useLumpSumTotal) normalized.totalPrice.toLong() else null,
                items = normalized.items.map { item ->
                    ServiceBundleItemDraft(
                        existingRecordId = item.existingRecordId,
                        categoryId = item.categoryId,
                        price = item.price.toLongOrNull(),
                        note = item.note.ifEmpty { null },
                        nextDueKm = item.nextDueKm.toLongOrNull(),
                        nextDueDate = item.nextDueDate
                    )
                },
                attachments = normalized.attachments.mapIndexed { index, attachment ->
                    attachment.copy(sortOrder = index)
                }
            )
        )
    }

    private fun validateItem(
        item: ServiceBundleItemFormInput,
        atMileage: Long?,
        bundleDate: Long
    ): Map<BundleItemField, BundleFieldError> = buildMap {
        optional(matches { it.toLongOrNull() != null && it.toLong() >= 0 }).validate(item.price)
            ?.let { put(BundleItemField.PRICE, it) }
        optional(maxLength(NOTE_MAX_LENGTH)).validate(item.note)
            ?.let { put(BundleItemField.NOTE, it) }
        nextDueKmError(item.nextDueKm, atMileage)?.let { put(BundleItemField.NEXT_DUE_KM, it) }
        nextDueDateError(item.nextDueDate, bundleDate)?.let { put(BundleItemField.NEXT_DUE_DATE, it) }
    }

    private fun ServiceBundleFormInput.normalized() = copy(
        title = title.trim(),
        atMileage = atMileage.trim(),
        note = note.trim(),
        totalPrice = totalPrice.trim(),
        items = items.map { item ->
            item.copy(
                price = item.price.trim(),
                note = item.note.trim(),
                nextDueKm = item.nextDueKm.trim()
            )
        }
    )

    private fun ServiceBundleFormInput.valueOf(field: BundleField): String = when (field) {
        BundleField.TITLE -> title
        BundleField.AT_MILEAGE -> atMileage
        BundleField.TOTAL_PRICE -> totalPrice
        BundleField.NOTE -> note
        BundleField.ITEMS -> ""
    }

    private fun nextDueKmError(nextDueKmText: String, atMileage: Long?): BundleFieldError? {
        if (nextDueKmText.isEmpty()) return null
        val nextDueKm = nextDueKmText.toLongOrNull() ?: return Invalid
        if (nextDueKm < 0) return Invalid
        if (atMileage == null) return null
        return NextDueBeforeRecord.takeIf { nextDueKm <= atMileage }
    }

    private fun nextDueDateError(nextDueDate: Long?, bundleDate: Long): BundleFieldError? {
        if (nextDueDate == null) return null
        val zone = TimeZone.currentSystemDefault()
        return NextDueBeforeRecord.takeIf { nextDueDate.toLocalDate(zone) <= bundleDate.toLocalDate(zone) }
    }

    private fun Long.toLocalDate(zone: TimeZone) = Instant.fromEpochMilliseconds(this).toLocalDateTime(zone).date

    private companion object {
        const val TITLE_MAX_LENGTH = 120
        const val MAX_MILEAGE = 9_999_999L
        const val NOTE_MAX_LENGTH = 500
    }
}

data class ServiceBundleValidationResult(
    val errors: Map<BundleField, BundleFieldError> = emptyMap(),
    val itemErrors: Map<String, Map<BundleItemField, BundleFieldError>> = emptyMap()
) {
    val isValid: Boolean get() = errors.isEmpty() && itemErrors.isEmpty()
}

sealed interface ServiceBundleParseResult {
    data class Valid(val draft: ServiceBundleDraft) : ServiceBundleParseResult
    data class Invalid(
        val errors: Map<BundleField, BundleFieldError>,
        val itemErrors: Map<String, Map<BundleItemField, BundleFieldError>>
    ) : ServiceBundleParseResult
}
