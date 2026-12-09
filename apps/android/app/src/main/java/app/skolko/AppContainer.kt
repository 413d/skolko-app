package app.skolko

import android.content.Context
import app.skolko.data.DefaultRatesRepository
import app.skolko.data.RatesRepository
import app.skolko.data.rates.FallbackRatesSource
import app.skolko.data.rates.HttpRatesSource
import app.skolko.data.rates.RatesParser
import app.skolko.data.rates.RatesSource
import app.skolko.data.store.AppStore
import app.skolko.data.store.DataStoreAppStore
import app.skolko.domain.Converter
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    private val json: Json by lazy {
        Json { ignoreUnknownKeys = true }
    }

    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    val appStore: AppStore by lazy {
        DataStoreAppStore(appContext, json)
    }

    private val ratesSource: RatesSource by lazy {
        val parser = RatesParser(json)
        val primary = HttpRatesSource(
            clientProvider = { okHttpClient },
            url = BuildConfig.RATES_API_URL,
            parser = parser,
        )
        val fallbackUrl = BuildConfig.RATES_FALLBACK_API_URL.trim()
        val fallback = if (fallbackUrl.isNotEmpty()) {
            HttpRatesSource(
                clientProvider = { okHttpClient },
                url = fallbackUrl,
                parser = parser,
            )
        } else {
            null
        }
        FallbackRatesSource(primary = primary, fallback = fallback)
    }

    val ratesRepository: RatesRepository by lazy {
        DefaultRatesRepository(
            source = ratesSource,
            store = appStore,
        )
    }

    val converter: Converter by lazy {
        Converter()
    }
}
