package app.skolko.domain

import java.math.BigDecimal

object AmountParser {
    const val MAX_INPUT_LENGTH = 24

    private fun isSeparator(ch: Char): Boolean = ch == '.' || ch == ','

    fun sanitizeInput(raw: String): String {
        val sb = StringBuilder(raw.length.coerceAtMost(MAX_INPUT_LENGTH))
        for (ch in raw) {
            if (ch in '0'..'9' || isSeparator(ch)) {
                sb.append(ch)
                if (sb.length == MAX_INPUT_LENGTH) break
            }
        }
        return sb.toString()
    }

    fun sanitizeInteractiveInput(raw: String, previous: String = ""): String {
        val sanitized = sanitizeInput(raw)
        val sepCount = sanitized.count(::isSeparator)
        if (sepCount <= 1) return sanitized

        val sanitizedPrevious = sanitizeInput(previous)
        if (
            sepCount == 2 &&
            sanitizedPrevious.count(::isSeparator) == 1 &&
            sanitized.filterNot(::isSeparator) == sanitizedPrevious.filterNot(::isSeparator)
        ) {
            return sanitizedPrevious
        }

        return parse(sanitized)?.let(AmountFormatter::formatPlain).orEmpty()
    }

    fun parse(input: String): BigDecimal? {
        val cleaned = input.filter { it in '0'..'9' || it == '.' || it == ',' }
        if (cleaned.isEmpty()) return null

        val dots = cleaned.count { it == '.' }
        val commas = cleaned.count { it == ',' }

        var normalized = when {
            dots > 0 && commas > 0 -> {
                val sep = maxOf(cleaned.lastIndexOf('.'), cleaned.lastIndexOf(','))
                val intPart = cleaned.substring(0, sep).filter { it != '.' && it != ',' }
                val fracPart = cleaned.substring(sep + 1)
                "$intPart.$fracPart"
            }
            dots > 1 || commas > 1 -> cleaned.filter { it != '.' && it != ',' }
            else -> cleaned.replace(',', '.')
        }

        if (normalized == ".") return BigDecimal.ZERO
        if (normalized.startsWith('.')) normalized = "0$normalized"
        if (normalized.endsWith('.')) normalized = normalized.dropLast(1)
        if (normalized.isEmpty()) return BigDecimal.ZERO

        return runCatching { BigDecimal(normalized) }.getOrNull()
    }
}
