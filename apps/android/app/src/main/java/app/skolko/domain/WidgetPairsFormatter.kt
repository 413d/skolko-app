package app.skolko.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.NumberFormat
import java.util.Locale

object WidgetConfigValidator {
    val DEFAULT_STARTER_PAIRS: List<CurrencyPair> = listOf(
        CurrencyPair("USD", "EUR"),
        CurrencyPair("BTC", "USD"),
        CurrencyPair("ETH", "USD"),
    )

    private const val TARGET_DEFAULT_COUNT = 3

    fun defaultPairs(availableCurrencies: List<String>): List<CurrencyPair> {
        if (availableCurrencies.isEmpty()) return DEFAULT_STARTER_PAIRS
        val codes = availableCurrencies
            .map { it.trim().uppercase(Locale.ROOT) }
            .filter { it.isNotEmpty() }
            .distinct()
        if (codes.size < 2) return emptyList()

        val codeSet = codes.toSet()
        val result = DEFAULT_STARTER_PAIRS
            .filter { it.from in codeSet && it.to in codeSet }
            .toMutableList()

        if (result.size < TARGET_DEFAULT_COUNT) {
            val anchor = if ("USD" in codeSet) "USD" else codes.first()
            for (other in codes) {
                if (result.size >= TARGET_DEFAULT_COUNT) break
                if (other == anchor) continue
                val candidate = CurrencyPair(anchor, other)
                if (candidate !in result) result.add(candidate)
            }
            if (result.size < TARGET_DEFAULT_COUNT) {
                outer@ for (from in codes) {
                    for (to in codes) {
                        if (result.size >= TARGET_DEFAULT_COUNT) break@outer
                        if (from == to) continue
                        val candidate = CurrencyPair(from, to)
                        if (candidate !in result) result.add(candidate)
                    }
                }
            }
        }
        return result.take(WidgetConfig.MAX_PAIRS)
    }

    fun nextAvailablePair(
        existing: List<CurrencyPair>,
        availableCurrencies: List<String>,
    ): CurrencyPair? {
        if (existing.size >= WidgetConfig.MAX_PAIRS) return null
        val codes = availableCurrencies
            .map { it.trim().uppercase(Locale.ROOT) }
            .filter { it.isNotEmpty() }
            .distinct()
        if (codes.size < 2) return null

        val used = existing.map { normalize(it) }.toSet()
        val codeSet = codes.toSet()

        for (starter in DEFAULT_STARTER_PAIRS) {
            if (starter.from in codeSet && starter.to in codeSet && starter !in used) {
                return starter
            }
        }

        val anchor = if ("USD" in codeSet) "USD" else codes.first()
        for (other in codes) {
            if (other == anchor) continue
            val candidate = CurrencyPair(anchor, other)
            if (candidate !in used) return candidate
        }
        for (from in codes) {
            for (to in codes) {
                if (from == to) continue
                val candidate = CurrencyPair(from, to)
                if (candidate !in used) return candidate
            }
        }
        return null
    }

    fun duplicateIndices(pairs: List<CurrencyPair>): Set<Int> {
        val grouped = mutableMapOf<CurrencyPair, MutableList<Int>>()
        pairs.forEachIndexed { index, pair ->
            grouped.getOrPut(normalize(pair)) { mutableListOf() }.add(index)
        }
        return grouped.values
            .filter { it.size > 1 }
            .flatten()
            .toSet()
    }

    fun isValid(pairs: List<CurrencyPair>): Boolean {
        if (pairs.size !in WidgetConfig.MIN_PAIRS..WidgetConfig.MAX_PAIRS) return false
        val normalized = pairs.map { normalize(it) }
        if (normalized.any { it.from.isEmpty() || it.to.isEmpty() || it.from == it.to }) return false
        return duplicateIndices(normalized).isEmpty()
    }

    fun sanitize(pairs: List<CurrencyPair>): List<CurrencyPair> {
        val seen = LinkedHashSet<CurrencyPair>()
        for (pair in pairs) {
            val normalized = normalize(pair)
            if (normalized.from.isEmpty() || normalized.to.isEmpty() || normalized.from == normalized.to) {
                continue
            }
            seen.add(normalized)
            if (seen.size >= WidgetConfig.MAX_PAIRS) break
        }
        return seen.toList()
    }

    private fun normalize(pair: CurrencyPair): CurrencyPair = CurrencyPair(
        from = pair.from.trim().uppercase(Locale.ROOT),
        to = pair.to.trim().uppercase(Locale.ROOT),
    )
}

object WidgetPairsFormatter {
    private val THOUSAND = BigDecimal("1000")
    private val HUNDRED = BigDecimal("100")

    fun buildRows(
        pairs: List<CurrencyPair>,
        rates: RatesSnapshot?,
        converter: Converter,
        locale: Locale = Locale.getDefault(),
        compact: Boolean = false,
    ): List<WidgetPairRow> = pairs.map { pair ->
        val formatted = rates
            ?.let { snapshot -> converter.convert(BigDecimal.ONE, pair.from, pair.to, snapshot) }
            ?.let { converted ->
                if (compact) formatCompactRate(converted, locale) else AmountFormatter.formatDisplay(converted, locale)
            }
            ?: "—"
        WidgetPairRow(
            from = pair.from,
            to = pair.to,
            formattedRate = formatted,
        )
    }

    private fun formatCompactRate(amount: BigDecimal, locale: Locale): String {
        val normalized = if (amount.compareTo(BigDecimal.ZERO) == 0) BigDecimal.ZERO else amount
        val abs = normalized.abs()
        val maxFractionDigits = when {
            abs >= THOUSAND -> 0
            abs >= HUNDRED -> 2
            else -> 4
        }
        val formatter = (NumberFormat.getNumberInstance(locale) as? DecimalFormat) ?: DecimalFormat()
        formatter.isGroupingUsed = true
        formatter.minimumFractionDigits = 0
        formatter.maximumFractionDigits = maxFractionDigits
        formatter.roundingMode = RoundingMode.HALF_UP
        val formatted = formatter.format(normalized)
        val zeroPrefix = "${formatter.decimalFormatSymbols.minusSign}0"
        return if (formatted == zeroPrefix) "0" else formatted
    }
}
