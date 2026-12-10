package app.skolko.data

import app.skolko.data.rates.RatesSource
import app.skolko.data.store.AppStore
import app.skolko.domain.RatesSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

interface RatesRepository {
    val rates: StateFlow<RatesSnapshot?>
    fun seed(snapshot: RatesSnapshot?)
    suspend fun refresh(force: Boolean = false): Result<Unit>
}

class DefaultRatesRepository(
    private val source: RatesSource,
    private val store: AppStore,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val onRatesUpdated: () -> Unit = {},
) : RatesRepository {

    private val _rates = MutableStateFlow<RatesSnapshot?>(null)
    override val rates: StateFlow<RatesSnapshot?> = _rates.asStateFlow()

    private val mutex = Mutex()

    override fun seed(snapshot: RatesSnapshot?) {
        if (_rates.value == null && snapshot != null) {
            _rates.value = snapshot
        }
    }

    override suspend fun refresh(force: Boolean): Result<Unit> = mutex.withLock {
        val current = _rates.value
        if (!force && current != null && (clock() - current.fetchedAtMillis) in 0L until TTL_MILLIS) {
            return@withLock Result.success(Unit)
        }
        return@withLock try {
            val fresh = source.fetchLatest()
            store.saveCachedRates(fresh)
            _rates.value = fresh
            try {
                onRatesUpdated()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Widget sync failure must not fail the rates refresh.
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    companion object {
        const val TTL_MILLIS = 3_600_000L
    }
}
