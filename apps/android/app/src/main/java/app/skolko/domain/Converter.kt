package app.skolko.domain

import java.math.BigDecimal
import java.math.MathContext

class Converter {
    fun convert(
        amount: BigDecimal,
        from: String,
        to: String,
        rates: RatesSnapshot,
    ): BigDecimal? {
        val fromRate = rates.rates[from] ?: return null
        val toRate = rates.rates[to] ?: return null
        if (fromRate <= BigDecimal.ZERO || toRate <= BigDecimal.ZERO) return null
        if (amount.compareTo(BigDecimal.ZERO) == 0) return BigDecimal.ZERO
        if (from == to) return amount
        return amount.divide(fromRate, MathContext.DECIMAL64).multiply(toRate, MathContext.DECIMAL64)
    }
}
