package app.skolko.data.rates

import app.skolko.domain.RatesSnapshot
import kotlinx.coroutines.CancellationException

class FallbackRatesSource(
    private val primary: RatesSource,
    private val fallback: RatesSource?,
) : RatesSource {
    override suspend fun fetchLatest(): RatesSnapshot {
        return try {
            primary.fetchLatest()
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            fallback?.fetchLatest() ?: throw e
        }
    }
}
