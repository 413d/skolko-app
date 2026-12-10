package app.skolko.domain

data class CurrencyPair(
    val from: String,
    val to: String,
)

data class WidgetConfig(
    val pairs: List<CurrencyPair>,
) {
    companion object {
        const val MIN_PAIRS = 1
        const val MAX_PAIRS = 5
    }
}

data class WidgetPairRow(
    val from: String,
    val to: String,
    val formattedRate: String,
)

data class WidgetRenderState(
    val rows: List<WidgetPairRow>,
    val statusLabel: String?,
    val isRefreshing: Boolean = false,
    val refreshFailed: Boolean = false,
    val isConfigured: Boolean = true,
    val compact: Boolean = false,
)
