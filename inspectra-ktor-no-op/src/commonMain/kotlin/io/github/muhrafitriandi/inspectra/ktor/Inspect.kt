@file:Suppress("UnusedReceiverParameter", "UNUSED_PARAMETER")

package io.github.muhrafitriandi.inspectra.ktor

import io.ktor.client.HttpClient

/** Does nothing. In a debug build, `inspectra-ktor` takes the place of this library. */
public fun HttpClient.inspect(redact: Set<String> = emptySet()) {}
