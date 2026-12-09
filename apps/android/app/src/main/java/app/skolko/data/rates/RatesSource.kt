package app.skolko.data.rates

import app.skolko.domain.RatesSnapshot

interface RatesSource {
    suspend fun fetchLatest(): RatesSnapshot
}
