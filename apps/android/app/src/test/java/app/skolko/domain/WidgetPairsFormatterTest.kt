package app.skolko.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.util.Locale

class WidgetPairsFormatterTest {

    private val converter = Converter()

    private val fullRates = RatesSnapshot(
        base = "USD",
        rates = mapOf(
            "USD" to BigDecimal("1"),
            "EUR" to BigDecimal("0.9234"),
            "BTC" to BigDecimal("0.00001"),
            "ETH" to BigDecimal("0.0004"),
            "GBP" to BigDecimal("0.79"),
        ),
        fetchedAtMillis = 1_700_000_000_000L,
    )

    @Test
    fun buildRowsFormatsUnitConversionWithExactBigDecimal() {
        val pairs = listOf(
            CurrencyPair("USD", "EUR"),
            CurrencyPair("BTC", "USD"),
            CurrencyPair("ETH", "USD"),
        )

        val rows = WidgetPairsFormatter.buildRows(pairs, fullRates, converter, Locale.US)

        assertEquals(
            listOf(
                WidgetPairRow("USD", "EUR", "0.9234"),
                WidgetPairRow("BTC", "USD", "100,000"),
                WidgetPairRow("ETH", "USD", "2,500"),
            ),
            rows,
        )
    }

    @Test
    fun buildRowsCompactModeCapsFractionDigitsForLargeRates() {
        val liveLikeRates = RatesSnapshot(
            base = "USD",
            rates = mapOf(
                "USD" to BigDecimal("1"),
                "EUR" to BigDecimal("0.92344"),
                "JPY" to BigDecimal("154.216"),
                "BTC" to BigDecimal("0.000010159284"), // ~98,432.133 USD
                "ETH" to BigDecimal("0.0003934"), // ~2,541.942 USD
            ),
            fetchedAtMillis = 1_700_000_000_000L,
        )
        val pairs = listOf(
            CurrencyPair("USD", "EUR"),
            CurrencyPair("USD", "JPY"),
            CurrencyPair("BTC", "USD"),
            CurrencyPair("ETH", "USD"),
        )

        val compactRows = WidgetPairsFormatter.buildRows(
            pairs = pairs,
            rates = liveLikeRates,
            converter = converter,
            locale = Locale.US,
            compact = true,
        )

        assertEquals(
            listOf(
                WidgetPairRow("USD", "EUR", "0.9234"),
                WidgetPairRow("USD", "JPY", "154.22"),
                WidgetPairRow("BTC", "USD", "98,432"),
                WidgetPairRow("ETH", "USD", "2,542"),
            ),
            compactRows,
        )
    }

    @Test
    fun buildRowsReturnsDashWhenRatesNullOrCurrencyMissingOrNonPositive() {
        val pairs = listOf(
            CurrencyPair("USD", "EUR"),
            CurrencyPair("USD", "XYZ"),
            CurrencyPair("USD", "ZERO"),
        )

        val nullRows = WidgetPairsFormatter.buildRows(pairs, null, converter, Locale.US)
        assertEquals(listOf("—", "—", "—"), nullRows.map { it.formattedRate })

        val ratesWithZero = fullRates.copy(
            rates = fullRates.rates + ("ZERO" to BigDecimal.ZERO),
        )
        val partialRows = WidgetPairsFormatter.buildRows(pairs, ratesWithZero, converter, Locale.US)
        assertEquals(listOf("0.9234", "—", "—"), partialRows.map { it.formattedRate })
    }

    @Test
    fun defaultPairsUsesStarterPairsWhenAllAvailable() {
        val defaults = WidgetConfigValidator.defaultPairs(listOf("BTC", "ETH", "EUR", "GBP", "USD"))

        assertEquals(
            listOf(
                CurrencyPair("USD", "EUR"),
                CurrencyPair("BTC", "USD"),
                CurrencyPair("ETH", "USD"),
            ),
            defaults,
        )
    }

    @Test
    fun defaultPairsFallsBackWhenStarterCodesMissing() {
        val fiatOnly = WidgetConfigValidator.defaultPairs(listOf("AUD", "CAD", "EUR", "GBP", "USD"))
        assertEquals(3, fiatOnly.size)
        assertEquals(CurrencyPair("USD", "EUR"), fiatOnly.first())
        assertTrue(fiatOnly.all { it.from != it.to })
        assertEquals(fiatOnly.size, fiatOnly.toSet().size)
        assertTrue(fiatOnly.all { it.from in setOf("AUD", "CAD", "EUR", "GBP", "USD") && it.to in setOf("AUD", "CAD", "EUR", "GBP", "USD") })

        assertEquals(
            WidgetConfigValidator.DEFAULT_STARTER_PAIRS,
            WidgetConfigValidator.defaultPairs(emptyList()),
        )
        assertEquals(emptyList<CurrencyPair>(), WidgetConfigValidator.defaultPairs(listOf("USD")))
    }

    @Test
    fun nextAvailablePairSkipsExistingAndSelfPairs() {
        val available = listOf("BTC", "ETH", "EUR", "USD")
        val starter = WidgetConfigValidator.DEFAULT_STARTER_PAIRS
        val next = WidgetConfigValidator.nextAvailablePair(starter, available)
        assertTrue(next != null && next !in starter && next.from != next.to)

        val fivePairs = listOf(
            CurrencyPair("USD", "EUR"),
            CurrencyPair("BTC", "USD"),
            CurrencyPair("ETH", "USD"),
            CurrencyPair("EUR", "USD"),
            CurrencyPair("USD", "BTC"),
        )
        assertNull(WidgetConfigValidator.nextAvailablePair(fivePairs, available))
        assertNull(WidgetConfigValidator.nextAvailablePair(emptyList(), listOf("USD")))
    }

    @Test
    fun validationRejectsEmptyOverMaxSelfPairsAndDuplicates() {
        assertFalse(WidgetConfigValidator.isValid(emptyList()))
        assertFalse(WidgetConfigValidator.isValid(listOf(CurrencyPair("USD", "USD"))))
        assertFalse(
            WidgetConfigValidator.isValid(
                listOf(
                    CurrencyPair("USD", "EUR"),
                    CurrencyPair("USD", "EUR"),
                ),
            ),
        )
        val sixPairs = listOf(
            CurrencyPair("USD", "EUR"),
            CurrencyPair("EUR", "USD"),
            CurrencyPair("BTC", "USD"),
            CurrencyPair("ETH", "USD"),
            CurrencyPair("GBP", "USD"),
            CurrencyPair("USD", "GBP"),
        )
        assertFalse(WidgetConfigValidator.isValid(sixPairs))
        assertTrue(WidgetConfigValidator.isValid(sixPairs.take(5)))

        assertEquals(
            setOf(0, 2),
            WidgetConfigValidator.duplicateIndices(
                listOf(
                    CurrencyPair("USD", "EUR"),
                    CurrencyPair("BTC", "USD"),
                    CurrencyPair("usd", "eur"),
                ),
            ),
        )

        val sanitized = WidgetConfigValidator.sanitize(
            listOf(
                CurrencyPair(" usd ", "eur"),
                CurrencyPair("", "USD"),
                CurrencyPair("USD", "USD"),
                CurrencyPair("USD", "EUR"),
                CurrencyPair("btc", "usd"),
                CurrencyPair("eth", "usd"),
                CurrencyPair("gbp", "usd"),
                CurrencyPair("jpy", "usd"),
                CurrencyPair("cad", "usd"),
            ),
        )
        assertEquals(
            listOf(
                CurrencyPair("USD", "EUR"),
                CurrencyPair("BTC", "USD"),
                CurrencyPair("ETH", "USD"),
                CurrencyPair("GBP", "USD"),
                CurrencyPair("JPY", "USD"),
            ),
            sanitized,
        )
    }
}
