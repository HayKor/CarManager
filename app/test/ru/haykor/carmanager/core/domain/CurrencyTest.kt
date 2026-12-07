package ru.haykor.carmanager.core.domain

import org.junit.Test
import ru.haykor.carmanager.core.domain.model.Currency
import kotlin.test.assertEquals

class CurrencyTest {

    @Test
    fun `default currency is RUB`() {
        assertEquals(Currency.RUB, Currency.DEFAULT)
    }

    @Test
    fun `currency symbols match specification`() {
        assertEquals("₽", Currency.RUB.symbol)
        assertEquals("$", Currency.USD.symbol)
        assertEquals("€", Currency.EUR.symbol)
        assertEquals("₴", Currency.UAH.symbol)
    }

    @Test
    fun `fromNameOrDefault resolves valid names`() {
        Currency.entries.forEach { currency ->
            assertEquals(currency, Currency.fromNameOrDefault(currency.name))
        }
    }

    @Test
    fun `fromNameOrDefault falls back to DEFAULT for null or unknown values`() {
        assertEquals(Currency.DEFAULT, Currency.fromNameOrDefault(null))
        assertEquals(Currency.DEFAULT, Currency.fromNameOrDefault(""))
        assertEquals(Currency.DEFAULT, Currency.fromNameOrDefault("GBP"))
    }
}
