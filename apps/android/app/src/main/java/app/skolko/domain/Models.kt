package app.skolko.domain

import java.math.BigDecimal

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

data class RatesSnapshot(
    val base: String,
    val rates: Map<String, BigDecimal>,
    val fetchedAtMillis: Long,
) {
    val sortedCodes: List<String> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        rates.keys.sorted()
    }
}

data class CurrencyRow(
    val id: String,
    val currencyCode: String,
)

data class CurrencyGroup(
    val id: String,
    val name: String,
    val rows: List<CurrencyRow>,
    val activeRowId: String? = null,
    val activeAmount: String = "",
)

data class AppUiData(
    val groups: List<CurrencyGroup>,
    val selectedGroupId: String,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
)
