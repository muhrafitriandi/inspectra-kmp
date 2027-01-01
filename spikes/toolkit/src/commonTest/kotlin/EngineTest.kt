package dev.inspectra.spike

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpRequestRetry
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.auth.Auth
import io.ktor.client.plugins.auth.providers.BearerTokens
import io.ktor.client.plugins.auth.providers.bearer
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.server.application.ApplicationCall
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** The platform's real engine: OkHttp on the JVM, Darwin (NSURLSession) on iOS. */
expect fun realEngine(): HttpClientEngine

class EngineTest {
    private var serverHits = 0
    private val big = "x".repeat(500_000)

    private fun withServer(block: suspend (url: String) -> Unit) = runTest {
        withContext(Dispatchers.Default) {
            val server = embeddedServer(CIO, port = 0, host = "127.0.0.1") {
                routing { get("/big") { hit { respondText(big) } } }
            }.start(wait = false)
            try {
                withTimeout(20_000) { block("http://127.0.0.1:${server.engine.resolvedConnectors().first().port}/big") }
            } finally {
                server.stop(0, 0)
            }
        }
    }

    private suspend fun io.ktor.server.routing.RoutingContext.hit(block: suspend ApplicationCall.() -> Unit) { serverHits++; call.block() }

    private fun HttpClientConfig<*>.retryAndAuth() {
        install(HttpRequestRetry) { retryOnServerErrors(2); constantDelay(1, 0) }
        install(Auth) { bearer { loadTokens { BearerTokens("old", "r") }; refreshTokens { BearerTokens("new", "r") } } }
    }

    private val script: (Int) -> Mock = { attempt -> listOf(Mock(503, "busy"), Mock(401, "no"), Mock(200, "mock"))[attempt - 1] }

    @Test fun engine_sees_retry_and_token_refresh_and_never_calls_the_server() = withServer { url ->
        val engine = InspectingEngine(realEngine()) { _, n -> script(n) }
        assertEquals("mock", HttpClient(engine) { retryAndAuth() }.get(url).bodyAsText())
        assertEquals(listOf("Bearer old", "Bearer old", "Bearer new"), engine.attempts.map { it.request.headers["Authorization"] })
        assertEquals(0, serverHits)
    }

    @Test fun engine_passes_a_real_body_on_whole_and_keeps_only_the_cap() = withServer { url ->
        val engine = InspectingEngine(realEngine(), capBytes = 1024) { _, _ -> null }
        assertEquals(big, HttpClient(engine).get(url).bodyAsText())
        val attempt = engine.attempts.single()
        assertEquals(1024, attempt.captured.size)
        assertEquals(big.length.toLong(), attempt.totalBytes)
        assertTrue(attempt.finished)
    }

    @Test fun engine_delayed_mock_hits_the_apps_own_timeout() = withServer { url ->
        val client = HttpClient(InspectingEngine(realEngine()) { _, _ -> Mock(200, "late", delayMillis = 5_000) }) {
            install(HttpTimeout) { requestTimeoutMillis = 200 }
        }
        assertFailsWith<HttpRequestTimeoutException> { client.get(url) }
        assertEquals(0, serverHits)
    }

    @Test fun engine_parallel_real_calls() = withServer { url ->
        val client = HttpClient(InspectingEngine(realEngine()) { _, _ -> null })
        withContext(Dispatchers.Default.limitedParallelism(1)) {
            assertEquals(List(10) { big.length }, List(10) { async { client.get(url).bodyAsText().length } }.awaitAll())
        }
    }

    // Candidate B, installed first and last: a plugin that hooks `on(Send)` missed attempts when installed first.
    @Test fun plugin_installed_first_sees_every_attempt() = plugin(first = true)

    @Test fun plugin_installed_last_sees_every_attempt() = plugin(first = false)

    private fun plugin(first: Boolean) = withServer { url ->
        val client = HttpClient(realEngine()) {
            if (first) inspect(script)
            retryAndAuth()
            if (!first) inspect(script)
        }
        assertEquals("mock", client.get(url).bodyAsText())
        assertEquals(0, serverHits)
    }

    @Test fun plugin_delayed_mock_hits_the_apps_own_timeout() = withServer { url ->
        val client = HttpClient(realEngine()) {
            install(HttpTimeout) { requestTimeoutMillis = 200 }
            inspect { Mock(200, "late", delayMillis = 5_000) }
        }
        assertFailsWith<HttpRequestTimeoutException> { client.get(url) }
    }

    @Test fun plugin_passes_unmatched_calls_on() = withServer { url ->
        assertEquals(big, HttpClient(realEngine()) { inspect { null } }.get(url).bodyAsText())
        assertEquals(1, serverHits)
    }
}
