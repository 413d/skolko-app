package app.skolko.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal
import java.math.MathContext

class ConverterTest {

    private val converter = Converter()

    private val usdRates = RatesSnapshot(
        base = "USD",
        rates = mapOf(
            "USD" to BigDecimal("1.0"),
            "EUR" to BigDecimal("0.9197669356434657"),
            "GEL" to BigDecimal("2.58836"),
            "BTC" to BigDecimal("0.0000215112607148"),
            "ZERO" to BigDecimal.ZERO,
            "NEG" to BigDecimal("-1.5"),
        ),
        fetchedAtMillis = 1_000L,
    )

    private val chfRates = RatesSnapshot(
        base = "CHF",
        rates = mapOf(
            "CHF" to BigDecimal.ONE,
            "USD" to BigDecimal("1.1690560482135515"),
            "EUR" to BigDecimal("1.0778371876826902"),
            "GEL" to BigDecimal("3.0259379129534625"),
        ),
        fetchedAtMillis = 2_000L,
    )

    @Test
    fun usdToEurUsesDecimal64() {
        val result = converter.convert(BigDecimal("100"), "USD", "EUR", usdRates)
        val expected = BigDecimal("100")
            .divide(BigDecimal("1.0"), MathContext.DECIMAL64)
            .multiply(BigDecimal("0.9197669356434657"), MathContext.DECIMAL64)
        assertEquals(0, expected.compareTo(result))
    }

    @Test
    fun crossCurrencyWithUsdBaseAndChfBaseMatch() {
        val usdCross = converter.convert(BigDecimal("100"), "EUR", "GEL", usdRates)!!
        val expectedUsd = BigDecimal("100")
            .divide(BigDecimal("0.9197669356434657"), MathContext.DECIMAL64)
            .multiply(BigDecimal("2.58836"), MathContext.DECIMAL64)
        assertEquals(0, expectedUsd.compareTo(usdCross))

        val chfCross = converter.convert(BigDecimal("100"), "EUR", "GEL", chfRates)!!
        val expectedChf = BigDecimal("100")
            .divide(BigDecimal("1.0778371876826902"), MathContext.DECIMAL64)
            .multiply(BigDecimal("3.0259379129534625"), MathContext.DECIMAL64)
        assertEquals(0, expectedChf.compareTo(chfCross))
    }

    @Test
    fun sameCurrencyReturnsExactAmountWhenRateExists() {
        val amount = BigDecimal("12.34567")
        val result = converter.convert(amount, "USD", "USD", usdRates)
        assertEquals(0, amount.compareTo(result))
    }

    @Test
    fun missingOrZeroOrNegativeRateReturnsNull() {
        assertNull(converter.convert(BigDecimal("10"), "USD", "XYZ", usdRates))
        assertNull(converter.convert(BigDecimal("10"), "XYZ", "USD", usdRates))
        assertNull(converter.convert(BigDecimal("10"), "USD", "ZERO", usdRates))
        assertNull(converter.convert(BigDecimal("10"), "ZERO", "USD", usdRates))
        assertNull(converter.convert(BigDecimal("10"), "USD", "NEG", usdRates))
    }

    @Test
    fun zeroAmountReturnsZeroWhenRatesValid() {
        val result = converter.convert(BigDecimal.ZERO, "USD", "EUR", usdRates)
        assertEquals(0, BigDecimal.ZERO.compareTo(result))
    }
}
