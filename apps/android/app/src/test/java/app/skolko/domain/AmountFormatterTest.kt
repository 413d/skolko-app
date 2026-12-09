package app.skolko.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.math.BigDecimal
import java.util.Locale

class AmountFormatterTest {

    @Test
    fun roundsHalfUpToFourDecimalsWithGrouping() {
        assertEquals(
            "1,234,567.1235",
            AmountFormatter.formatDisplay(BigDecimal("1234567.12345"), Locale.US),
        )
        val fr = AmountFormatter.formatDisplay(BigDecimal("1234.56"), Locale.FRANCE)
        assertFalse(fr.contains('.'))
        assertEquals("1234,56", fr.replace("\u00A0", "").replace("\u202F", ""))
    }

    @Test
    fun tinyCryptoAndZeroNeverUseScientificNotation() {
        assertEquals("0", AmountFormatter.formatDisplay(BigDecimal("0.00002151"), Locale.US))
        assertEquals("0.0001", AmountFormatter.formatDisplay(BigDecimal("0.00006"), Locale.US))
        assertEquals("0", AmountFormatter.formatDisplay(BigDecimal("0.0000"), Locale.US))
        assertEquals("0", AmountFormatter.formatDisplay(BigDecimal("-0.0000"), Locale.US))
        assertEquals(
            "1000000000000",
            AmountFormatter.formatDisplay(BigDecimal("1000000000000"), Locale.US).replace(",", ""),
        )
    }

    @Test
    fun formatPlainHasNoGroupingRoundsHalfUpAndAvoidsScientificNotation() {
        assertEquals("1840", AmountFormatter.formatPlain(BigDecimal("1840.0000")))
        assertEquals("1234567.1235", AmountFormatter.formatPlain(BigDecimal("1234567.12345")))
        assertEquals("0", AmountFormatter.formatPlain(BigDecimal("0.00001")))
        assertEquals("0", AmountFormatter.formatPlain(BigDecimal("-0.00001")))
        assertEquals("0.0001", AmountFormatter.formatPlain(BigDecimal("0.00006")))
        assertEquals("1000000000000", AmountFormatter.formatPlain(BigDecimal("1000000000000")))
    }

    @Test
    fun clipboardFormatHasNoGroupingAndNoScientificNotation() {
        assertEquals("1234.5 EUR", AmountFormatter.formatClipboard(BigDecimal("1234.5000"), "EUR"))
        assertEquals("0 BTC", AmountFormatter.formatClipboard(BigDecimal("0.00001"), "BTC"))
        assertEquals("0.0001 BTC", AmountFormatter.formatClipboard(BigDecimal("0.00006"), "BTC"))
        assertEquals("0 USD", AmountFormatter.formatClipboard(BigDecimal.ZERO, "USD"))
    }
}
