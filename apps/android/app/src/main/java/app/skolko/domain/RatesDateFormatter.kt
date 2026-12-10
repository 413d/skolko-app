package app.skolko.domain

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object RatesDateFormatter {
    private val sameYearFormatter = DateTimeFormatter.ofPattern("dd MMM 'at' HH:mm", Locale.ENGLISH)
    private val otherYearFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy 'at' HH:mm", Locale.ENGLISH)
    private val compactTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
    private val compactDateFormatter = DateTimeFormatter.ofPattern("dd MMM", Locale.ENGLISH)
    private val compactOtherYearFormatter = DateTimeFormatter.ofPattern("dd MMM yy", Locale.ENGLISH)

    fun format(
        fetchedAtMillis: Long,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val fetched = Instant.ofEpochMilli(fetchedAtMillis).atZone(zoneId)
        val now = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        val formatter = if (fetched.year == now.year) sameYearFormatter else otherYearFormatter
        return fetched.format(formatter)
    }

    fun formatCompact(
        fetchedAtMillis: Long,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val fetched = Instant.ofEpochMilli(fetchedAtMillis).atZone(zoneId)
        val now = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        val formatter = when {
            fetched.toLocalDate() == now.toLocalDate() -> compactTimeFormatter
            fetched.year == now.year -> compactDateFormatter
            else -> compactOtherYearFormatter
        }
        return fetched.format(formatter)
    }
}
