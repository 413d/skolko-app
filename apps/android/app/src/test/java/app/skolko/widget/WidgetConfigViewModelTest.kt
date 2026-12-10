package app.skolko.widget

import app.skolko.data.RatesRepository
import app.skolko.data.store.AppStore
import app.skolko.data.store.InitialSnapshot
import app.skolko.data.store.WidgetsSnapshot
import app.skolko.domain.AppUiData
import app.skolko.domain.Converter
import app.skolko.domain.CurrencyGroup
import app.skolko.domain.CurrencyPair
import app.skolko.domain.CurrencyRow
import app.skolko.domain.RatesSnapshot
import app.skolko.domain.ThemeMode
import app.skolko.domain.WidgetConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.math.BigDecimal
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class WidgetConfigViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun sampleRates() = RatesSnapshot(
        base = "USD",
        rates = mapOf(
            "USD" to BigDecimal("1"),
            "EUR" to BigDecimal("0.9234"),
            "BTC" to BigDecimal("0.00001"),
            "ETH" to BigDecimal("0.0004"),
            "GBP" to BigDecimal("0.79"),
            "JPY" to BigDecimal("154.21"),
        ),
        fetchedAtMillis = 1_700_000_000_000L,
    )

    private fun defaultUiData() = AppUiData(
        groups = listOf(CurrencyGroup("g1", "Fiat", listOf(CurrencyRow("r1", "USD")))),
        selectedGroupId = "g1",
        themeMode = ThemeMode.DARK,
    )

    @Test
    fun newWidgetLoadsDefaultStarterPairsAndLivePreview() = runTest(testDispatcher) {
        val store = FakeWidgetAppStore(
            initial = InitialSnapshot(defaultUiData(), sampleRates()),
        )
        var refreshCalls = 0
        val repo = FakeRatesRepository {
            refreshCalls++
            Result.success(Unit)
        }

        val vm = WidgetConfigViewModel(
            appWidgetId = 42,
            appStore = store,
            ratesRepository = repo,
            converter = Converter(),
            ioDispatcher = testDispatcher,
            localeProvider = { Locale.US },
        )
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue(state.loaded)
        assertEquals(ThemeMode.DARK, state.themeMode)
        assertEquals(0, refreshCalls)
        assertEquals(
            listOf(
                CurrencyPair("USD", "EUR"),
                CurrencyPair("BTC", "USD"),
                CurrencyPair("ETH", "USD"),
            ),
            state.pairs.map { CurrencyPair(it.from, it.to) },
        )
        assertEquals(listOf("0.9234", "100,000", "2,500"), state.pairs.map { it.ratePreview })
        assertTrue(state.canAddPair)
        assertTrue(state.canRemovePair)
        assertTrue(state.canSave)
        assertFalse(state.hasDuplicates)
    }

    @Test
    fun existingWidgetLoadsSavedPairs() = runTest(testDispatcher) {
        val store = FakeWidgetAppStore(
            initial = InitialSnapshot(defaultUiData(), sampleRates()),
            savedConfigs = mutableMapOf(
                42 to WidgetConfig(listOf(CurrencyPair("EUR", "GBP"))),
            ),
        )
        val vm = WidgetConfigViewModel(
            appWidgetId = 42,
            appStore = store,
            ratesRepository = FakeRatesRepository(),
            converter = Converter(),
            ioDispatcher = testDispatcher,
            localeProvider = { Locale.US },
        )
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue(state.loaded)
        assertEquals(listOf(CurrencyPair("EUR", "GBP")), state.pairs.map { CurrencyPair(it.from, it.to) })
        assertFalse(state.canRemovePair)
        assertTrue(state.canAddPair)
        assertTrue(state.canSave)
    }

    @Test
    fun emptyRatesCacheTriggersInitialRefreshAndHandlesFailureAndRetry() = runTest(testDispatcher) {
        val store = FakeWidgetAppStore(
            initial = InitialSnapshot(defaultUiData(), cachedRates = null),
        )
        var failNext = true
        val refreshForces = mutableListOf<Boolean>()
        lateinit var repo: FakeRatesRepository
        repo = FakeRatesRepository { force ->
            refreshForces += force
            if (failNext) {
                Result.failure(IOException("offline"))
            } else {
                repo.emit(sampleRates())
                Result.success(Unit)
            }
        }

        val vm = WidgetConfigViewModel(
            appWidgetId = 7,
            appStore = store,
            ratesRepository = repo,
            converter = Converter(),
            ioDispatcher = testDispatcher,
            localeProvider = { Locale.US },
        )
        advanceUntilIdle()

        assertEquals(listOf(false), refreshForces)
        assertTrue(vm.uiState.value.ratesLoadFailed)
        assertFalse(vm.uiState.value.loadingRates)
        assertTrue(vm.uiState.value.availableCurrencies.isEmpty())
        assertFalse(vm.uiState.value.canSave)

        failNext = false
        vm.onRetryRates()
        advanceUntilIdle()

        assertEquals(listOf(false, true), refreshForces)
        assertFalse(vm.uiState.value.ratesLoadFailed)
        assertTrue(vm.uiState.value.canSave)
        assertEquals(listOf("BTC", "ETH", "EUR", "GBP", "JPY", "USD"), vm.uiState.value.availableCurrencies)
        assertEquals("0.9234", vm.uiState.value.pairs.first().ratePreview)
    }

    @Test
    fun editFromToSwapAddRemoveAndDuplicateValidation() = runTest(testDispatcher) {
        val store = FakeWidgetAppStore(
            initial = InitialSnapshot(defaultUiData(), sampleRates()),
        )
        val vm = WidgetConfigViewModel(
            appWidgetId = 42,
            appStore = store,
            ratesRepository = FakeRatesRepository(),
            converter = Converter(),
            ioDispatcher = testDispatcher,
            localeProvider = { Locale.US },
        )
        advanceUntilIdle()

        // Swap index 0: USD->EUR becomes EUR->USD
        vm.onSwapPair(0)
        advanceUntilIdle()
        assertEquals(CurrencyPair("EUR", "USD"), CurrencyPair(vm.uiState.value.pairs[0].from, vm.uiState.value.pairs[0].to))

        // Edit index 1 (BTC->USD) to EUR->USD -> duplicate with index 0
        vm.onUpdateFrom(1, "EUR")
        advanceUntilIdle()
        assertTrue(vm.uiState.value.hasDuplicates)
        assertTrue(vm.uiState.value.pairs[0].isDuplicate)
        assertTrue(vm.uiState.value.pairs[1].isDuplicate)
        assertFalse(vm.uiState.value.pairs[2].isDuplicate)
        assertFalse(vm.uiState.value.canSave)

        // Refuses to save while duplicate
        var savedCallbackCount = 0
        vm.save { savedCallbackCount++ }
        advanceUntilIdle()
        assertEquals(0, savedCallbackCount)
        assertTrue(store.savedConfigs.isEmpty())

        // Fix duplicate by changing index 1 to GBP->JPY
        vm.onUpdateFrom(1, "GBP")
        vm.onUpdateTo(1, "JPY")
        advanceUntilIdle()
        assertFalse(vm.uiState.value.hasDuplicates)
        assertTrue(vm.uiState.value.canSave)

        // Add pairs up to max 5
        vm.onAddPair()
        vm.onAddPair()
        vm.onAddPair() // ignored beyond 5
        advanceUntilIdle()
        assertEquals(5, vm.uiState.value.pairs.size)
        assertFalse(vm.uiState.value.canAddPair)

        // Save persists config
        vm.save { savedCallbackCount++ }
        advanceUntilIdle()
        assertEquals(1, savedCallbackCount)
        assertEquals(5, store.savedConfigs[42]?.pairs?.size)

        // Remove down to 1; extra remove ignored
        repeat(6) { vm.onRemovePair(0) }
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.pairs.size)
        assertFalse(vm.uiState.value.canRemovePair)
    }

    private class FakeWidgetAppStore(
        private val initial: InitialSnapshot,
        val savedConfigs: MutableMap<Int, WidgetConfig> = mutableMapOf(),
    ) : AppStore {
        override suspend fun loadInitial(): InitialSnapshot = initial
        override suspend fun saveUiState(uiData: AppUiData) = Unit
        override suspend fun saveCachedRates(rates: RatesSnapshot) = Unit
        override suspend fun loadWidgetConfig(appWidgetId: Int): WidgetConfig? = savedConfigs[appWidgetId]
        override suspend fun loadWidgetsSnapshot(appWidgetIds: IntArray): WidgetsSnapshot =
            WidgetsSnapshot(
                configs = appWidgetIds.toList().mapNotNull { id -> savedConfigs[id]?.let { id to it } }.toMap(),
                cachedRates = initial.cachedRates,
            )
        override suspend fun saveWidgetConfig(appWidgetId: Int, config: WidgetConfig) {
            savedConfigs[appWidgetId] = config
        }
        override suspend fun deleteWidgetConfigs(appWidgetIds: IntArray) {
            appWidgetIds.forEach { savedConfigs.remove(it) }
        }
    }

    private class FakeRatesRepository(
        private val onRefresh: suspend (Boolean) -> Result<Unit> = { Result.success(Unit) },
    ) : RatesRepository {
        private val _rates = MutableStateFlow<RatesSnapshot?>(null)
        override val rates: StateFlow<RatesSnapshot?> = _rates.asStateFlow()

        override fun seed(snapshot: RatesSnapshot?) {
            if (_rates.value == null && snapshot != null) {
                _rates.value = snapshot
            }
        }

        fun emit(snapshot: RatesSnapshot?) {
            _rates.value = snapshot
        }

        override suspend fun refresh(force: Boolean): Result<Unit> = onRefresh(force)
    }
}
