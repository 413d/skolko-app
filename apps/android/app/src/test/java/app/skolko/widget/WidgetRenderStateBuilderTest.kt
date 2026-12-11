package app.skolko.widget

import app.skolko.domain.Converter
import app.skolko.domain.CurrencyPair
import app.skolko.domain.RatesDateFormatter
import app.skolko.domain.RatesSnapshot
import app.skolko.domain.WidgetConfig
import app.skolko.domain.WidgetPairRow
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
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
import java.util.concurrent.atomic.AtomicBoolean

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

    @Test
    fun resolveSizingAdaptsTypographyAndPaddingAcrossTileSizes() {
        val twoByTwoDefault = CurrencyPairsWidgetUpdater.resolveSizing(
            minWidthDp = 110,
            minHeightDp = 110,
            rowCount = 3,
        )
        assertTrue(twoByTwoDefault.compactWidth)
        assertFalse(twoByTwoDefault.compactVertical)
        assertEquals(12.5f, twoByTwoDefault.pairTextSizeSp, 0.01f)
        assertEquals(13.5f, twoByTwoDefault.rateTextSizeSp, 0.01f)
        assertEquals(12, twoByTwoDefault.horizontalPaddingDp)
        assertEquals(10, twoByTwoDefault.verticalPaddingDp)
        assertEquals(2, twoByTwoDefault.rowVerticalPaddingDp)

        val twoByTwoFiveRows = CurrencyPairsWidgetUpdater.resolveSizing(
            minWidthDp = 110,
            minHeightDp = 110,
            rowCount = 5,
        )
        assertTrue(twoByTwoFiveRows.compactWidth)
        assertTrue(twoByTwoFiveRows.compactVertical)
        assertEquals(11.5f, twoByTwoFiveRows.pairTextSizeSp, 0.01f)
        assertEquals(12f, twoByTwoFiveRows.rateTextSizeSp, 0.01f)
        assertEquals(8, twoByTwoFiveRows.verticalPaddingDp)
        assertEquals(0, twoByTwoFiveRows.rowVerticalPaddingDp)

        val fourByTwoFiveRows = CurrencyPairsWidgetUpdater.resolveSizing(
            minWidthDp = 280,
            minHeightDp = 110,
            rowCount = 5,
        )
        assertFalse(fourByTwoFiveRows.compactWidth)
        assertTrue(fourByTwoFiveRows.compactVertical)
        assertEquals(11.5f, fourByTwoFiveRows.pairTextSizeSp, 0.01f)
        assertEquals(16, fourByTwoFiveRows.horizontalPaddingDp)
        assertEquals(8, fourByTwoFiveRows.verticalPaddingDp)
        assertEquals(0, fourByTwoFiveRows.rowVerticalPaddingDp)

        val fourByThreeFiveRows = CurrencyPairsWidgetUpdater.resolveSizing(
            minWidthDp = 280,
            minHeightDp = 200,
            rowCount = 5,
        )
        assertFalse(fourByThreeFiveRows.compactWidth)
        assertFalse(fourByThreeFiveRows.compactVertical)
        assertEquals(15.5f, fourByThreeFiveRows.pairTextSizeSp, 0.01f)
        assertEquals(16.5f, fourByThreeFiveRows.rateTextSizeSp, 0.01f)
        assertEquals(18, fourByThreeFiveRows.horizontalPaddingDp)
        assertEquals(16, fourByThreeFiveRows.verticalPaddingDp)
        assertEquals(4, fourByThreeFiveRows.rowVerticalPaddingDp)
    }

    @Test
    fun formatPairLabelUsesCompactSlashAndWideSpacedSlash() {
        assertEquals("USD/EUR", CurrencyPairsWidgetUpdater.formatPairLabel("USD", "EUR", compact = true))
        assertEquals("USD / EUR", CurrencyPairsWidgetUpdater.formatPairLabel("USD", "EUR", compact = false))
    }

    @Test
    fun isMissingRateMatchesPlaceholderDashOnly() {
        assertTrue(CurrencyPairsWidgetUpdater.isMissingRate("—"))
        assertFalse(CurrencyPairsWidgetUpdater.isMissingRate("0.9234"))
        assertFalse(CurrencyPairsWidgetUpdater.isMissingRate(""))
    }

    @Test
    fun exclusiveRefreshCoalescesConcurrentTapsToSingleNetworkCall() = runTest {
        val inFlight = AtomicBoolean(false)
        val gate = CompletableDeferred<Unit>()
        var starts = 0
        var refreshes = 0
        val finishResults = mutableListOf<Boolean>()

        val first = async {
            CurrencyPairsWidgetUpdater.runExclusiveRefresh(
                inFlight = inFlight,
                timeoutMs = 5_000L,
                onStart = { starts++ },
                refresh = {
                    refreshes++
                    gate.await()
                    Result.success(Unit)
                },
                onFinish = { finishResults += it },
            )
        }
        val second = async {
            // Ensure first acquires inFlight before second runs
            while (!inFlight.get()) {
                delay(1)
            }
            CurrencyPairsWidgetUpdater.runExclusiveRefresh(
                inFlight = inFlight,
                timeoutMs = 5_000L,
                onStart = { starts++ },
                refresh = {
                    refreshes++
                    Result.failure(IOException("should not run"))
                },
                onFinish = { finishResults += it },
            )
        }

        while (!inFlight.get()) {
            delay(1)
        }
        val secondResult = second.await()
        assertFalse(secondResult)
        gate.complete(Unit)
        val firstResult = first.await()

        assertTrue(firstResult)
        assertEquals(1, starts)
        assertEquals(1, refreshes)
        assertEquals(listOf(true), finishResults)
        assertFalse(inFlight.get())
    }
}
