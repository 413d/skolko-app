package app.skolko.data.rates

import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal

class HttpRatesSourceTest {

    private fun fakeClient(
        responseJson: String,
        onRequest: (Request) -> Unit = {},
    ): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request()
                onRequest(request)
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(responseJson.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

    @Test
    fun doesNotInvokeClientProviderUntilFetchLatestIsCalled() = runTest {
        var providerCalls = 0
        val client by lazy { fakeClient("""{"usd":"1","eur":"0.92"}""") }

        val source = HttpRatesSource(
            clientProvider = {
                providerCalls++
                client
            },
            url = "https://example.com/rates.json",
            clock = { 1_700_000_000_000L },
        )

        assertEquals(0, providerCalls)

        val snapshot = source.fetchLatest()

        assertEquals(1, providerCalls)
        assertEquals("USD", snapshot.base)
        assertEquals(BigDecimal("0.92"), snapshot.rates["EUR"])
        assertEquals(1_700_000_000_000L, snapshot.fetchedAtMillis)
    }

    @Test
    fun secondaryConstructorUsesProvidedClient() = runTest {
        var capturedAcceptHeader: String? = null
        val client = fakeClient("""{"usd":"1","gbp":"0.79"}""") { request ->
            capturedAcceptHeader = request.header("Accept")
        }

        val source = HttpRatesSource(
            client = client,
            url = "https://example.com/rates.json",
            clock = { 42L },
        )

        val snapshot = source.fetchLatest()

        assertEquals("application/json", capturedAcceptHeader)
        assertEquals("USD", snapshot.base)
        assertEquals(BigDecimal("0.79"), snapshot.rates["GBP"])
        assertEquals(42L, snapshot.fetchedAtMillis)
    }
}
