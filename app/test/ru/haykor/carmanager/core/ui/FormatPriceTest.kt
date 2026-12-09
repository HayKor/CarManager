package ru.haykor.carmanager.core.ui

import org.junit.After
import org.junit.Before
import org.junit.Test
import ru.haykor.carmanager.core.domain.model.Currency
import java.util.Locale
import kotlin.test.assertEquals

class FormatPriceTest {

    private lateinit var previousLocale: Locale

    @Before
    fun setUp() {
        previousLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() {
        Locale.setDefault(previousLocale)
    }

    @Test
    fun `formatPrice appends currency symbol after formatted number`() {
        assertEquals("1,500 ₽", formatPrice(1500, Currency.RUB))
        assertEquals("1,500 $", formatPrice(1500, Currency.USD))
        assertEquals("1,500 €", formatPrice(1500, Currency.EUR))
        assertEquals("1,500 ₴", formatPrice(1500, Currency.UAH))
    }
}
