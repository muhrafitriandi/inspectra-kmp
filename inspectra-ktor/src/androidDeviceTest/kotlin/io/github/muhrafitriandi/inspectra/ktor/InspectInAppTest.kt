package io.github.muhrafitriandi.inspectra.ktor

import io.github.muhrafitriandi.inspectra.network.NetworkTools
import io.github.muhrafitriandi.inspectra.network.Outcome
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.get
import io.ktor.client.request.header
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals

class InspectInAppTest {
    /** All that an app does: nothing else gives Inspectra the application, a list of tools or a start. */
    @Test
    fun one_call_is_enough() = runBlocking {
        val client = HttpClient(OkHttp)
        client.inspect(redact = setOf("X-Client-Id"))
        runCatching { client.get("http://127.0.0.1:1") { header("x-client-id", "hunter2") } }
        val call = withTimeout(20_000) { NetworkTools.network.calls.first { calls -> calls.any { it.outcome != Outcome.InProgress } } }.single()
        assertEquals("•••", call.requestHeaders.toMap()["x-client-id"])
        client.close()
    }
}
