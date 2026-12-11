package ru.haykor.carmanager.core.domain

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toInstant
import org.junit.Test
import ru.haykor.carmanager.core.domain.model.AtLeastOneItemRequired
import ru.haykor.carmanager.core.domain.model.BundleField
import ru.haykor.carmanager.core.domain.model.BundleItemField
import ru.haykor.carmanager.core.domain.model.Invalid
import ru.haykor.carmanager.core.domain.model.NextDueBeforeRecord
import ru.haykor.carmanager.core.domain.model.Required
import ru.haykor.carmanager.core.domain.model.ServiceBundleFormInput
import ru.haykor.carmanager.core.domain.model.ServiceBundleItemFormInput
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class ServiceBundleDraftParserTest {

    private val parser = ServiceBundleDraftParser()
    private val zone = TimeZone.currentSystemDefault()
    private val visitDate = LocalDateTime(2026, 6, 15, 12, 0).toInstant(zone).toEpochMilliseconds()

    private val item1 = ServiceBundleItemFormInput(
        key = "item-1",
        categoryId = ServiceCategoryId("cat-1"),
        price = "2500",
        note = "Oil"
    )

    private val item2 = ServiceBundleItemFormInput(
        key = "item-2",
        categoryId = ServiceCategoryId("cat-2"),
        price = "1500"
    )

    private val input = ServiceBundleFormInput(
        carId = CarId("car"),
        title = "Scheduled TO",
        date = visitDate,
        atMileage = "100000",
        note = "Main dealer",
        items = listOf(item1, item2)
    )

    private fun localDateAtStart(days: Int): Long = LocalDate(2026, 6, days).atStartOfDayIn(zone).toEpochMilliseconds()

    @Test
    fun `empty items fails with AtLeastOneItemRequired`() {
        val result = parser.parse(input.copy(items = emptyList()))

        val invalid = assertIs<ServiceBundleParseResult.Invalid>(result)
        assertEquals(AtLeastOneItemRequired, invalid.errors[BundleField.ITEMS])
    }

    @Test
    fun `itemized pricing ignores totalPrice and sets totalPriceOverride to null`() {
        val result = parser.parse(input.copy(useLumpSumTotal = false, totalPrice = "invalid"))

        val valid = assertIs<ServiceBundleParseResult.Valid>(result)
        assertNull(valid.draft.totalPriceOverride)
        assertEquals(listOf(2500L, 1500L), valid.draft.items.map { it.price })
    }

    @Test
    fun `lump sum mode requires valid non-negative totalPrice`() {
        val missing = parser.parse(input.copy(useLumpSumTotal = true, totalPrice = ""))
        assertEquals(Required, assertIs<ServiceBundleParseResult.Invalid>(missing).errors[BundleField.TOTAL_PRICE])

        val negative = parser.parse(input.copy(useLumpSumTotal = true, totalPrice = "-5"))
        assertEquals(Invalid, assertIs<ServiceBundleParseResult.Invalid>(negative).errors[BundleField.TOTAL_PRICE])

        val valid = parser.parse(input.copy(useLumpSumTotal = true, totalPrice = " 15000 "))
        assertEquals(15_000L, assertIs<ServiceBundleParseResult.Valid>(valid).draft.totalPriceOverride)
    }

    @Test
    fun `per-item nextDue validation checks against shared mileage and date`() {
        val badItem = item1.copy(
            nextDueKm = "100000",
            nextDueDate = localDateAtStart(15)
        )
        val result = parser.parse(input.copy(items = listOf(badItem)))

        val invalid = assertIs<ServiceBundleParseResult.Invalid>(result)
        assertEquals(NextDueBeforeRecord, invalid.itemErrors[badItem.key]?.get(BundleItemField.NEXT_DUE_KM))
        assertEquals(NextDueBeforeRecord, invalid.itemErrors[badItem.key]?.get(BundleItemField.NEXT_DUE_DATE))
    }
}
