package app.skolko.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal

class AmountParserTest {

    @Test
    fun blankReturnsNull() {
        assertNull(AmountParser.parse(""))
        assertNull(AmountParser.parse("   "))
        assertNull(AmountParser.parse("\u00A0"))
    }

    @Test
    fun dotAndCommaDecimals() {
        assertEquals(0, BigDecimal("12.5").compareTo(AmountParser.parse("12.5")))
        assertEquals(0, BigDecimal("12.5").compareTo(AmountParser.parse("12,5")))
    }

    @Test
    fun stripsSpacesNbspAndGroupingSeparators() {
        assertEquals(0, BigDecimal("1234.56").compareTo(AmountParser.parse("1\u00A0234,56")))
        assertEquals(0, BigDecimal("1234.56").compareTo(AmountParser.parse("1,234.56")))
        assertEquals(0, BigDecimal("1234567.89").compareTo(AmountParser.parse("1 234 567.89")))
        assertEquals(0, BigDecimal("1234567").compareTo(AmountParser.parse("1,234,567")))
    }

    @Test
    fun partialInputsTolerated() {
        assertEquals(0, BigDecimal.ZERO.compareTo(AmountParser.parse(".")))
        assertEquals(0, BigDecimal.ZERO.compareTo(AmountParser.parse(",")))
        assertEquals(0, BigDecimal("12").compareTo(AmountParser.parse("12.")))
        assertEquals(0, BigDecimal("12").compareTo(AmountParser.parse("12,")))
        assertEquals(0, BigDecimal("0.50").compareTo(AmountParser.parse("00.50")))
    }

    @Test
    fun sanitizeInputKeepsOnlyDigitsAndSeparatorsUpToMaxLength() {
        assertEquals("1234.56", AmountParser.sanitizeInput("1\u00A0234.56 abc"))
        assertEquals("5", AmountParser.sanitizeInput("—5"))
        val longInput = "1".repeat(40)
        assertEquals(AmountParser.MAX_INPUT_LENGTH, AmountParser.sanitizeInput(longInput).length)
    }

    @Test
    fun sanitizeInteractiveInputRejectsDuplicateTypedSeparatorAndNormalizesPastedValues() {
        assertEquals("12.34", AmountParser.sanitizeInteractiveInput("12.34.", "12.34"))
        assertEquals("12.34", AmountParser.sanitizeInteractiveInput("12.34,", "12.34"))
        assertEquals("12,34", AmountParser.sanitizeInteractiveInput("12,34.", "12,34"))
        assertEquals("123.4", AmountParser.sanitizeInteractiveInput("1.23.4", "123.4"))
        assertEquals("12.", AmountParser.sanitizeInteractiveInput("12.", "12"))
        assertEquals("1234.56", AmountParser.sanitizeInteractiveInput("1,234.56", ""))
        assertEquals("1234.56", AmountParser.sanitizeInteractiveInput("1,234.56", "12.34"))
        assertEquals("1234567", AmountParser.sanitizeInteractiveInput("1,234,567", ""))
    }
}
