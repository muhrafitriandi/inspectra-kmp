package io.github.muhrafitriandi.inspectra.ktor

import io.github.muhrafitriandi.inspectra.network.NetworkTools
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails

class InspectInUnitTest {
    /** An app's own unit tests can run its startup code, and there is no Android there. */
    @Test
    fun does_nothing_where_inspectra_cannot_run() = HttpClient(realEngine).use { client ->
        client.inspect(redact = setOf("X-Client-Id"))
        assertFails { runBlocking { client.get("http://127.0.0.1:1") } }
        assertEquals(emptyList(), NetworkTools.network.calls.value)
    }
}
