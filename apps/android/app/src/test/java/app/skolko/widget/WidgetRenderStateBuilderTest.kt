package app.skolko.widget

import app.skolko.domain.Converter
import app.skolko.domain.CurrencyPair
import app.skolko.domain.RatesDateFormatter
import app.skolko.domain.RatesSnapshot
import app.skolko.domain.WidgetConfig
import app.skolko.domain.WidgetPairRow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.math.BigDecimal
import java.time.ZoneOffset
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class WidgetRenderStateBuilderTest {

    private val converter = Converter()

    private val rates = RatesSnapshot(
        base = "USD",
        rates = mapOf(
            "USD" to BigDecimal("1"),
            "EUR" to BigDecimal("0.9234"),
            "BTC" to BigDecimal("0.00001"),
        ),
        fetchedAtMillis = 1_765_395_240_000L, // 2025-12-10T19:34:00Z
    )

    @Test
    fun unconfiguredWidgetMarksIsConfiguredFalseAndEmptyRows() {
        val state = WidgetRenderStateBuilder.build(
            config = null,
            rates = rates,
            converter = converter,
            nowMillis = rates.fetchedAtMillis + 60_000L,
            locale = Locale.US,
            zoneId = ZoneOffset.UTC,
        )

        assertFalse(state.isConfigured)
        assertTrue(state.rows.isEmpty())
    }

    @Test
    fun configuredWidgetBuildsRowsAndFormattedTimestamp() {
        val config = WidgetConfig(
            listOf(
                CurrencyPair("USD", "EUR"),
                CurrencyPair("BTC", "USD"),
            ),
        )
        val now = rates.fetchedAtMillis + 60_000L
        val state = WidgetRenderStateBuilder.build(
            config = config,
            rates = rates,
            converter = converter,
            nowMillis = now,
            locale = Locale.US,
            zoneId = ZoneOffset.UTC,
        )

        assertTrue(state.isConfigured)
        assertEquals(
            listOf(
                WidgetPairRow("USD", "EUR", "0.9234"),
                WidgetPairRow("BTC", "USD", "100,000"),
            ),
            state.rows,
        )
        assertEquals(
            RatesDateFormatter.format(rates.fetchedAtMillis, now, ZoneOffset.UTC),
            state.statusLabel,
        )
        assertFalse(state.compact)
        assertFalse(state.isRefreshing)
        assertFalse(state.refreshFailed)
    }

    @Test
    fun compactWidgetUsesCompactTimestampAndCompactFlag() {
        val config = WidgetConfig(
            listOf(
                CurrencyPair("USD", "EUR"),
                CurrencyPair("BTC", "USD"),
                CurrencyPair("ETH", "USD"),
            ),
        )
        val now = rates.fetchedAtMillis + 60_000L
        val state = WidgetRenderStateBuilder.build(
            config = config,
            rates = rates,
            converter = converter,
            nowMillis = now,
            compact = true,
            locale = Locale.US,
            zoneId = ZoneOffset.UTC,
        )

        assertTrue(state.compact)
        assertEquals(
            RatesDateFormatter.formatCompact(rates.fetchedAtMillis, now, ZoneOffset.UTC),
            state.statusLabel,
        )
        assertTrue(CurrencyPairsWidgetUpdater.isCompactWidth(0))
        assertTrue(CurrencyPairsWidgetUpdater.isCompactWidth(110))
        assertTrue(CurrencyPairsWidgetUpdater.isCompactWidth(160))
        assertFalse(CurrencyPairsWidgetUpdater.isCompactWidth(200))
        assertFalse(CurrencyPairsWidgetUpdater.isCompactWidth(280))
    }

    @Test
    fun refreshingAndFailedStatesPreserveCachedRows() {
        val config = WidgetConfig(listOf(CurrencyPair("USD", "EUR")))
        val state = WidgetRenderStateBuilder.build(
            config = config,
            rates = rates,
            converter = converter,
            nowMillis = rates.fetchedAtMillis + 60_000L,
            isRefreshing = false,
            refreshFailed = true,
            locale = Locale.US,
            zoneId = ZoneOffset.UTC,
        )

        assertTrue(state.refreshFailed)
        assertEquals(listOf(WidgetPairRow("USD", "EUR", "0.9234")), state.rows)
    }

    @Test
    fun missingRatesCacheLeavesStatusLabelNullAndRowsAsDashes() {
        val config = WidgetConfig(listOf(CurrencyPair("USD", "EUR"), CurrencyPair("BTC", "USD")))
        val state = WidgetRenderStateBuilder.build(
            config = config,
            rates = null,
            converter = converter,
            nowMillis = 1_765_395_300_000L,
            locale = Locale.US,
            zoneId = ZoneOffset.UTC,
        )

        assertTrue(state.isConfigured)
        assertNull(state.statusLabel)
        assertEquals(listOf("—", "—"), state.rows.map { it.formattedRate })
    }

    @Test
    fun boundedRefreshReturnsFalseOnTimeoutOrFailureAndTrueOnSuccess() = runTest {
        assertTrue(
            CurrencyPairsWidgetUpdater.executeBoundedRefresh(timeoutMs = 1_000L) {
                Result.success(Unit)
            },
        )
        assertFalse(
            CurrencyPairsWidgetUpdater.executeBoundedRefresh(timeoutMs = 1_000L) {
                Result.failure(IOException("offline"))
            },
        )
        assertFalse(
            CurrencyPairsWidgetUpdater.executeBoundedRefresh(timeoutMs = 500L) {
                delay(5_000L)
                Result.success(Unit)
            },
        )
    }
}
