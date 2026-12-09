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
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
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

interface AppStore {
    suspend fun loadInitial(): InitialSnapshot
    suspend fun saveUiState(uiData: AppUiData)
    suspend fun saveCachedRates(rates: RatesSnapshot)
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

    companion object {
        private val UI_STATE_KEY = stringPreferencesKey("ui_state")
        private val CACHED_RATES_KEY = stringPreferencesKey("cached_rates")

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
