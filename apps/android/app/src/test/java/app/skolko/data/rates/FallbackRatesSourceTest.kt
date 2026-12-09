package app.skolko.data.rates

import app.skolko.domain.RatesSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.math.BigDecimal

@OptIn(ExperimentalCoroutinesApi::class)
class FallbackRatesSourceTest {

    private fun snapshot(base: String) = RatesSnapshot(
        base = base,
        rates = mapOf(base to BigDecimal.ONE),
        fetchedAtMillis = 1L,
    )

    @Test
    fun returnsPrimaryWhenPrimarySucceedsWithoutCallingFallback() = runTest {
        var fallbackCalls = 0
        val source = FallbackRatesSource(
            primary = FakeSource { snapshot("PRIMARY") },
            fallback = FakeSource {
                fallbackCalls++
                snapshot("FALLBACK")
            },
        )
        assertEquals("PRIMARY", source.fetchLatest().base)
        assertEquals(0, fallbackCalls)
    }

    @Test
    fun callsFallbackOnceWhenPrimaryFails() = runTest {
        var fallbackCalls = 0
        val source = FallbackRatesSource(
            primary = FakeSource { throw IOException("boom") },
            fallback = FakeSource {
                fallbackCalls++
                snapshot("FALLBACK")
            },
        )
        assertEquals("FALLBACK", source.fetchLatest().base)
        assertEquals(1, fallbackCalls)
    }

    @Test
    fun throwsWhenBothPrimaryAndFallbackFail() = runTest {
        val source = FallbackRatesSource(
            primary = FakeSource { throw IOException("primary down") },
            fallback = FakeSource { throw IOException("fallback down") },
        )
        try {
            source.fetchLatest()
            fail("expected IOException")
        } catch (e: IOException) {
            assertEquals("fallback down", e.message)
        }
    }

    @Test
    fun throwsWhenPrimaryFailsAndNoFallbackConfigured() = runTest {
        val source = FallbackRatesSource(
            primary = FakeSource { throw IOException("primary down") },
            fallback = null,
        )
        try {
            source.fetchLatest()
            fail("expected IOException")
        } catch (e: IOException) {
            assertEquals("primary down", e.message)
        }
    }

    @Test
    fun propagatesCancellationExceptionWithoutCallingFallback() = runTest {
        var fallbackCalls = 0
        val source = FallbackRatesSource(
            primary = FakeSource { throw CancellationException("cancelled") },
            fallback = FakeSource {
                fallbackCalls++
                snapshot("FALLBACK")
            },
        )
        try {
            source.fetchLatest()
            fail("expected CancellationException")
        } catch (e: CancellationException) {
            assertTrue(e.message == "cancelled")
        }
        assertEquals(0, fallbackCalls)
    }

    private class FakeSource(private val block: suspend () -> RatesSnapshot) : RatesSource {
        override suspend fun fetchLatest(): RatesSnapshot = block()
    }
}
