package app.skolko.data.rates

import app.skolko.domain.RatesSnapshot
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class HttpRatesSource(
    private val clientProvider: () -> OkHttpClient,
    private val url: String,
    private val parser: RatesParser = RatesParser(),
    private val clock: () -> Long = System::currentTimeMillis,
) : RatesSource {

    constructor(
        client: OkHttpClient,
        url: String,
        parser: RatesParser = RatesParser(),
        clock: () -> Long = System::currentTimeMillis,
    ) : this({ client }, url, parser, clock)

    override suspend fun fetchLatest(): RatesSnapshot {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .get()
            .build()

        val body = executeCall(request)
        return parser.parse(body, clock())
    }

    private suspend fun executeCall(request: Request): String =
        suspendCancellableCoroutine { continuation ->
            val call = clientProvider().newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) {
                        continuation.resumeWithException(e)
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        if (!res.isSuccessful) {
                            if (continuation.isActive) {
                                continuation.resumeWithException(IOException("HTTP ${res.code}"))
                            }
                            return
                        }
                        try {
                            val text = res.body.string()
                            if (continuation.isActive) {
                                continuation.resume(text)
                            }
                        } catch (e: IOException) {
                            if (continuation.isActive) {
                                continuation.resumeWithException(e)
                            }
                        }
                    }
                }
            })
        }
}
