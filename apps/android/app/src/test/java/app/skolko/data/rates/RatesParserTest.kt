package app.skolko.data.rates

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.util.Locale

class RatesParserTest {

    private val parser = RatesParser()

    @Test
    fun parsesNestedDataFormatWithStringRates() {
        val body = """
            {
              "data": {
                "currency": "usd",
                "rates": {
                  "usd": "1.0",
                  "eur": "0.9197669356434657",
                  "btc": "0.0000215112607148"
                }
              }
            }
        """.trimIndent()

        val snapshot = parser.parse(body, fetchedAtMillis = 12345L)
        assertEquals("USD", snapshot.base)
        assertEquals(12345L, snapshot.fetchedAtMillis)
        assertEquals(BigDecimal("1.0"), snapshot.rates["USD"])
        assertEquals(BigDecimal("0.9197669356434657"), snapshot.rates["EUR"])
        assertEquals(BigDecimal("0.0000215112607148"), snapshot.rates["BTC"])
    }

    @Test
    fun parsesFlatMapFormatAndDetectsChfBase() {
        val body = """
            {
              "CHF": 1,
              "USD": 1.1690560482135515,
              "EUR": 1.0778371876826902,
              "GEL": 3.03006347
            }
        """.trimIndent()

        val snapshot = parser.parse(body, fetchedAtMillis = 999L)
        assertEquals("CHF", snapshot.base)
        assertEquals(0, BigDecimal.ONE.compareTo(snapshot.rates["CHF"]))
        assertEquals(BigDecimal("1.1690560482135515"), snapshot.rates["USD"])
        assertEquals(BigDecimal("1.0778371876826902"), snapshot.rates["EUR"])
        assertEquals(BigDecimal("3.03006347"), snapshot.rates["GEL"])
    }

    @Test
    fun parsesStandardBaseAndRatesFormatSeedingOmittedBase() {
        val body = """
            {
              "base": "EUR",
              "rates": {
                "USD": 1.0872,
                "GEL": 2.95
              }
            }
        """.trimIndent()

        val snapshot = parser.parse(body, fetchedAtMillis = 2222L)
        assertEquals("EUR", snapshot.base)
        assertEquals(2222L, snapshot.fetchedAtMillis)
        assertEquals(BigDecimal.ONE, snapshot.rates["EUR"])
        assertEquals(BigDecimal("1.0872"), snapshot.rates["USD"])
        assertEquals(BigDecimal("2.95"), snapshot.rates["GEL"])
    }

    @Test
    fun parsesKeyedCurrencyObjectFormat() {
        val body = """
            {
              "date": "2026-12-08",
              "usd": {
                "usd": 1,
                "eur": 0.9197,
                "rub": 99.5
              }
            }
        """.trimIndent()

        val snapshot = parser.parse(body, fetchedAtMillis = 3333L)
        assertEquals("USD", snapshot.base)
        assertEquals(3333L, snapshot.fetchedAtMillis)
        assertEquals(BigDecimal("1"), snapshot.rates["USD"])
        assertEquals(BigDecimal("0.9197"), snapshot.rates["EUR"])
        assertEquals(BigDecimal("99.5"), snapshot.rates["RUB"])
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsBaseAndRatesWhenExplicitBaseRateIsNonPositive() {
        parser.parse("""{"base":"EUR","rates":{"EUR":0,"USD":1.0872}}""", fetchedAtMillis = 1L)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsBaseAndRatesWhenNoValidPositiveRatesExist() {
        parser.parse("""{"base":"EUR","rates":{"USD":0,"BAD":"abc"}}""", fetchedAtMillis = 1L)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsEmptyKeyedCurrencyObject() {
        parser.parse("""{"date":"2026-12-08","usd":{}}""", fetchedAtMillis = 1L)
    }

    @Test
    fun dropsInvalidIndividualRatesButKeepsValidEntries() {
        val body = """
            {
              "data": {
                "currency": "USD",
                "rates": {
                  "USD": "1",
                  "EUR": "0.92",
                  "BAD": "abc",
                  "ZERO": "0",
                  "NEG": "-1.5"
                }
              }
            }
        """.trimIndent()

        val snapshot = parser.parse(body, fetchedAtMillis = 500L)
        assertEquals(2, snapshot.rates.size)
        assertFalse(snapshot.rates.containsKey("BAD"))
        assertFalse(snapshot.rates.containsKey("ZERO"))
        assertFalse(snapshot.rates.containsKey("NEG"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsEmptyMap() {
        parser.parse("{}", fetchedAtMillis = 1L)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNestedMissingBase() {
        parser.parse("""{"data":{"currency":"USD","rates":{"EUR":"0.92"}}}""", fetchedAtMillis = 1L)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsFlatMapWithoutUnitBase() {
        parser.parse("""{"USD":1.1,"EUR":0.92}""", fetchedAtMillis = 1L)
    }

    @Test
    fun normalizesCurrencyCodesWithRootLocaleUnderTurkishLocale() {
        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))

            val flatSnapshot = parser.parse(
                body = """{"usd": 1, "inr": 84.5, "ils": 3.7}""",
                fetchedAtMillis = 1000L,
            )
            assertEquals("USD", flatSnapshot.base)
            assertTrue(flatSnapshot.rates.containsKey("INR"))
            assertTrue(flatSnapshot.rates.containsKey("ILS"))
            assertEquals(BigDecimal("84.5"), flatSnapshot.rates["INR"])
            assertEquals(BigDecimal("3.7"), flatSnapshot.rates["ILS"])

            val nestedSnapshot = parser.parse(
                body = """{"data":{"currency":"inr","rates":{"inr":"1","ils":"0.044"}}}""",
                fetchedAtMillis = 2000L,
            )
            assertEquals("INR", nestedSnapshot.base)
            assertEquals(BigDecimal("1"), nestedSnapshot.rates["INR"])
            assertEquals(BigDecimal("0.044"), nestedSnapshot.rates["ILS"])
        } finally {
            Locale.setDefault(originalLocale)
        }
    }
}
