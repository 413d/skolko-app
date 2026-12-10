package app.skolko.data.store

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import app.skolko.domain.AppUiData
import app.skolko.domain.CurrencyGroup
import app.skolko.domain.CurrencyPair
import app.skolko.domain.CurrencyRow
import app.skolko.domain.RatesSnapshot
import app.skolko.domain.ThemeMode
import app.skolko.domain.WidgetConfig
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.math.BigDecimal
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class AppStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun missingDataReturnsDefaultFiatGroupAndNullRates() = runTest {
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            tempFolder.newFile("skolko_prefs.preferences_pb")
        }
        val store = DataStoreAppStore(dataStore, json)

        val initial = store.loadInitial()
        assertNull(initial.cachedRates)
        assertEquals(ThemeMode.SYSTEM, initial.uiData.themeMode)
        assertEquals(1, initial.uiData.groups.size)
        val group = initial.uiData.groups.first()
        assertEquals("Fiat", group.name)
        assertEquals(listOf("USD", "EUR"), group.rows.map { it.currencyCode })
        assertEquals(group.id, initial.uiData.selectedGroupId)
    }

    @Test
    fun saveUiStateDoesNotOverwriteCachedRatesAndViceVersa() = runTest {
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            tempFolder.newFile("skolko_prefs.preferences_pb")
        }
        val store = DataStoreAppStore(dataStore, json)

        val rates = RatesSnapshot(
            base = "USD",
            rates = mapOf(
                "USD" to BigDecimal("1.0"),
                "EUR" to BigDecimal("0.9197669356434657"),
                "BTC" to BigDecimal("0.0000215112607148"),
            ),
            fetchedAtMillis = 123_456_789L,
        )
        store.saveCachedRates(rates)

        val uiData = AppUiData(
            groups = listOf(
                CurrencyGroup(
                    id = "g1",
                    name = "Trip",
                    rows = listOf(CurrencyRow("r1", "GEL"), CurrencyRow("r2", "EUR")),
                    activeRowId = "r1",
                    activeAmount = "150",
                ),
            ),
            selectedGroupId = "g1",
            themeMode = ThemeMode.DARK,
        )
        store.saveUiState(uiData)

        val reload1 = store.loadInitial()
        assertEquals(uiData, reload1.uiData)
        assertNotNull(reload1.cachedRates)
        assertEquals(rates.base, reload1.cachedRates!!.base)
        assertEquals(rates.fetchedAtMillis, reload1.cachedRates.fetchedAtMillis)
        assertEquals(BigDecimal("0.9197669356434657"), reload1.cachedRates.rates["EUR"])

        val updatedRates = rates.copy(fetchedAtMillis = 999_999L)
        store.saveCachedRates(updatedRates)

        val reload2 = store.loadInitial()
        assertEquals(uiData, reload2.uiData)
        assertEquals(999_999L, reload2.cachedRates!!.fetchedAtMillis)
    }

    @Test
    fun corruptJsonOrEmptyGroupsFallsBackSafely() = runTest {
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            tempFolder.newFile("skolko_prefs.preferences_pb")
        }
        dataStore.edit { prefs ->
            prefs[stringPreferencesKey("ui_state")] = "{not valid json"
            prefs[stringPreferencesKey("cached_rates")] = "{also broken"
        }
        val store = DataStoreAppStore(dataStore, json)

        val initial = store.loadInitial()
        assertNull(initial.cachedRates)
        assertEquals(1, initial.uiData.groups.size)
        assertEquals("Fiat", initial.uiData.groups.first().name)
    }

    @Test
    fun corruptPreferencesProtobufFileRecoversToDefaultUiData() = runTest {
        val file = tempFolder.newFile("skolko_prefs.preferences_pb")
        file.writeBytes(byteArrayOf(0xFF.toByte(), 0x00, 0x7F, 0x42))

        val dataStore = PreferenceDataStoreFactory.create(
            corruptionHandler = DataStoreAppStore.corruptionHandler(),
            scope = backgroundScope,
        ) { file }
        val store = DataStoreAppStore(dataStore, json)

        val initial = store.loadInitial()
        assertNull(initial.cachedRates)
        assertEquals(1, initial.uiData.groups.size)
        val defaultGroup = initial.uiData.groups.first()
        assertEquals("Fiat", defaultGroup.name)
        assertEquals(listOf("USD", "EUR"), defaultGroup.rows.map { it.currencyCode })

        val updatedUiData = AppUiData(
            groups = listOf(
                CurrencyGroup(
                    id = "g-recovered",
                    name = "Recovered",
                    rows = listOf(CurrencyRow("r1", "USD"), CurrencyRow("r2", "JPY")),
                    activeRowId = "r1",
                    activeAmount = "42",
                ),
            ),
            selectedGroupId = "g-recovered",
            themeMode = ThemeMode.DARK,
        )
        store.saveUiState(updatedUiData)

        val reloaded = store.loadInitial()
        assertEquals(updatedUiData, reloaded.uiData)
    }

    @Test
    fun ioExceptionDuringReadFallsBackToDefaultUiData() = runTest {
        val failingDataStore = object : DataStore<Preferences> {
            override val data: Flow<Preferences> = flow { throw IOException("disk read error") }
            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
                throw IOException("disk write error")
        }
        val store = DataStoreAppStore(failingDataStore, json)

        val initial = store.loadInitial()
        assertNull(initial.cachedRates)
        assertEquals(1, initial.uiData.groups.size)
        val defaultGroup = initial.uiData.groups.first()
        assertEquals("Fiat", defaultGroup.name)
        assertEquals(listOf("USD", "EUR"), defaultGroup.rows.map { it.currencyCode })
    }

    @Test
    fun loadInitialDecodesPersistedRawJsonWithDefaultsAndUnknownKeys() = runTest {
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            tempFolder.newFile("skolko_prefs.preferences_pb")
        }
        dataStore.edit { prefs ->
            prefs[stringPreferencesKey("ui_state")] = """
                {
                  "groups": [
                    {
                      "id": "g-saved",
                      "name": "Crypto",
                      "rows": [
                        { "id": "r-btc", "currencyCode": "btc", "extraField": true },
                        { "id": "r-usd", "currencyCode": "USD" }
                      ]
                    }
                  ],
                  "selectedGroupId": "g-saved",
                  "legacyFlag": 1
                }
            """.trimIndent()
            prefs[stringPreferencesKey("cached_rates")] = """
                {
                  "base": "usd",
                  "rates": {
                    "usd": "1",
                    "btc": "0.00001050"
                  },
                  "fetchedAtMillis": 1700000000000,
                  "source": "cached"
                }
            """.trimIndent()
        }
        val store = DataStoreAppStore(dataStore, json)

        val initial = store.loadInitial()
        assertEquals(ThemeMode.SYSTEM, initial.uiData.themeMode)
        assertEquals("g-saved", initial.uiData.selectedGroupId)
        val group = initial.uiData.groups.single()
        assertEquals("Crypto", group.name)
        assertNull(group.activeRowId)
        assertEquals("", group.activeAmount)
        assertEquals(listOf("BTC", "USD"), group.rows.map { it.currencyCode })

        val rates = initial.cachedRates
        assertNotNull(rates)
        assertEquals("USD", rates!!.base)
        assertEquals(1_700_000_000_000L, rates.fetchedAtMillis)
        assertEquals(BigDecimal("0.00001050"), rates.rates["BTC"])
    }

    @Test
    fun storedModelsNormalizeCurrencyCodesWithRootLocaleUnderTurkishLocale() {
        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))

            val storedUi = StoredUiState(
                groups = listOf(
                    StoredCurrencyGroup(
                        id = "g1",
                        name = "Asia",
                        rows = listOf(
                            StoredCurrencyRow(id = "r1", currencyCode = "inr"),
                            StoredCurrencyRow(id = "r2", currencyCode = "ils"),
                        ),
                    ),
                ),
                selectedGroupId = "g1",
            )
            val uiDomain = storedUi.toDomainOrNull()
            assertNotNull(uiDomain)
            assertEquals(listOf("INR", "ILS"), uiDomain!!.groups.single().rows.map { it.currencyCode })

            val storedRates = StoredRates(
                base = "inr",
                rates = mapOf("inr" to "1", "ils" to "0.044"),
                fetchedAtMillis = 1000L,
            )
            val ratesDomain = storedRates.toDomainOrNull()
            assertNotNull(ratesDomain)
            assertEquals("INR", ratesDomain!!.base)
            assertEquals(BigDecimal("1"), ratesDomain.rates["INR"])
            assertEquals(BigDecimal("0.044"), ratesDomain.rates["ILS"])
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    @Test
    fun saveLoadAndDeleteWidgetConfigsPreservesOtherWidgetsAndAppData() = runTest {
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            tempFolder.newFile("skolko_prefs.preferences_pb")
        }
        val store = DataStoreAppStore(dataStore, json)

        val rates = RatesSnapshot(
            base = "USD",
            rates = mapOf("USD" to BigDecimal("1"), "EUR" to BigDecimal("0.92"), "BTC" to BigDecimal("0.00001")),
            fetchedAtMillis = 555_000L,
        )
        val uiData = AppUiData(
            groups = listOf(
                CurrencyGroup("g1", "Fiat", listOf(CurrencyRow("r1", "USD"), CurrencyRow("r2", "EUR"))),
            ),
            selectedGroupId = "g1",
            themeMode = ThemeMode.DARK,
        )
        store.saveCachedRates(rates)
        store.saveUiState(uiData)

        val config10 = WidgetConfig(listOf(CurrencyPair("USD", "EUR"), CurrencyPair("BTC", "USD")))
        val config20 = WidgetConfig(listOf(CurrencyPair("EUR", "USD")))
        store.saveWidgetConfig(10, config10)
        store.saveWidgetConfig(20, config20)

        assertEquals(config10, store.loadWidgetConfig(10))
        assertNull(store.loadWidgetConfig(99))

        val snapshot = store.loadWidgetsSnapshot(intArrayOf(10, 20, 99))
        assertEquals(mapOf(10 to config10, 20 to config20), snapshot.configs)
        assertEquals(rates, snapshot.cachedRates)

        store.deleteWidgetConfigs(intArrayOf(10))
        assertNull(store.loadWidgetConfig(10))
        assertEquals(config20, store.loadWidgetConfig(20))

        val initial = store.loadInitial()
        assertEquals(uiData, initial.uiData)
        assertEquals(rates, initial.cachedRates)
    }

    @Test
    fun corruptAndOutOfBoundsWidgetConfigsSanitizeSafely() = runTest {
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            tempFolder.newFile("skolko_prefs.preferences_pb")
        }
        dataStore.edit { prefs ->
            prefs[stringPreferencesKey("widget_configs")] = "{not valid json"
        }
        val store = DataStoreAppStore(dataStore, json)
        assertNull(store.loadWidgetConfig(1))
        assertEquals("Fiat", store.loadInitial().uiData.groups.first().name)

        dataStore.edit { prefs ->
            prefs[stringPreferencesKey("widget_configs")] = """
                {
                  "5": {
                    "pairs": [
                      {"from": "usd", "to": "eur"},
                      {"from": "USD", "to": "USD"},
                      {"from": "USD", "to": "EUR"},
                      {"from": "btc", "to": "usd"},
                      {"from": "eth", "to": "usd"},
                      {"from": "gbp", "to": "usd"},
                      {"from": "jpy", "to": "usd"},
                      {"from": "cad", "to": "usd"}
                    ]
                  },
                  "6": { "pairs": [{"from": "USD", "to": "USD"}] }
                }
            """.trimIndent()
        }

        val loaded5 = store.loadWidgetConfig(5)
        assertEquals(
            WidgetConfig(
                listOf(
                    CurrencyPair("USD", "EUR"),
                    CurrencyPair("BTC", "USD"),
                    CurrencyPair("ETH", "USD"),
                    CurrencyPair("GBP", "USD"),
                    CurrencyPair("JPY", "USD"),
                ),
            ),
            loaded5,
        )
        assertNull(store.loadWidgetConfig(6))
    }
}
