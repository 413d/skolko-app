package app.skolko.data

import app.skolko.data.rates.RatesSource
import app.skolko.data.store.AppStore
import app.skolko.data.store.InitialSnapshot
import app.skolko.data.store.WidgetsSnapshot
import app.skolko.domain.AppUiData
import app.skolko.domain.CurrencyGroup
import app.skolko.domain.CurrencyRow
import app.skolko.domain.RatesSnapshot
import app.skolko.domain.WidgetConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.math.BigDecimal

@OptIn(ExperimentalCoroutinesApi::class)
class RatesRepositoryTest {

    private fun snapshot(fetchedAt: Long, eur: String = "0.92") = RatesSnapshot(
        base = "USD",
        rates = mapOf("USD" to BigDecimal.ONE, "EUR" to BigDecimal(eur)),
        fetchedAtMillis = fetchedAt,
    )

    @Test
    fun skipsNetworkWhenCacheYoungerThanOneHour() = runTest {
        val now = 4_000_000L
        val cached = snapshot(fetchedAt = now - 3_599_999L)
        var fetchCalls = 0
        val repo = DefaultRatesRepository(
            source = FakeSource {
                fetchCalls++
                snapshot(now)
            },
            store = FakeStore(),
            clock = { now },
        )
        repo.seed(cached)

        val result = repo.refresh(force = false)
        assertTrue(result.isSuccess)
        assertEquals(0, fetchCalls)
        assertEquals(cached, repo.rates.value)
    }

    @Test
    fun fetchesWhenCacheAtLeastOneHourOld() = runTest {
        val now = 4_000_000L
        val stale = snapshot(fetchedAt = now - 3_600_000L, eur = "0.90")
        val fresh = snapshot(fetchedAt = now, eur = "0.95")
        var fetchCalls = 0
        val store = FakeStore()
        val repo = DefaultRatesRepository(
            source = FakeSource {
                fetchCalls++
                fresh
            },
            store = store,
            clock = { now },
        )
        repo.seed(stale)

        val result = repo.refresh(force = false)
        assertTrue(result.isSuccess)
        assertEquals(1, fetchCalls)
        assertEquals(fresh, repo.rates.value)
        assertEquals(listOf(fresh), store.savedRates)
    }

    @Test
    fun fetchesWhenClockMovedBackwardPastCachedTimestamp() = runTest {
        val now = 2_000_000L
        val futureCached = snapshot(fetchedAt = now + 60_000L, eur = "0.90")
        val fresh = snapshot(fetchedAt = now, eur = "0.94")
        var fetchCalls = 0
        val store = FakeStore()
        val repo = DefaultRatesRepository(
            source = FakeSource {
                fetchCalls++
                fresh
            },
            store = store,
            clock = { now },
        )
        repo.seed(futureCached)

        val result = repo.refresh(force = false)
        assertTrue(result.isSuccess)
        assertEquals(1, fetchCalls)
        assertEquals(fresh, repo.rates.value)
        assertEquals(listOf(fresh), store.savedRates)
    }

    @Test
    fun forceRefreshBypassesTtl() = runTest {
        val now = 4_000_000L
        val recent = snapshot(fetchedAt = now - 1_000L, eur = "0.90")
        val fresh = snapshot(fetchedAt = now, eur = "0.96")
        var fetchCalls = 0
        val repo = DefaultRatesRepository(
            source = FakeSource {
                fetchCalls++
                fresh
            },
            store = FakeStore(),
            clock = { now },
        )
        repo.seed(recent)

        val result = repo.refresh(force = true)
        assertTrue(result.isSuccess)
        assertEquals(1, fetchCalls)
        assertEquals(fresh, repo.rates.value)
    }

    @Test
    fun networkFailurePreservesCachedRatesAndReturnsFailure() = runTest {
        val now = 5_000_000L
        val stale = snapshot(fetchedAt = now - 4_000_000L)
        val store = FakeStore()
        val repo = DefaultRatesRepository(
            source = FakeSource { throw IOException("offline") },
            store = store,
            clock = { now },
        )
        repo.seed(stale)

        val result = repo.refresh(force = false)
        assertTrue(result.isFailure)
        assertEquals(stale, repo.rates.value)
        assertTrue(store.savedRates.isEmpty())
    }

    @Test
    fun concurrentRefreshesDeduplicateToSingleNetworkCall() = runTest {
        val now = 5_000_000L
        val gate = CompletableDeferred<Unit>()
        var fetchCalls = 0
        val fresh = snapshot(fetchedAt = now)
        val repo = DefaultRatesRepository(
            source = FakeSource {
                fetchCalls++
                gate.await()
                fresh
            },
            store = FakeStore(),
            clock = { now },
        )

        val job1 = async { repo.refresh(force = false) }
        val job2 = async { repo.refresh(force = false) }
        gate.complete(Unit)
        val results = awaitAll(job1, job2)

        assertTrue(results.all { it.isSuccess })
        assertEquals(1, fetchCalls)
    }

    @Test
    fun onRatesUpdatedCalledOnSuccessfulRefreshOnly() = runTest {
        var now = 10_000_000L
        var shouldFail = false
        var updateCallbacks = 0
        val repo = DefaultRatesRepository(
            source = FakeSource {
                if (shouldFail) throw IOException("network down")
                snapshot(fetchedAt = now)
            },
            store = FakeStore(),
            clock = { now },
            onRatesUpdated = { updateCallbacks++ },
        )

        assertTrue(repo.refresh(force = false).isSuccess)
        assertEquals(1, updateCallbacks)

        // Within TTL: skipped, callback must not fire again
        now += 60_000L
        assertTrue(repo.refresh(force = false).isSuccess)
        assertEquals(1, updateCallbacks)

        // Failure: callback must not fire
        shouldFail = true
        assertTrue(repo.refresh(force = true).isFailure)
        assertEquals(1, updateCallbacks)

        // Forced success: callback fires
        shouldFail = false
        assertTrue(repo.refresh(force = true).isSuccess)
        assertEquals(2, updateCallbacks)
    }

    @Test
    fun throwingOnRatesUpdatedDoesNotFailRefresh() = runTest {
        val fresh = snapshot(fetchedAt = 20_000_000L)
        val repo = DefaultRatesRepository(
            source = FakeSource { fresh },
            store = FakeStore(),
            clock = { 20_000_000L },
            onRatesUpdated = { throw IllegalStateException("widget manager unavailable") },
        )

        val result = repo.refresh(force = true)
        assertTrue(result.isSuccess)
        assertEquals(fresh, repo.rates.value)
    }

    private class FakeSource(private val block: suspend () -> RatesSnapshot) : RatesSource {
        override suspend fun fetchLatest(): RatesSnapshot = block()
    }

    private class FakeStore : AppStore {
        val savedRates = mutableListOf<RatesSnapshot>()

        override suspend fun loadInitial(): InitialSnapshot = InitialSnapshot(
            uiData = AppUiData(
                groups = listOf(CurrencyGroup("g", "Fiat", listOf(CurrencyRow("r", "USD")))),
                selectedGroupId = "g",
            ),
            cachedRates = null,
        )

        override suspend fun saveUiState(uiData: AppUiData) = Unit

        override suspend fun saveCachedRates(rates: RatesSnapshot) {
            savedRates += rates
        }

        override suspend fun loadWidgetConfig(appWidgetId: Int): WidgetConfig? = null

        override suspend fun loadWidgetsSnapshot(appWidgetIds: IntArray): WidgetsSnapshot =
            WidgetsSnapshot(configs = emptyMap(), cachedRates = savedRates.lastOrNull())

        override suspend fun saveWidgetConfig(appWidgetId: Int, config: WidgetConfig) = Unit

        override suspend fun deleteWidgetConfigs(appWidgetIds: IntArray) = Unit
    }
}
