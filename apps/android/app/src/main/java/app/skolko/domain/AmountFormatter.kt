package app.skolko.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.NumberFormat
import java.util.Locale

object AmountFormatter {
    fun formatDisplay(amount: BigDecimal, locale: Locale = Locale.getDefault()): String {
        val normalized = if (amount.compareTo(BigDecimal.ZERO) == 0) BigDecimal.ZERO else amount
        val formatter = (NumberFormat.getNumberInstance(locale) as? DecimalFormat) ?: DecimalFormat()
        formatter.isGroupingUsed = true
        formatter.minimumFractionDigits = 0
        formatter.maximumFractionDigits = 4
        formatter.roundingMode = RoundingMode.HALF_UP
        val formatted = formatter.format(normalized)
        val zeroPrefix = "${formatter.decimalFormatSymbols.minusSign}0"
        return if (formatted == zeroPrefix) "0" else formatted
    }

    fun formatPlain(amount: BigDecimal): String {
        val rounded = amount.setScale(4, RoundingMode.HALF_UP).stripTrailingZeros()
        return if (rounded.compareTo(BigDecimal.ZERO) == 0) "0" else rounded.toPlainString()
    }

    fun formatClipboard(amount: BigDecimal, currencyCode: String): String =
        "${formatPlain(amount)} $currencyCode"
}
