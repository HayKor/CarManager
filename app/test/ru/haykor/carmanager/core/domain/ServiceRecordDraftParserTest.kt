package ru.haykor.carmanager.core.domain

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toInstant
import org.junit.Test
import ru.haykor.carmanager.core.domain.model.NextDueBeforeRecord
import ru.haykor.carmanager.core.domain.model.RecordField
import ru.haykor.carmanager.core.domain.model.ServiceRecordFormInput
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ServiceRecordDraftParserTest {

    private val parser = ServiceRecordDraftParser()
    private val zone = TimeZone.currentSystemDefault()
    private val recordDate = LocalDateTime(2026, 6, 15, 12, 0).toInstant(zone).toEpochMilliseconds()

    private val input = ServiceRecordFormInput(
        carId = CarId("car"),
        categoryId = ServiceCategoryId("category"),
        atMileage = "100000",
        date = recordDate
    )

    private fun localDateAtStart(days: Int): Long = LocalDate(2026, 6, days).atStartOfDayIn(zone).toEpochMilliseconds()

    @Test
    fun `next due km must be greater than record mileage`() {
        assertEquals(
            NextDueBeforeRecord,
            parser.validate(input.copy(nextDueKm = "100000"))[RecordField.NEXT_DUE_KM]
        )
        assertEquals(
            NextDueBeforeRecord,
            parser.validate(input.copy(nextDueKm = "99000"))[RecordField.NEXT_DUE_KM]
        )
        assertNull(parser.validate(input.copy(nextDueKm = "100001"))[RecordField.NEXT_DUE_KM])
    }

    @Test
    fun `next due date must be after the record date`() {
        assertEquals(
            NextDueBeforeRecord,
            parser.validate(input.copy(nextDueDate = localDateAtStart(15)))[RecordField.NEXT_DUE_DATE]
        )
        assertEquals(
            NextDueBeforeRecord,
            parser.validate(input.copy(nextDueDate = localDateAtStart(14)))[RecordField.NEXT_DUE_DATE]
        )
        assertNull(parser.validate(input.copy(nextDueDate = localDateAtStart(16)))[RecordField.NEXT_DUE_DATE])
    }

    @Test
    fun `blank next due fields parse to null`() {
        val result = parser.parse(input.copy(nextDueKm = "  ", nextDueDate = null))

        result as ServiceRecordParseResult.Valid
        assertNull(result.draft.nextDueKm)
        assertNull(result.draft.nextDueDate)
    }

    @Test
    fun `next due km is optional`() {
        val without = parser.parse(input) as ServiceRecordParseResult.Valid
        assertNull(without.draft.nextDueKm)

        val with = parser.parse(input.copy(nextDueKm = "110000")) as ServiceRecordParseResult.Valid
        assertEquals(110_000L, with.draft.nextDueKm)
    }
}
