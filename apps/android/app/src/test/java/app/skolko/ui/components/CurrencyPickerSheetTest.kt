package app.skolko.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class CurrencyPickerSheetTest {

    @Test
    fun filterCurrenciesMatchesAsciiCodesAndLocalizedNamesUnderTurkishLocale() {
        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))

            val available = listOf("EUR", "ILS", "INR", "TRY", "USD")
            val displayNames = mapOf(
                "EUR" to "Euro",
                "ILS" to "Yeni İsrail Şekeli",
                "INR" to "Hindistan Rupisi",
                "TRY" to "Türk Lirası",
                "USD" to "ABD Doları",
            )

            assertEquals(listOf("INR"), filterCurrencies(available, displayNames, "inr"))
            assertEquals(listOf("INR"), filterCurrencies(available, displayNames, "INR"))
            assertEquals(listOf("ILS"), filterCurrencies(available, displayNames, "İsrail"))
            assertEquals(listOf("TRY"), filterCurrencies(available, displayNames, "Lirası"))
            assertEquals(available, filterCurrencies(available, displayNames, "   "))
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    @Test
    fun buildIsoDisplayNamesMapsIsoCodesAndReturnsNullForRedundantOrNonIsoCodes() {
        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.US)
            val usNames = buildIsoDisplayNames()
            assertNotNull(usNames["USD"])
            assertNotNull(usNames["EUR"])
            assertNull(usNames["BTC"])
            assertNull(usNames["1INCH"])
            assertTrue(usNames.none { (code, name) -> name != null && name.equals(code, ignoreCase = true) })

            val available = listOf("1INCH", "BTC", "EUR", "USD")
            assertEquals(listOf("BTC"), filterCurrencies(available, usNames, "btc"))
            assertEquals(listOf("USD"), filterCurrencies(available, usNames, "dollar"))

            Locale.setDefault(Locale.ROOT)
            val rootNames = buildIsoDisplayNames()
            assertTrue(rootNames.none { (code, name) -> name != null && name.equals(code, ignoreCase = true) })

            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            val trNames = buildIsoDisplayNames()
            assertTrue("ILS" in trNames)
            assertTrue("INR" in trNames)
        } finally {
            Locale.setDefault(originalLocale)
        }
    }
}
