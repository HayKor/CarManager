package ru.haykor.carmanager.core.domain

import dev.zacsweers.metro.Inject
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import ru.haykor.carmanager.core.domain.model.Invalid
import ru.haykor.carmanager.core.domain.model.NextDueBeforeRecord
import ru.haykor.carmanager.core.domain.model.RecordField
import ru.haykor.carmanager.core.domain.model.RecordFieldError
import ru.haykor.carmanager.core.domain.model.ServiceRecordDraft
import ru.haykor.carmanager.core.domain.model.ServiceRecordFormInput
import kotlin.time.Instant

@Inject
class ServiceRecordDraftParser {

    fun validate(input: ServiceRecordFormInput): Map<RecordField, RecordFieldError> {
        val normalized = input.normalized()

        val validators = mapOf(
            RecordField.AT_MILEAGE to (required() + matches { it.toLongOrNull() in 0..MAX_MILEAGE }),
            RecordField.PRICE to optional(matches { it.toLongOrNull() != null && it.toLong() >= 0 }),
            RecordField.NOTE to optional(maxLength(NOTE_MAX_LENGTH))
        )

        return buildMap {
            for ((field, validator) in validators) {
                validator.validate(normalized.valueOf(field))?.let { put(field, it) }
            }
            nextDueKmError(normalized)?.let { put(RecordField.NEXT_DUE_KM, it) }
            nextDueDateError(normalized)?.let { put(RecordField.NEXT_DUE_DATE, it) }
        }
    }

    fun parse(input: ServiceRecordFormInput): ServiceRecordParseResult {
        val normalized = input.normalized()
        val errors = validate(normalized)
        if (errors.isNotEmpty()) return ServiceRecordParseResult.Invalid(errors)

        return ServiceRecordParseResult.Valid(
            ServiceRecordDraft(
                carId = normalized.carId,
                atMileage = normalized.atMileage.toLong(),
                price = normalized.price.toLongOrNull(),
                categoryId = normalized.categoryId,
                note = normalized.note.ifEmpty { null },
                attachments = normalized.attachments.mapIndexed { index, attachment ->
                    attachment.copy(sortOrder = index)
                },
                date = normalized.date,
                nextDueKm = normalized.nextDueKm.toLongOrNull(),
                nextDueDate = normalized.nextDueDate
            )
        )
    }

    // Validate and parse the same normalized values so the saved draft matches validation.
    private fun ServiceRecordFormInput.normalized() = copy(
        atMileage = atMileage.trim(),
        price = price.trim(),
        note = note.trim(),
        nextDueKm = nextDueKm.trim()
    )

    private fun ServiceRecordFormInput.valueOf(field: RecordField): String = when (field) {
        RecordField.AT_MILEAGE -> atMileage
        RecordField.PRICE -> price
        RecordField.NOTE -> note
        RecordField.NEXT_DUE_KM -> nextDueKm
        RecordField.NEXT_DUE_DATE -> ""
    }

    private fun nextDueKmError(input: ServiceRecordFormInput): RecordFieldError? {
        if (input.nextDueKm.isEmpty()) return null
        val nextDueKm = input.nextDueKm.toLongOrNull() ?: return Invalid
        if (nextDueKm < 0) return Invalid
        val atMileage = input.atMileage.toLongOrNull() ?: return null
        return NextDueBeforeRecord.takeIf { nextDueKm <= atMileage }
    }

    private fun nextDueDateError(input: ServiceRecordFormInput): RecordFieldError? {
        val nextDueDate = input.nextDueDate ?: return null
        val zone = TimeZone.currentSystemDefault()
        return NextDueBeforeRecord.takeIf { nextDueDate.toLocalDate(zone) <= input.date.toLocalDate(zone) }
    }

    private fun Long.toLocalDate(zone: TimeZone) = Instant.fromEpochMilliseconds(this).toLocalDateTime(zone).date

    private companion object {
        const val MAX_MILEAGE = 9_999_999L
        const val NOTE_MAX_LENGTH = 500
    }
}

sealed interface ServiceRecordParseResult {
    data class Valid(val draft: ServiceRecordDraft) : ServiceRecordParseResult
    data class Invalid(val errors: Map<RecordField, RecordFieldError>) : ServiceRecordParseResult
}
