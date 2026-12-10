package app.skolko.ui

import app.cash.turbine.test
import app.skolko.data.RatesRepository
import app.skolko.data.store.AppStore
import app.skolko.data.store.InitialSnapshot
import app.skolko.data.store.WidgetsSnapshot
import app.skolko.domain.AppUiData
import app.skolko.domain.Converter
import app.skolko.domain.CurrencyGroup
import app.skolko.domain.CurrencyRow
import app.skolko.domain.GroupNameResult
import app.skolko.domain.RatesSnapshot
import app.skolko.domain.ThemeMode
import app.skolko.domain.WidgetConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class ConverterViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun defaultRates(fetchedAt: Long = Instant.parse("2026-12-08T19:34:00Z").toEpochMilli()) =
        RatesSnapshot(
            base = "USD",
            rates = mapOf(
                "USD" to BigDecimal("1.0"),
                "EUR" to BigDecimal("0.92"),
                "GEL" to BigDecimal("2.70"),
                "BTC" to BigDecimal("0.00001"),
            ),
            fetchedAtMillis = fetchedAt,
        )

    private fun defaultUiData() = AppUiData(
        groups = listOf(
            CurrencyGroup(
                id = "g1",
                name = "Fiat",
                rows = listOf(
                    CurrencyRow(id = "r-usd", currencyCode = "USD"),
                    CurrencyRow(id = "r-eur", currencyCode = "EUR"),
                ),
                activeRowId = "r-usd",
                activeAmount = "",
            ),
        ),
        selectedGroupId = "g1",
        themeMode = ThemeMode.SYSTEM,
    )

    private fun createVm(
        store: FakeAppStore = FakeAppStore(InitialSnapshot(defaultUiData(), defaultRates())),
        repo: FakeRatesRepository = FakeRatesRepository(),
        now: Long = Instant.parse("2026-12-08T20:00:00Z").toEpochMilli(),
    ): ConverterViewModel {
        Dispatchers.setMain(testDispatcher)
        return ConverterViewModel(
            appStore = store,
            ratesRepository = repo,
            converter = Converter(),
            ioDispatcher = testDispatcher,
            defaultDispatcher = testDispatcher,
            clock = { now },
            localeProvider = { Locale.US },
            zoneId = ZoneOffset.UTC,
        )
    }

    @Test
    fun startupLoadsCacheImmediatelyBeforeNetworkCompletes() = runTest(testDispatcher) {
        val gate = CompletableDeferred<Result<Unit>>()
        val repo = FakeRatesRepository {
            gate.await()
        }
        val vm = createVm(repo = repo)

        vm.uiState.test {
            val initial = awaitItem()
            assertFalse(initial.loaded)

            runCurrent()
            val loaded = awaitItem()
            assertTrue(loaded.loaded)
            assertTrue(loaded.hasRates)
            assertEquals("08 Dec at 19:34", loaded.ratesUpdatedLabel)
            assertEquals(listOf("USD", "EUR"), loaded.rows.map { it.currencyCode })

            gate.complete(Result.success(Unit))
            runCurrent()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun typingRecalculatesOtherRowsInstantlyAndDebouncesSave() = runTest(testDispatcher) {
        val store = FakeAppStore(InitialSnapshot(defaultUiData(), defaultRates()))
        val vm = createVm(store = store)
        advanceUntilIdle()

        vm.onAmountChange("r-usd", "1")
        runCurrent()
        vm.onAmountChange("r-usd", "10")
        runCurrent()
        vm.onAmountChange("r-usd", "100")
        runCurrent()

        val state = vm.uiState.value
        assertEquals("100", state.rows[0].displayAmount)
        assertEquals("92", state.rows[1].displayAmount)
        assertEquals("92 EUR", state.rows[1].clipboardText)
        assertEquals(0, store.savedUiStates.size)

        advanceTimeBy(399)
        runCurrent()
        assertEquals(0, store.savedUiStates.size)

        advanceTimeBy(1)
        runCurrent()
        assertEquals(1, store.savedUiStates.size)
        assertEquals("100", store.savedUiStates.single().groups.first().activeAmount)
    }

    @Test
    fun flushPendingSavePersistsDebouncedAmountImmediatelyWithoutDuplicateSave() = runTest(testDispatcher) {
        val store = FakeAppStore(InitialSnapshot(defaultUiData(), defaultRates()))
        val vm = createVm(store = store)
        advanceUntilIdle()

        vm.onAmountChange("r-usd", "250")
        runCurrent()
        advanceTimeBy(100)
        runCurrent()
        assertEquals(0, store.savedUiStates.size)

        vm.flushPendingSave()
        runCurrent()
        assertEquals(1, store.savedUiStates.size)
        assertEquals("250", store.savedUiStates.single().groups.first().activeAmount)

        advanceTimeBy(500)
        runCurrent()
        vm.flushPendingSave()
        runCurrent()
        assertEquals(1, store.savedUiStates.size)
    }

    @Test
    fun editingFormattedNonActiveRowSanitizesInput() = runTest(testDispatcher) {
        val vm = createVm()
        advanceUntilIdle()

        vm.onAmountChange("r-eur", "1\u00A0234.56")
        runCurrent()

        val state = vm.uiState.value
        assertFalse(state.rows[0].isActive)
        assertTrue(state.rows[1].isActive)
        assertEquals("1234.56", state.rows[1].displayAmount)
        // 1234.56 / 0.92 = 1341.913043478...
        assertEquals("1,341.913", state.rows[0].displayAmount)
    }

    @Test
    fun nonActiveRowExposesPlainEditAmountAndAppendingZeroConvertsAccurately() = runTest(testDispatcher) {
        val vm = createVm()
        advanceUntilIdle()

        vm.onAmountChange("r-usd", "2000")
        runCurrent()

        val afterUsd = vm.uiState.value
        assertEquals("1,840", afterUsd.rows[1].displayAmount)
        assertEquals("1840", afterUsd.rows[1].editAmount)

        vm.onAmountChange("r-eur", "18400")
        runCurrent()

        val afterEur = vm.uiState.value
        assertTrue(afterEur.rows[1].isActive)
        assertEquals("18400", afterEur.rows[1].displayAmount)
        assertEquals("18400", afterEur.rows[1].editAmount)
        assertEquals("20,000", afterEur.rows[0].displayAmount)
        assertEquals("20000", afterEur.rows[0].editAmount)
    }

    @Test
    fun duplicateDecimalSeparatorOnActiveRowIsIgnored() = runTest(testDispatcher) {
        val vm = createVm()
        advanceUntilIdle()

        vm.onAmountChange("r-usd", "12.34")
        runCurrent()
        vm.onAmountChange("r-usd", "12.34.")
        runCurrent()
        assertEquals("12.34", vm.uiState.value.rows[0].displayAmount)
        assertEquals("12.34", vm.uiState.value.rows[0].editAmount)

        vm.onAmountChange("r-usd", "12.34,")
        runCurrent()
        assertEquals("12.34", vm.uiState.value.rows[0].displayAmount)
        assertEquals("12.34", vm.uiState.value.rows[0].editAmount)
    }

    @Test
    fun clearRowClearsActiveAmountAndOtherRows() = runTest(testDispatcher) {
        val store = FakeAppStore(InitialSnapshot(defaultUiData(), defaultRates()))
        val vm = createVm(store = store)
        advanceUntilIdle()

        vm.onAmountChange("r-usd", "100")
        runCurrent()
        vm.onClearRow("r-usd")
        runCurrent()

        val state = vm.uiState.value
        assertTrue(state.rows.all { it.displayAmount.isEmpty() })
        assertTrue(state.rows.all { it.clipboardText == null })
        assertEquals(1, store.savedUiStates.size)
        assertEquals("", store.savedUiStates.last().groups.first().activeAmount)
    }

    @Test
    fun removeActiveRowResetsActiveRowIdAndAmounts() = runTest(testDispatcher) {
        val store = FakeAppStore(InitialSnapshot(defaultUiData(), defaultRates()))
        val vm = createVm(store = store)
        advanceUntilIdle()

        vm.onAmountChange("r-usd", "50")
        runCurrent()
        vm.onRemoveRow("r-usd")
        runCurrent()

        val state = vm.uiState.value
        assertEquals(listOf("EUR"), state.rows.map { it.currencyCode })
        assertFalse(state.rows[0].isActive)
        assertEquals("", state.rows[0].displayAmount)
        assertNull(store.savedUiStates.last().groups.first().activeRowId)
    }

    @Test
    fun removingAllRowsEmitsEmptyGroupStateAndAllowsReAddingCurrency() = runTest(testDispatcher) {
        val store = FakeAppStore(InitialSnapshot(defaultUiData(), defaultRates()))
        val vm = createVm(store = store)
        advanceUntilIdle()

        vm.onRemoveRow("r-usd")
        runCurrent()
        vm.onRemoveRow("r-eur")
        runCurrent()

        val emptyState = vm.uiState.value
        assertTrue(emptyState.hasRates)
        assertTrue(emptyState.rows.isEmpty())
        assertTrue(emptyState.usedCurrencies.isEmpty())
        assertTrue(emptyState.availableCurrencies.isNotEmpty())
        assertEquals(CardBodyState.EMPTY_GROUP, resolveCardBodyState(emptyState))
        assertTrue(store.savedUiStates.last().groups.first().rows.isEmpty())

        vm.onAddCurrency("USD")
        runCurrent()

        val restoredState = vm.uiState.value
        assertEquals(listOf("USD"), restoredState.rows.map { it.currencyCode })
        assertEquals(CardBodyState.ROWS, resolveCardBodyState(restoredState))
    }

    @Test
    fun changeCurrencyRejectsDuplicateAndRecalculatesOnValidChange() = runTest(testDispatcher) {
        val vm = createVm()
        advanceUntilIdle()

        vm.onAmountChange("r-usd", "100")
        runCurrent()

        // Duplicate USD on r-eur should be ignored
        vm.onCurrencyChange("r-eur", "USD")
        runCurrent()
        assertEquals("EUR", vm.uiState.value.rows[1].currencyCode)

        // Valid change to GEL recalculates 100 USD -> 270 GEL
        vm.onCurrencyChange("r-eur", "GEL")
        runCurrent()
        assertEquals("GEL", vm.uiState.value.rows[1].currencyCode)
        assertEquals("270", vm.uiState.value.rows[1].displayAmount)
    }

    @Test
    fun addCurrencyAppendsRowAndConvertsFromActiveRow() = runTest(testDispatcher) {
        val vm = createVm()
        advanceUntilIdle()

        vm.onAmountChange("r-usd", "100")
        runCurrent()

        vm.onAddCurrency("GEL")
        runCurrent()

        val codes = vm.uiState.value.rows.map { it.currencyCode }
        assertEquals(listOf("USD", "EUR", "GEL"), codes)
        assertEquals("270", vm.uiState.value.rows[2].displayAmount)
    }

    @Test
    fun currencyMutationsNormalizeWithRootLocaleUnderTurkishLocale() = runTest(testDispatcher) {
        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))

            val vm = createVm()
            advanceUntilIdle()

            vm.onCurrencyChange("r-eur", "ils")
            runCurrent()
            vm.onAddCurrency("inr")
            runCurrent()

            assertEquals(listOf("USD", "ILS", "INR"), vm.uiState.value.rows.map { it.currencyCode })
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    @Test
    fun moveRowCoalescesRapidDragMovesIntoSingleDebouncedSave() = runTest(testDispatcher) {
        val multiRowUi = AppUiData(
            groups = listOf(
                CurrencyGroup(
                    id = "g1",
                    name = "Fiat",
                    rows = listOf(
                        CurrencyRow(id = "r-usd", currencyCode = "USD"),
                        CurrencyRow(id = "r-eur", currencyCode = "EUR"),
                        CurrencyRow(id = "r-gel", currencyCode = "GEL"),
                        CurrencyRow(id = "r-btc", currencyCode = "BTC"),
                    ),
                    activeRowId = "r-usd",
                    activeAmount = "",
                ),
            ),
            selectedGroupId = "g1",
            themeMode = ThemeMode.SYSTEM,
        )
        val store = FakeAppStore(InitialSnapshot(multiRowUi, defaultRates()))
        val vm = createVm(store = store)
        advanceUntilIdle()

        vm.onMoveRow(0, 1)
        runCurrent()
        vm.onMoveRow(1, 2)
        runCurrent()
        vm.onMoveRow(2, 3)
        runCurrent()

        assertEquals(listOf("EUR", "GEL", "BTC", "USD"), vm.uiState.value.rows.map { it.currencyCode })
        assertEquals(0, store.savedUiStates.size)

        advanceTimeBy(399)
        runCurrent()
        assertEquals(0, store.savedUiStates.size)

        advanceTimeBy(1)
        runCurrent()
        assertEquals(1, store.savedUiStates.size)
        assertEquals(
            listOf("EUR", "GEL", "BTC", "USD"),
            store.savedUiStates.single().groups.first().rows.map { it.currencyCode },
        )
    }

    @Test
    fun moveRowFlushesOnceOnDragStopWithoutDuplicateDebouncedWrite() = runTest(testDispatcher) {
        val multiRowUi = AppUiData(
            groups = listOf(
                CurrencyGroup(
                    id = "g1",
                    name = "Fiat",
                    rows = listOf(
                        CurrencyRow(id = "r-usd", currencyCode = "USD"),
                        CurrencyRow(id = "r-eur", currencyCode = "EUR"),
                        CurrencyRow(id = "r-gel", currencyCode = "GEL"),
                        CurrencyRow(id = "r-btc", currencyCode = "BTC"),
                    ),
                    activeRowId = "r-usd",
                    activeAmount = "",
                ),
            ),
            selectedGroupId = "g1",
            themeMode = ThemeMode.SYSTEM,
        )
        val store = FakeAppStore(InitialSnapshot(multiRowUi, defaultRates()))
        val vm = createVm(store = store)
        advanceUntilIdle()

        vm.onMoveRow(0, 1)
        runCurrent()
        vm.onMoveRow(1, 2)
        runCurrent()
        assertEquals(0, store.savedUiStates.size)

        vm.flushPendingSave()
        runCurrent()
        assertEquals(1, store.savedUiStates.size)
        assertEquals(
            listOf("EUR", "GEL", "USD", "BTC"),
            store.savedUiStates.single().groups.first().rows.map { it.currencyCode },
        )

        advanceTimeBy(500)
        runCurrent()
        assertEquals(1, store.savedUiStates.size)
    }

    @Test
    fun groupCrudBlocksDeletingLastGroupAndValidatesDuplicates() = runTest(testDispatcher) {
        val vm = createVm()
        advanceUntilIdle()

        assertFalse(vm.uiState.value.canDeleteSelectedGroup)
        vm.onDeleteGroup("g1")
        runCurrent()
        assertEquals(1, vm.uiState.value.groups.size)

        assertTrue(vm.onAddGroup("fiat") is GroupNameResult.Invalid)
        val added = vm.onAddGroup("  Travel  ")
        assertEquals(GroupNameResult.Valid("Travel"), added)
        runCurrent()

        assertEquals(2, vm.uiState.value.groups.size)
        assertEquals("Travel", vm.uiState.value.selectedGroupName)
        assertTrue(vm.uiState.value.canDeleteSelectedGroup)

        val selectedId = vm.uiState.value.selectedGroupId
        assertTrue(vm.onRenameGroup(selectedId, "fiat") is GroupNameResult.Invalid)
        assertEquals(GroupNameResult.Valid("Georgia"), vm.onRenameGroup(selectedId, "Georgia"))
        runCurrent()
        assertEquals("Georgia", vm.uiState.value.selectedGroupName)

        vm.onDeleteGroup(selectedId)
        runCurrent()
        assertEquals(1, vm.uiState.value.groups.size)
        assertEquals("Fiat", vm.uiState.value.selectedGroupName)
    }

    @Test
    fun cycleThemeModeCyclesSystemLightDarkAndPersists() = runTest(testDispatcher) {
        val store = FakeAppStore(InitialSnapshot(defaultUiData(), defaultRates()))
        val vm = createVm(store = store)
        advanceUntilIdle()

        assertEquals(ThemeMode.SYSTEM, vm.uiState.value.themeMode)
        vm.onCycleThemeMode()
        runCurrent()
        assertEquals(ThemeMode.LIGHT, vm.uiState.value.themeMode)

        vm.onCycleThemeMode()
        runCurrent()
        assertEquals(ThemeMode.DARK, vm.uiState.value.themeMode)

        vm.onCycleThemeMode()
        runCurrent()
        assertEquals(ThemeMode.SYSTEM, vm.uiState.value.themeMode)
        assertEquals(3, store.savedUiStates.size)
    }

    @Test
    fun missingRateShowsEmDashAndNullClipboardText() = runTest(testDispatcher) {
        val ui = AppUiData(
            groups = listOf(
                CurrencyGroup(
                    id = "g1",
                    name = "Custom",
                    rows = listOf(
                        CurrencyRow(id = "r1", currencyCode = "USD"),
                        CurrencyRow(id = "r2", currencyCode = "USDT"),
                    ),
                    activeRowId = "r1",
                    activeAmount = "100",
                ),
            ),
            selectedGroupId = "g1",
        )
        val vm = createVm(store = FakeAppStore(InitialSnapshot(ui, defaultRates())))
        advanceUntilIdle()

        val usdtRow = vm.uiState.value.rows[1]
        assertTrue(usdtRow.isRateMissing)
        assertEquals("—", usdtRow.displayAmount)
        assertEquals("", usdtRow.editAmount)
        assertNull(usdtRow.clipboardText)
    }

    @Test
    fun missingRateOnActiveRowShowsEmDashOnTargetRows() = runTest(testDispatcher) {
        val ui = AppUiData(
            groups = listOf(
                CurrencyGroup(
                    id = "g1",
                    name = "Crypto",
                    rows = listOf(
                        CurrencyRow(id = "r-sol", currencyCode = "SOL"),
                        CurrencyRow(id = "r-usd", currencyCode = "USD"),
                        CurrencyRow(id = "r-eur", currencyCode = "EUR"),
                    ),
                    activeRowId = "r-sol",
                    activeAmount = "10",
                ),
            ),
            selectedGroupId = "g1",
        )
        val ratesWithoutSol = RatesSnapshot(
            base = "USD",
            rates = mapOf(
                "USD" to BigDecimal("1.0"),
                "EUR" to BigDecimal("0.92"),
            ),
            fetchedAtMillis = Instant.parse("2026-12-08T19:34:00Z").toEpochMilli(),
        )
        val vm = createVm(store = FakeAppStore(InitialSnapshot(ui, ratesWithoutSol)))
        advanceUntilIdle()

        val rows = vm.uiState.value.rows
        val solRow = rows[0]
        assertTrue(solRow.isActive)
        assertEquals("10", solRow.displayAmount)
        assertEquals("10", solRow.editAmount)
        assertTrue(solRow.isRateMissing)

        for (targetRow in listOf(rows[1], rows[2])) {
            assertFalse(targetRow.isActive)
            assertEquals("—", targetRow.displayAmount)
            assertEquals("", targetRow.editAmount)
            assertNull(targetRow.clipboardText)
            assertTrue(targetRow.isRateMissing)
        }
    }

    @Test
    fun availableCurrenciesReusesCachedSortedCodesAcrossKeystrokes() = runTest(testDispatcher) {
        val rates = defaultRates()
        assertEquals(listOf("BTC", "EUR", "GEL", "USD"), rates.sortedCodes)
        assertSame(rates.sortedCodes, rates.sortedCodes)

        val vm = createVm(store = FakeAppStore(InitialSnapshot(defaultUiData(), rates)))
        advanceUntilIdle()

        assertSame(rates.sortedCodes, vm.uiState.value.availableCurrencies)

        vm.onAmountChange("r-usd", "1")
        runCurrent()
        assertSame(rates.sortedCodes, vm.uiState.value.availableCurrencies)

        vm.onAmountChange("r-usd", "12")
        runCurrent()
        assertSame(rates.sortedCodes, vm.uiState.value.availableCurrencies)
    }

    @Test
    fun failedInitialRefreshSetsRefreshFailedWhenNoRates() = runTest(testDispatcher) {
        val store = FakeAppStore(InitialSnapshot(defaultUiData(), cachedRates = null))
        val repo = FakeRatesRepository { Result.failure(IOException("offline")) }
        val vm = createVm(store = store, repo = repo)
        advanceUntilIdle()

        assertFalse(vm.uiState.value.hasRates)
        assertTrue(vm.uiState.value.refreshFailed)
    }

    @Test
    fun concurrentSavesSerializeInCausalOrderWhenFirstSaveIsSlow() = runTest(testDispatcher) {
        val firstSaveStarted = CompletableDeferred<Unit>()
        val releaseFirstSave = CompletableDeferred<Unit>()
        var saveCount = 0
        val store = FakeAppStore(
            initial = InitialSnapshot(defaultUiData(), defaultRates()),
            onSaveUiState = {
                saveCount++
                if (saveCount == 1) {
                    firstSaveStarted.complete(Unit)
                    releaseFirstSave.await()
                }
            },
        )
        val vm = createVm(store = store)
        advanceUntilIdle()

        vm.onAmountChange("r-usd", "100")
        vm.flushPendingSave()
        runCurrent()
        assertTrue(firstSaveStarted.isCompleted)
        assertEquals(0, store.savedUiStates.size)

        vm.onClearRow("r-usd")
        runCurrent()
        assertEquals(0, store.savedUiStates.size)

        releaseFirstSave.complete(Unit)
        advanceUntilIdle()

        assertEquals(
            listOf("100", ""),
            store.savedUiStates.map { it.groups.first().activeAmount },
        )
        assertEquals("", store.savedUiStates.last().groups.first().activeAmount)

        vm.flushPendingSave()
        runCurrent()
        assertEquals(2, store.savedUiStates.size)
    }

    @Test
    fun removeRowReturnsSnapshotAndRestoreReinsertsAtOriginalIndexAndActiveAmount() = runTest(testDispatcher) {
        val store = FakeAppStore(InitialSnapshot(defaultUiData(), defaultRates()))
        val vm = createVm(store = store)
        advanceUntilIdle()

        vm.onAmountChange("r-usd", "50")
        runCurrent()

        val snapshot = vm.onRemoveRow("r-usd")
        runCurrent()

        requireNotNull(snapshot)
        assertEquals("g1", snapshot.groupId)
        assertEquals(0, snapshot.index)
        assertTrue(snapshot.wasActive)
        assertEquals("50", snapshot.previousActiveAmount)
        assertEquals(listOf("EUR"), vm.uiState.value.rows.map { it.currencyCode })

        vm.onRestoreRow(snapshot)
        runCurrent()

        val restored = vm.uiState.value
        assertEquals(listOf("USD", "EUR"), restored.rows.map { it.currencyCode })
        assertTrue(restored.rows[0].isActive)
        assertEquals("50", restored.rows[0].displayAmount)
        assertEquals("46", restored.rows[1].displayAmount)
        assertEquals("50", store.savedUiStates.last().groups.first().activeAmount)
    }

    @Test
    fun restoreRowClampsIndexAndSkipsDuplicateCurrencyCode() = runTest(testDispatcher) {
        val vm = createVm()
        advanceUntilIdle()

        val snapshot = vm.onRemoveRow("r-eur")
        runCurrent()
        requireNotNull(snapshot)

        // Remove remaining row so index=1 would be out of bounds
        vm.onRemoveRow("r-usd")
        runCurrent()
        assertTrue(vm.uiState.value.rows.isEmpty())

        vm.onRestoreRow(snapshot)
        runCurrent()
        assertEquals(listOf("EUR"), vm.uiState.value.rows.map { it.currencyCode })

        // Restoring again should skip duplicate EUR
        vm.onRestoreRow(snapshot)
        runCurrent()
        assertEquals(listOf("EUR"), vm.uiState.value.rows.map { it.currencyCode })
    }

    @Test
    fun restoreRowTargetsOriginalGroupEvenAfterSwitchingGroups() = runTest(testDispatcher) {
        val twoGroups = AppUiData(
            groups = listOf(
                CurrencyGroup(
                    id = "g1",
                    name = "Fiat",
                    rows = listOf(
                        CurrencyRow(id = "r-usd", currencyCode = "USD"),
                        CurrencyRow(id = "r-eur", currencyCode = "EUR"),
                    ),
                    activeRowId = "r-usd",
                    activeAmount = "100",
                ),
                CurrencyGroup(
                    id = "g2",
                    name = "Travel",
                    rows = listOf(
                        CurrencyRow(id = "r-gel", currencyCode = "GEL"),
                    ),
                    activeRowId = "r-gel",
                    activeAmount = "10",
                ),
            ),
            selectedGroupId = "g1",
            themeMode = ThemeMode.SYSTEM,
        )
        val vm = createVm(store = FakeAppStore(InitialSnapshot(twoGroups, defaultRates())))
        advanceUntilIdle()

        val snapshot = vm.onRemoveRow("r-eur")
        runCurrent()
        requireNotNull(snapshot)

        vm.onSelectGroup("g2")
        runCurrent()
        assertEquals(listOf("GEL"), vm.uiState.value.rows.map { it.currencyCode })

        vm.onRestoreRow(snapshot)
        runCurrent()
        // Current group g2 stays untouched
        assertEquals(listOf("GEL"), vm.uiState.value.rows.map { it.currencyCode })

        // Switching back to g1 shows EUR restored at index 1
        vm.onSelectGroup("g1")
        runCurrent()
        assertEquals(listOf("USD", "EUR"), vm.uiState.value.rows.map { it.currencyCode })
    }

    private class FakeAppStore(
        private val initial: InitialSnapshot,
        private val onSaveUiState: suspend (AppUiData) -> Unit = {},
    ) : AppStore {
        val savedUiStates = mutableListOf<AppUiData>()

        override suspend fun loadInitial(): InitialSnapshot = initial

        override suspend fun saveUiState(uiData: AppUiData) {
            onSaveUiState(uiData)
            savedUiStates += uiData
        }

        override suspend fun saveCachedRates(rates: RatesSnapshot) = Unit

        override suspend fun loadWidgetConfig(appWidgetId: Int): WidgetConfig? = null

        override suspend fun loadWidgetsSnapshot(appWidgetIds: IntArray): WidgetsSnapshot =
            WidgetsSnapshot(configs = emptyMap(), cachedRates = initial.cachedRates)

        override suspend fun saveWidgetConfig(appWidgetId: Int, config: WidgetConfig) = Unit

        override suspend fun deleteWidgetConfigs(appWidgetIds: IntArray) = Unit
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

        override suspend fun refresh(force: Boolean): Result<Unit> = onRefresh(force)
    }
}
