package app.skolko.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class RatesDateFormatterTest {

    @Test
    fun sameYearOmitsYear() {
        val fetchedAt = Instant.parse("2026-12-08T19:34:00Z").toEpochMilli()
        val now = Instant.parse("2026-12-08T20:00:00Z").toEpochMilli()
        assertEquals(
            "08 Dec at 19:34",
            RatesDateFormatter.format(fetchedAt, now, ZoneOffset.UTC),
        )
    }

    @Test
    fun differentYearIncludesYear() {
        val fetchedAt = Instant.parse("2025-12-08T19:34:00Z").toEpochMilli()
        val now = Instant.parse("2026-01-02T10:00:00Z").toEpochMilli()
        assertEquals(
            "08 Dec 2025 at 19:34",
            RatesDateFormatter.format(fetchedAt, now, ZoneOffset.UTC),
        )
    }

    @Test
    fun compactFormatUsesTimeTodayDateSameYearAndShortYearAcrossYears() {
        val fetchedAt = Instant.parse("2026-12-08T19:34:00Z").toEpochMilli()

        assertEquals(
            "19:34",
            RatesDateFormatter.formatCompact(
                fetchedAt,
                Instant.parse("2026-12-08T22:00:00Z").toEpochMilli(),
                ZoneOffset.UTC,
            ),
        )
        assertEquals(
            "08 Dec",
            RatesDateFormatter.formatCompact(
                fetchedAt,
                Instant.parse("2026-12-09T08:00:00Z").toEpochMilli(),
                ZoneOffset.UTC,
            ),
        )
        assertEquals(
            "08 Dec 25",
            RatesDateFormatter.formatCompact(
                Instant.parse("2025-12-08T19:34:00Z").toEpochMilli(),
                Instant.parse("2026-01-02T10:00:00Z").toEpochMilli(),
                ZoneOffset.UTC,
            ),
        )
    }
}
