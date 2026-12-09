package app.skolko.data.rates

import app.skolko.domain.RatesSnapshot
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.math.BigDecimal
import java.util.Locale

class RatesParser(
    private val json: Json = Json { ignoreUnknownKeys = true },
) {
    fun parse(body: String, fetchedAtMillis: Long): RatesSnapshot {
        val root = try {
            json.parseToJsonElement(body).jsonObject
        } catch (e: Exception) {
            throw IllegalArgumentException("Invalid rates JSON payload", e)
        }

        val dataObj = root["data"] as? JsonObject
        if (dataObj != null) {
            return parseExplicitBaseAndRates(
                basePrimitive = dataObj.stringPrimitive("currency"),
                ratesObj = dataObj["rates"] as? JsonObject,
                requireBaseEntry = true,
                fetchedAtMillis = fetchedAtMillis,
            )
        }

        val ratesObj = root["rates"] as? JsonObject
        if (ratesObj != null) {
            return parseExplicitBaseAndRates(
                basePrimitive = root.stringPrimitive("base") ?: root.stringPrimitive("currency"),
                ratesObj = ratesObj,
                requireBaseEntry = false,
                fetchedAtMillis = fetchedAtMillis,
            )
        }

        val singleNested = root.entries.singleOrNull { it.value is JsonObject }
        if (singleNested != null && extractRates(root).isEmpty()) {
            return parseExplicitBaseAndRates(
                basePrimitive = JsonPrimitive(singleNested.key),
                ratesObj = singleNested.value as JsonObject,
                requireBaseEntry = false,
                fetchedAtMillis = fetchedAtMillis,
            )
        }

        return parseFlatMap(root, fetchedAtMillis)
    }

    private fun parseExplicitBaseAndRates(
        basePrimitive: JsonPrimitive?,
        ratesObj: JsonObject?,
        requireBaseEntry: Boolean,
        fetchedAtMillis: Long,
    ): RatesSnapshot {
        if (basePrimitive == null) {
            throw IllegalArgumentException("Missing base currency")
        }
        val base = basePrimitive.content.trim().uppercase(Locale.ROOT)
        if (base.isEmpty()) {
            throw IllegalArgumentException("Empty base currency")
        }

        if (ratesObj == null) {
            throw IllegalArgumentException("Missing rates object")
        }
        val extracted = extractRates(ratesObj)
        val rates = if (
            !requireBaseEntry &&
            extracted.isNotEmpty() &&
            extracted[base] == null &&
            ratesObj.keys.none { it.trim().uppercase(Locale.ROOT) == base }
        ) {
            LinkedHashMap<String, BigDecimal>(extracted.size + 1).apply {
                put(base, BigDecimal.ONE)
                putAll(extracted)
            }
        } else {
            extracted
        }
        val baseRate = rates[base]
        if (baseRate == null || baseRate <= BigDecimal.ZERO) {
            throw IllegalArgumentException("Missing or non-positive base currency rate: $base")
        }

        return RatesSnapshot(
            base = base,
            rates = rates,
            fetchedAtMillis = fetchedAtMillis,
        )
    }

    private fun parseFlatMap(root: JsonObject, fetchedAtMillis: Long): RatesSnapshot {
        val rates = extractRates(root)
        if (rates.isEmpty()) {
            throw IllegalArgumentException("Empty rates payload")
        }
        val base = rates.entries.firstOrNull { it.value.compareTo(BigDecimal.ONE) == 0 }?.key
            ?: throw IllegalArgumentException("Missing unit base currency in flat rates payload")

        return RatesSnapshot(
            base = base,
            rates = rates,
            fetchedAtMillis = fetchedAtMillis,
        )
    }

    private fun extractRates(obj: JsonObject): Map<String, BigDecimal> {
        val out = LinkedHashMap<String, BigDecimal>(obj.size)
        for ((rawKey, element) in obj) {
            val key = rawKey.trim().uppercase(Locale.ROOT)
            if (key.isEmpty()) continue
            val primitive = element as? JsonPrimitive ?: continue
            val rate = try {
                BigDecimal(primitive.content.trim())
            } catch (_: NumberFormatException) {
                continue
            }
            if (rate > BigDecimal.ZERO) {
                out[key] = rate
            }
        }
        return out
    }

    private fun JsonObject.stringPrimitive(key: String): JsonPrimitive? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }
}
