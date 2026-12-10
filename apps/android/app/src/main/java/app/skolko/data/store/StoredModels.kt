package app.skolko.data.store

import app.skolko.domain.AppUiData
import app.skolko.domain.CurrencyGroup
import app.skolko.domain.CurrencyPair
import app.skolko.domain.CurrencyRow
import app.skolko.domain.RatesSnapshot
import app.skolko.domain.ThemeMode
import app.skolko.domain.WidgetConfig
import app.skolko.domain.WidgetConfigValidator
import kotlinx.serialization.Serializable
import java.math.BigDecimal
import java.util.Locale

@Serializable
data class StoredCurrencyRow(
    val id: String,
    val currencyCode: String,
)

@Serializable
data class StoredCurrencyGroup(
    val id: String,
    val name: String,
    val rows: List<StoredCurrencyRow>,
    val activeRowId: String? = null,
    val activeAmount: String = "",
)

@Serializable
data class StoredUiState(
    val groups: List<StoredCurrencyGroup>,
    val selectedGroupId: String,
    val themeMode: String = ThemeMode.SYSTEM.name,
)

@Serializable
data class StoredRates(
    val base: String,
    val rates: Map<String, String>,
    val fetchedAtMillis: Long,
)

@Serializable
data class StoredCurrencyPair(
    val from: String,
    val to: String,
)

@Serializable
data class StoredWidgetConfig(
    val pairs: List<StoredCurrencyPair>,
)

internal fun AppUiData.toStored(): StoredUiState = StoredUiState(
    groups = groups.map { group ->
        StoredCurrencyGroup(
            id = group.id,
            name = group.name,
            rows = group.rows.map { row ->
                StoredCurrencyRow(id = row.id, currencyCode = row.currencyCode)
            },
            activeRowId = group.activeRowId,
            activeAmount = group.activeAmount,
        )
    },
    selectedGroupId = selectedGroupId,
    themeMode = themeMode.name,
)

internal fun StoredUiState.toDomainOrNull(): AppUiData? {
    val domainGroups = groups.mapNotNull { group ->
        val id = group.id.trim()
        val name = group.name.trim()
        if (id.isEmpty() || name.isEmpty()) return@mapNotNull null
        val domainRows = group.rows.mapNotNull { row ->
            val rowId = row.id.trim()
            val code = row.currencyCode.trim().uppercase(Locale.ROOT)
            if (rowId.isEmpty() || code.isEmpty()) null else CurrencyRow(id = rowId, currencyCode = code)
        }
        val validActiveRowId = group.activeRowId?.takeIf { activeId ->
            domainRows.any { it.id == activeId }
        }
        CurrencyGroup(
            id = id,
            name = name,
            rows = domainRows,
            activeRowId = validActiveRowId,
            activeAmount = group.activeAmount,
        )
    }
    if (domainGroups.isEmpty()) return null
    val selectedId = if (domainGroups.any { it.id == selectedGroupId }) {
        selectedGroupId
    } else {
        domainGroups.first().id
    }
    val mode = ThemeMode.entries.firstOrNull { it.name == themeMode } ?: ThemeMode.SYSTEM
    return AppUiData(
        groups = domainGroups,
        selectedGroupId = selectedId,
        themeMode = mode,
    )
}

internal fun RatesSnapshot.toStored(): StoredRates = StoredRates(
    base = base,
    rates = rates.mapValues { (_, v) -> v.toPlainString() },
    fetchedAtMillis = fetchedAtMillis,
)

internal fun StoredRates.toDomainOrNull(): RatesSnapshot? {
    val normalizedBase = base.trim().uppercase(Locale.ROOT)
    if (normalizedBase.isEmpty() || fetchedAtMillis <= 0L) return null
    val parsed = buildMap<String, BigDecimal> {
        for ((rawCode, rawValue) in rates) {
            val code = rawCode.trim().uppercase(Locale.ROOT)
            if (code.isEmpty()) continue
            val value = runCatching { BigDecimal(rawValue.trim()) }.getOrNull() ?: continue
            if (value > BigDecimal.ZERO) {
                put(code, value)
            }
        }
    }
    val baseRate = parsed[normalizedBase]
    if (parsed.isEmpty() || baseRate == null || baseRate <= BigDecimal.ZERO) return null
    return RatesSnapshot(
        base = normalizedBase,
        rates = parsed,
        fetchedAtMillis = fetchedAtMillis,
    )
}

internal fun WidgetConfig.toStored(): StoredWidgetConfig = StoredWidgetConfig(
    pairs = WidgetConfigValidator.sanitize(pairs).map { pair ->
        StoredCurrencyPair(from = pair.from, to = pair.to)
    },
)

internal fun StoredWidgetConfig.toDomainOrNull(): WidgetConfig? {
    val sanitized = WidgetConfigValidator.sanitize(
        pairs.map { CurrencyPair(from = it.from, to = it.to) },
    )
    return if (sanitized.isEmpty()) null else WidgetConfig(pairs = sanitized)
}
