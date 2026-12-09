package app.skolko.ui.components

import java.util.Currency
import java.util.Locale

internal fun buildIsoDisplayNames(): Map<String, String?> =
    Currency.getAvailableCurrencies().associate { currency ->
        val code = currency.currencyCode.uppercase(Locale.ROOT)
        val name = currency.displayName
        code to (if (name.equals(code, ignoreCase = true)) null else name)
    }
