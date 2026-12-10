package app.skolko.data.store

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.skolko.domain.AppUiData
import app.skolko.domain.CurrencyGroup
import app.skolko.domain.CurrencyRow
import app.skolko.domain.RatesSnapshot
import app.skolko.domain.ThemeMode
import app.skolko.domain.WidgetConfig
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.IOException

private val Context.skolkoDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "skolko_prefs",
    corruptionHandler = DataStoreAppStore.corruptionHandler(),
)

data class InitialSnapshot(
    val uiData: AppUiData,
    val cachedRates: RatesSnapshot?,
)

data class WidgetsSnapshot(
    val configs: Map<Int, WidgetConfig>,
    val cachedRates: RatesSnapshot?,
)

interface AppStore {
    suspend fun loadInitial(): InitialSnapshot
    suspend fun saveUiState(uiData: AppUiData)
    suspend fun saveCachedRates(rates: RatesSnapshot)
    suspend fun loadWidgetConfig(appWidgetId: Int): WidgetConfig?
    suspend fun loadWidgetsSnapshot(appWidgetIds: IntArray): WidgetsSnapshot
    suspend fun saveWidgetConfig(appWidgetId: Int, config: WidgetConfig)
    suspend fun deleteWidgetConfigs(appWidgetIds: IntArray)
}

class DataStoreAppStore(
    private val dataStore: DataStore<Preferences>,
    private val json: Json,
) : AppStore {

    constructor(context: Context, json: Json) : this(context.skolkoDataStore, json)

    override suspend fun loadInitial(): InitialSnapshot {
        val prefs = dataStore.data
            .catch { e ->
                if (e is IOException) emit(emptyPreferences()) else throw e
            }
            .first()
        val uiData = prefs[UI_STATE_KEY]
            ?.let { raw ->
                runCatching { json.decodeFromString(StoredUiState.serializer(), raw).toDomainOrNull() }.getOrNull()
            }
            ?: defaultUiData()
        val cachedRates = prefs[CACHED_RATES_KEY]
            ?.let { raw ->
                runCatching { json.decodeFromString(StoredRates.serializer(), raw).toDomainOrNull() }.getOrNull()
            }
        return InitialSnapshot(uiData = uiData, cachedRates = cachedRates)
    }

    override suspend fun saveUiState(uiData: AppUiData) {
        val encoded = json.encodeToString(StoredUiState.serializer(), uiData.toStored())
        dataStore.edit { prefs ->
            prefs[UI_STATE_KEY] = encoded
        }
    }

    override suspend fun saveCachedRates(rates: RatesSnapshot) {
        val encoded = json.encodeToString(StoredRates.serializer(), rates.toStored())
        dataStore.edit { prefs ->
            prefs[CACHED_RATES_KEY] = encoded
        }
    }

    override suspend fun loadWidgetConfig(appWidgetId: Int): WidgetConfig? {
        val prefs = readPreferences()
        return decodeWidgetConfigs(prefs[WIDGET_CONFIGS_KEY])[appWidgetId.toString()]?.toDomainOrNull()
    }

    override suspend fun loadWidgetsSnapshot(appWidgetIds: IntArray): WidgetsSnapshot {
        val prefs = readPreferences()
        val cachedRates = prefs[CACHED_RATES_KEY]
            ?.let { raw ->
                runCatching { json.decodeFromString(StoredRates.serializer(), raw).toDomainOrNull() }.getOrNull()
            }
        val rawMap = decodeWidgetConfigs(prefs[WIDGET_CONFIGS_KEY])
        val configs = buildMap<Int, WidgetConfig> {
            for (id in appWidgetIds) {
                val config = rawMap[id.toString()]?.toDomainOrNull() ?: continue
                put(id, config)
            }
        }
        return WidgetsSnapshot(configs = configs, cachedRates = cachedRates)
    }

    override suspend fun saveWidgetConfig(appWidgetId: Int, config: WidgetConfig) {
        val stored = config.toStored()
        dataStore.edit { prefs ->
            val updated = decodeWidgetConfigs(prefs[WIDGET_CONFIGS_KEY]).toMutableMap()
            updated[appWidgetId.toString()] = stored
            prefs[WIDGET_CONFIGS_KEY] = json.encodeToString(widgetConfigsSerializer, updated)
        }
    }

    override suspend fun deleteWidgetConfigs(appWidgetIds: IntArray) {
        if (appWidgetIds.isEmpty()) return
        dataStore.edit { prefs ->
            val current = decodeWidgetConfigs(prefs[WIDGET_CONFIGS_KEY])
            if (current.isEmpty()) return@edit
            val updated = current.toMutableMap()
            var removed = false
            for (id in appWidgetIds) {
                if (updated.remove(id.toString()) != null) {
                    removed = true
                }
            }
            if (!removed) return@edit
            if (updated.isEmpty()) {
                prefs.remove(WIDGET_CONFIGS_KEY)
            } else {
                prefs[WIDGET_CONFIGS_KEY] = json.encodeToString(widgetConfigsSerializer, updated)
            }
        }
    }

    private suspend fun readPreferences(): Preferences = dataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .first()

    private fun decodeWidgetConfigs(raw: String?): Map<String, StoredWidgetConfig> =
        raw?.let {
            runCatching { json.decodeFromString(widgetConfigsSerializer, it) }.getOrNull()
        }.orEmpty()

    companion object {
        private val UI_STATE_KEY = stringPreferencesKey("ui_state")
        private val CACHED_RATES_KEY = stringPreferencesKey("cached_rates")
        private val WIDGET_CONFIGS_KEY = stringPreferencesKey("widget_configs")
        private val widgetConfigsSerializer = MapSerializer(String.serializer(), StoredWidgetConfig.serializer())

        fun corruptionHandler(): ReplaceFileCorruptionHandler<Preferences> =
            ReplaceFileCorruptionHandler { emptyPreferences() }

        fun defaultUiData(): AppUiData {
            val defaultGroupId = "default-fiat"
            return AppUiData(
                groups = listOf(
                    CurrencyGroup(
                        id = defaultGroupId,
                        name = "Fiat",
                        rows = listOf(
                            CurrencyRow(id = "default-usd", currencyCode = "USD"),
                            CurrencyRow(id = "default-eur", currencyCode = "EUR"),
                        ),
                        activeRowId = "default-usd",
                        activeAmount = "",
                    ),
                ),
                selectedGroupId = defaultGroupId,
                themeMode = ThemeMode.SYSTEM,
            )
        }
    }
}
